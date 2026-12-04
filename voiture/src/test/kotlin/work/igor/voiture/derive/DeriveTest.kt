package work.igor.voiture.derive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.EtatLiaison
import work.igor.voiture.Mesure
import work.igor.voiture.Moniteur

/** Ce que les écrans calculent sur place : le bilan du Diagnostic, la minute de courbes, les valeurs dérivées. */
class DeriveTest {
    private fun defauts(voyant: Boolean? = false, codes: List<String> = emptyList(), attente: List<String> = emptyList(), incomplets: Int = 0) = Defauts(
        voyant = voyant, codes = codes.map { CodeDefaut(it, "x") }, enAttente = attente.map { CodeDefaut(it, "x") },
        moniteurs = List(5) { Moniteur("m$it", complet = it >= incomplets) }, a = 0, effacement = null,
    )

    @Test fun `a healthy engine scores four out of four`() {
        val b = Derive.bilan(defauts(), EtatLiaison.Lecture)
        assertEquals(4, b.bons); assertEquals(4, b.total)
        assertEquals("Moteur sain", b.titre)
        assertEquals(listOf("Voyant moteur", "Codes défaut", "Antipollution", "Liaison OBD"), b.systemes.map { it.nom })
        assertEquals(listOf("éteint", "aucun", "5/5 prêts", "en lecture"), b.systemes.map { it.detail })
        assertTrue(b.systemes.all { it.etat == EtatSysteme.Bon })
    }

    @Test fun `offline with last values, one point to watch`() {
        val b = Derive.bilan(defauts(), EtatLiaison.Coupee)
        assertEquals(3, b.bons)
        assertEquals("Moteur sain · 1 point à surveiller", b.titre)
        assertEquals(EtatSysteme.HorsLigne, b.systemes.last().etat)
        assertEquals("hors ligne", b.systemes.last().detail)
    }

    @Test fun `a stored code with the light on is a fault`() {
        val b = Derive.bilan(defauts(voyant = true, codes = listOf("P0301")), EtatLiaison.Lecture)
        assertEquals(2, b.bons)
        assertEquals("2 défauts à voir", b.titre)
        assertEquals(EtatSysteme.Defaut, b.systemes[0].etat); assertEquals("allumé", b.systemes[0].detail)
        assertEquals(EtatSysteme.Defaut, b.systemes[1].etat); assertEquals("1 enregistré", b.systemes[1].detail)
    }

    @Test fun `a pending code and unfinished monitors are to watch, an ignored code is not counted`() {
        val b = Derive.bilan(defauts(codes = listOf("P1351"), attente = listOf("P0128"), incomplets = 2), EtatLiaison.Lecture, ignores = setOf("P1351"))
        assertEquals(EtatSysteme.ASurveiller, b.systemes[1].etat)
        assertEquals("1 en attente · 1 ignoré", b.systemes[1].detail)
        assertEquals(EtatSysteme.ASurveiller, b.systemes[2].etat)
        assertEquals("3/5 prêts", b.systemes[2].detail)
        assertEquals("Moteur sain · 2 points à surveiller", b.titre)

        val ignore = Derive.bilan(defauts(codes = listOf("P1351")), EtatLiaison.Lecture, ignores = setOf("P1351"))
        assertEquals(EtatSysteme.Bon, ignore.systemes[1].etat)
        assertEquals("aucun nouveau · 1 ignoré", ignore.systemes[1].detail)
    }

    @Test fun `nothing read yet is unknown, never a fault`() {
        val b = Derive.bilan(null, EtatLiaison.Connexion)
        assertEquals(0, b.bons)
        assertEquals("Pas encore lu", b.titre)
        assertEquals(listOf(EtatSysteme.Inconnu, EtatSysteme.Inconnu, EtatSysteme.Inconnu, EtatSysteme.Inconnu), b.systemes.map { it.etat })
        assertEquals("connexion", b.systemes.last().detail)
        assertEquals(EtatSysteme.Inconnu, Derive.bilan(defauts(voyant = null), EtatLiaison.Lecture).systemes[0].etat)
    }

