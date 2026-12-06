package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Mesure

/** « Recaler le kilométrage » dans le carnet : à l'arrêt seulement, un nombre entier de 0 à 2 000 000, confirmé. */
class RecalageKmTest {
    private val t = Jeu.MAINTENANT
    private fun aVitesse(kmh: Double) = Jeu.LECTURE.copy(mesures = Jeu.LECTURE.mesures + (Pids.VITESSE to Mesure(Pids.VITESSE, kmh, t)))

    @Test fun `a l'arret le pave s'ouvre, les touches font un nombre, valider demande confirmation`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvreRecalage(Jeu.CONTACT)
        assertEquals("", e.saisieKm)
        for (k in listOf("1", "2", "0", "0", "0")) e.tapeKm(ToucheKm.Chiffre(k))
        e.tapeKm(ToucheKm.Retour)
        e.tapeKm(ToucheKm.Chiffre("5"))
        assertEquals("12005", e.saisieKm)
        assertNull(e.demande(GesteAutoradio.RecalerKm(12_005), Jeu.CONTACT))
        assertNull(e.saisieKm)
        assertNotNull(e.confirmation)
        assertTrue(e.confirmation!!.detail.contains(Textes.entier(12_005) + " km"))
        assertEquals(GesteAutoradio.RecalerKm(12_005), e.confirme(Jeu.CONTACT, t))
    }

    @Test fun `pas de zero en tete, sept chiffres au plus, effacer tout`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvreRecalage(Jeu.CONTACT)
        e.tapeKm(ToucheKm.Chiffre("0")); e.tapeKm(ToucheKm.Chiffre("0"))
        assertEquals("0", e.saisieKm)
        e.tapeKm(ToucheKm.Chiffre("7"))
        assertEquals("7", e.saisieKm)
        repeat(9) { e.tapeKm(ToucheKm.Chiffre("9")) }
        assertEquals("7999999", e.saisieKm)
        e.tapeKm(ToucheKm.Vider)
        assertEquals("", e.saisieKm)
    }

    @Test fun `en roulant le pave ne s'ouvre pas, et se ferme s'il etait ouvert`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvreRecalage(aVitesse(30.0))
        assertNull(e.saisieKm); assertTrue(e.refus!!.contains("l'arrêt"))
        e.ouvreRecalage(aVitesse(4.0))
        assertEquals("", e.saisieKm)
        e.recoit(aVitesse(40.0), null, t)
        assertNull(e.saisieKm); assertNotNull(e.refus)
    }

    @Test fun `hors bornes ou en roulant rien ne part, meme confirme`() {
        val e = EtatEcrans(Onglet.Carnet)
        assertNull(e.demande(GesteAutoradio.RecalerKm(2_000_001), Jeu.CONTACT)); assertNull(e.confirmation); assertNotNull(e.refus)
        assertNull(e.demande(GesteAutoradio.RecalerKm(-1), Jeu.CONTACT)); assertNull(e.confirmation)
        assertNull(e.demande(GesteAutoradio.RecalerKm(1000), aVitesse(50.0))); assertNull(e.confirmation)
        e.demande(GesteAutoradio.RecalerKm(1000), Jeu.CONTACT)
        assertNull(e.confirme(aVitesse(50.0), t)); assertNotNull(e.refus)
    }

    @Test fun `retour et changement d'onglet ferment le pave`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvreRecalage(Jeu.CONTACT)
        assertTrue(e.retour()); assertNull(e.saisieKm)
        e.ouvreRecalage(Jeu.CONTACT)
        e.va(Onglet.Route); assertNull(e.saisieKm)
    }
}
