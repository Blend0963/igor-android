package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Croquis 242 : tout ici est inventé. */
class PleinProposeTest {
    private fun lit(titre: String, texte: String, prix: Double? = 1.689, estime: Double? = 46.0, paquet: String = "banque.essai", cat: String? = null) =
        MontantPaye.lit(paquet, cat, titre, texte, prix, estime)

    @Test fun `un paiement ordinaire`() {
        for (s in listOf("Paiement de 77,70 € chez Station des Tilleuls", "Achat 77.70 EUR", "Votre carte a été débitée de 77,70€", "You paid €77.70", "Paiement carte 1234 : 77,70 €"))
            assertEquals(s, 77.7, lit("Banque", s))
        assertEquals(77.7, lit("Station des Tilleuls", "77,70 € avec Visa ••1234", paquet = "com.google.android.apps.walletnfcrel"))
        assertEquals(77.7, lit("Paiement", "77,70\u00a0€"))
        assertEquals("un titre qui finit par un chiffre", 77.7, lit("Paiement Station 24", "77,70 €"))
        assertEquals(77.7, lit("Banque", "Paiement validé : 77,70 €"))
        assertNull("les courses d'après : trop pour ce qui a été brûlé", lit("Banque", "Paiement de 60,50 €", estime = 12.0))
    }

    @Test fun `tout ce qui n'est pas ce paiement est laissé`() {
        for (s in listOf("Virement reçu de 77,70 €", "Paiement refusé 77,70 €", "Paiement de 77,70 €, solde 412,10 €", "Achat 12,00 € et 14,00 €", "Bonjour, 77,70 € merci", "Remboursement carte 77,70 €", "Carte : 1 277,70 €", "Achat 2,10 €", "Autorisation carte 77,70 €", "Paiement de 77,70 € échoué", "Paiement annulé 77,70 €", "Paiement de 77,70 € à confirmer", "Paiement de 77,70 € n'a pas abouti"))
            assertNull(s, lit("Banque", s))
        assertNull(lit("Léa", "Tu as payé 77,70 € ?", cat = "msg"))
    }

    @Test fun `la somme bloquée par un automate n'est pas crue`() {
        assertNull(lit("Banque", "Paiement de 120,00 €"))
        assertNull(lit("Banque", "Paiement de 150 €", prix = null, estime = null))
        assertEquals(80.0, lit("Banque", "Paiement de 80,00 €", estime = 47.0))
        assertNull(lit("Banque", "Paiement de 250,20 €"))
    }

    @Test fun `les litres et les nombres tapés`() {
        assertEquals(46.0, PleinPropose.litres(77.7, 1.689))
        assertNull(PleinPropose.litres(77.7, null)); assertNull(PleinPropose.litres(290.0, 1.0)); assertNull(PleinPropose.litres(1.0, 1.7))
        assertEquals(77.7, PleinPropose.tape(" 77,70 € ")); assertEquals(60.0, PleinPropose.tape("60"))
        for (s in listOf("", "abc", "1,2,3", "2", "400", "77,705", "-5", "1e2")) assertNull(s, PleinPropose.tape(s))
    }

    @Test fun `le ticket`() {
        assertEquals(TicketPlein(77.69, 46.0, 1.689), LectureTicket.lit("STATION DES TILLEULS\nPOMPE 4 GAZOLE\nVOLUME 46,00 L\nPRIX 1,689 EUR/L\nTOTAL TTC 77,69 EUR\nTVA 20,00% 12,95\nHT 64,74"))
        assertEquals(TicketPlein(77.69, null, null), LectureTicket.lit("GAZOLE\nMONTANT 77,69 EUR\nTVA 12,95"))
        assertNull(LectureTicket.lit("31/12/2026 10:42\nmerci de votre visite 12.34.56.78"))
        assertNull(LectureTicket.lit(""))
    }