    @Test fun `the history keeps the last sixty seconds of each measure`() {
        val h = Derive.Historique()
        for (s in 0..90) h.ajoute(Mesure(0x0C, 1000.0 + s, s * 1000L))
        h.ajoute(Mesure(0x0D, 50.0, 90_000))

        val regime = h.serie(0x0C)
        assertEquals(61, regime.size)
        assertEquals(30_000L to 1030.0, regime.first())
        assertEquals(90_000L to 1090.0, regime.last())
        assertEquals(listOf(90_000L to 50.0), h.serie(0x0D))
        assertTrue(h.serie(0x05).isEmpty())
        // Une mesure qui ne vient plus s'efface quand les autres avancent.
        h.ajoute(Mesure(0x0C, 0.0, 200_000))
        assertTrue(h.serie(0x0D).isEmpty())
        assertEquals(1, h.serie(0x0C).size)
    }

    @Test fun `a shorter window, and a clock that jumps back, are handled`() {
        val h = Derive.Historique(secondes = 10)
        h.ajoute(Mesure(0x0C, 1.0, 100_000)); h.ajoute(Mesure(0x0C, 2.0, 105_000)); h.ajoute(Mesure(0x0C, 3.0, 111_000))
        assertEquals(listOf(2.0, 3.0), h.serie(0x0C).map { it.second })
        h.ajoute(Mesure(0x0C, 4.0, 50_000))  // l'heure a reculé : on repart de là
        assertEquals(listOf(4.0), h.serie(0x0C).map { it.second })
    }

    @Test fun `boost and rail pressure in bar`() {
        assertEquals(1.2, Derive.turboBar(mapOf(0x0B to 220.0, 0x33 to 100.0))!!, 1e-9)
        assertEquals(1.187, Derive.turboBar(mapOf(0x0B to 220.0))!!, 1e-9)  // sans baromètre : 101,3 kPa
        assertNull(Derive.turboBar(mapOf(0x0B to 0.0)))
        assertNull(Derive.turboBar(emptyMap()))
        assertEquals(1350.0, Derive.rampeBar(mapOf(0x23 to 135_000.0))!!, 1e-9)
        assertEquals(1350.0, Derive.rampeBar(mapOf(0x59 to 135_000.0))!!, 1e-9)
        assertNull(Derive.rampeBar(emptyMap()))
    }

    @Test fun `power and torque are estimated from the air flow`() {
        // 150 g/s d'air à pleine charge, sans lambda : 150 / 17,5 × 17,1 kW × 1,36 = 199 ch
        val pleine = mapOf(0x10 to 150.0, 0x04 to 95.0, 0x0C to 4000.0)
        assertEquals(199.3, Derive.puissanceCh(pleine)!!, 0.1)
        assertEquals(199.3 / 1.36 * 1000 * 60 / (2 * Math.PI * 4000), Derive.coupleNm(pleine)!!, 0.5)
        // La sonde lambda, quand elle n'est pas saturée, donne le rapport.
        assertEquals(20.0 / (14.5 * 1.5) * 17.1 * 1.36, Derive.puissanceCh(mapOf(0x10 to 20.0, 0x24 to 1.5))!!, 1e-6)
        // Charge partielle sans lambda : mélange pauvre.
        assertEquals(20.0 / 30 * 17.1 * 1.36, Derive.puissanceCh(mapOf(0x10 to 20.0, 0x24 to 2.0, 0x04 to 30.0))!!, 1e-6)
        assertNull(Derive.puissanceCh(emptyMap()))
        assertNull(Derive.coupleNm(mapOf(0x10 to 10.0, 0x0C to 400.0)))  // sous 600 tr/min : pas de couple
    }
}
