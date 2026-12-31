package work.igor.voiture.portail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps

class LieuPortailTest {
    private val t = 1_000_000L
    private val lieu = LieuPortail(48.0, 2.0)
    private fun voiture(nord: Double, age: Long = 1_000) = PositionVoiture(SourceGps.Usb, 48.0 + nord / 111_195, 2.0, t - age, null)

    @Test fun `tout pres, rien a confirmer, loin si`() {
        val pres = Eloignement.de(lieu, voiture(40.0), t) as Eloignement.A
        assertEquals("À 40 m", pres.mot); assertTrue(pres.pres); assertFalse(pres.aConfirmer)
        val rue = Eloignement.de(lieu, voiture(400.0), t) as Eloignement.A; assertFalse(rue.pres); assertFalse(rue.aConfirmer)
        val loin = Eloignement.de(lieu, voiture(230_000.0), t) as Eloignement.A
        assertEquals("À 230 km", loin.mot); assertTrue(loin.aConfirmer)
    }
    @Test fun `position absente, ancienne ou a venir - a confirmer`() {
        for (v in listOf(null, voiture(0.0, 61_000), voiture(0.0, -10_000))) Eloignement.de(lieu, v, t).let { assertEquals(Eloignement.Inconnu, it); assertTrue(it.aConfirmer) }
    }
    @Test fun `sans position enregistree, pas de controle`() { assertFalse(Eloignement.de(null, null, t).aConfirmer) }
    @Test fun `positions pas encore lues, ou illisibles - a confirmer`() {
        val l = listOf(PortailVu(1, "a", EtatPortail.Pret))
        assertTrue(Eloignement.de(PortailVu.places(l, null)[0].lieu, voiture(0.0), t).aConfirmer)
        assertTrue(Eloignement.de(LieuPortail.lit("1\tx\t")[1], voiture(0.0), t).aConfirmer)
        assertFalse(Eloignement.de(PortailVu.places(l, emptyMap())[0].lieu, voiture(0.0), t).aConfirmer)
    }
    @Test fun `le plus proche en premier, sans position a la fin`() {
        val l = listOf(PortailVu(1, "a", EtatPortail.Pret), PortailVu(2, "b", EtatPortail.Pret, LieuPortail(48.1, 2.0)), PortailVu(0, "c", EtatPortail.Pret, lieu))
        assertEquals(listOf(0, 2, 1), Eloignement.range(l, voiture(0.0), t).map { it.numero })
        assertEquals(listOf(1, 2, 0), Eloignement.range(l, null, t).map { it.numero })
    }
    @Test fun `garde et relu, une ligne abimee reste a confirmer`() {
        val m = mapOf(0 to LieuPortail(47.5, 0.8, "1 rue de l'Essai, Ville"), 1 to lieu)
        assertEquals(m, LieuPortail.lit(LieuPortail.ecrit(m)))
        val i = LieuPortail.ILLISIBLE; assertEquals(mapOf(1 to LieuPortail(1.0, 2.0), 2 to i, 3 to i, 4 to i), LieuPortail.lit("1\t1.0\t2.0\t\nx\t1\t2\t\n2\t91\t0\t\n3\tNaN\t0\t\n4"))
        assertEquals("a b", LieuPortail.lit(LieuPortail.ecrit(mapOf(1 to LieuPortail(1.0, 2.0, "a\nb"))))[1]?.adresse)
        assertEquals(null, LieuPortail.ecrit(emptyMap())); assertTrue(LieuPortail.lit(null).isEmpty())
    }
}