    @Test fun `l'attente se garde et se relit`() {
        val p = PleinAttendu("a".repeat(32), 1_000, StationPlein("Les Tilleuls « A »", 1.689), 84_512, 46.0, 77.7)
        assertEquals(p, PleinAttendu.lit(p.ecrit()))
        assertEquals(46.0, p.plein()?.litres); assertNull(p.copy(km = null).plein()); assertNull(p.copy(montant = null).plein())
        assertTrue(p.vivant(2_000)); assertTrue(!p.vivant(1_000 + PleinPropose.ATTENTE_MS)); assertTrue(!p.vivant(0))
        assertNull(PleinAttendu.lit(null)); assertNull(PleinAttendu.lit("{}"))
    }

    @Test fun `la pompe du site`() {
        val p = Pompe.lit("""{"ok":true,"at":9000000,"plein":true,"km":84512,"litres":46.2,"montant":{"eur":77.7,"a":1},"note":{"litres":40,"eur":null,"a":8000000}}""")!!
        assertEquals(84_512, p.km); assertEquals(77.7, p.montant); assertTrue(p.noteDepuis(1_000_000)); assertTrue(!p.noteDepuis(999_999))
        val vide = Pompe.lit("""{"ok":true,"at":1,"plein":false,"km":null,"litres":null,"montant":null,"note":null}""")!!
        assertNull(vide.km); assertNull(vide.note)
        assertNull(Pompe.lit("non"))
    }

    private val ici = PointGeo(48.0, 2.0)
    private var m: String? = null
    private fun arret() = ArretStation({ m }, { m = it })

    @Test fun `l'autoradio éteint avec le contact propose au redémarrage, une fois`() {
        val a = arret()
        assertNull(a.tic(true, 0.0, ici, 0))
        // Éteint : une nouvelle instance relit la place.
        val b = arret()
        assertNull(b.tic(null, null, ici, 300_000))
        assertEquals(ici.lat, b.tic(true, 0.0, ici, 301_000)?.ou?.lat)
        assertNull(b.tic(true, 0.0, ici, 302_000))
    }

    @Test fun `un feu rouge, un calage, un arrêt d'hier ne proposent rien`() {
        val a = arret()
        a.tic(true, 0.0, ici, 0); a.tic(true, 40.0, ici, 10_000)
        assertNull("roulé depuis : la place est oubliée", m)
        a.tic(true, 0.0, ici, 20_000); a.tic(false, 0.0, ici, 21_000)
        assertNull("calé dix secondes", a.tic(true, 0.0, ici, 30_000))
        assertNull(arret().tic(true, 0.0, ici, 30_000 + ArretStation.ARRET_MS + 1))
    }

    @Test fun `resté allumé pendant le plein`() {
        val a = arret()
        a.tic(true, 0.0, ici, 0); a.tic(false, 0.0, ici, 10_000); a.tic(false, 0.0, ici, 200_000)
        assertTrue(a.tic(true, 0.0, ici, 210_000) != null)
    }

    @Test fun `l'autoradio endormi avec le contact propose au réveil, sans avoir lu un régime à zéro`() {
        val a = arret()
        a.tic(true, 0.0, ici, 0); a.tic(null, null, ici, 5_000); a.tic(null, null, ici, 40_000)
        assertTrue(a.tic(true, 0.0, ici, 300_000) != null)
        // Endormi d'un coup : aucun relevé entre les deux.
        val b = arret(); b.tic(true, 0.0, ici, 400_000)
        assertTrue(b.tic(true, 0.0, ici, 900_000) != null)
        // L'adaptateur muet quarante secondes au feu : rien.
        val c = arret(); m = null; c.oublie(); c.tic(true, 0.0, ici, 1_000_000); c.tic(null, null, ici, 1_035_000)
        assertNull(c.tic(true, 0.0, ici, 1_040_000))
    }

    @Test fun `la plus proche à cinquante mètres`() {
        val l = listOf(PointGeo(48.0003, 2.0), PointGeo(48.0001, 2.0))
        assertEquals(l[1], PleinPropose.laPlusProche(l, ici) { it })
        assertNull(PleinPropose.laPlusProche(listOf(PointGeo(48.001, 2.0)), ici) { it })
    }
}
