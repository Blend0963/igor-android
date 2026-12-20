package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.LieuTrame

/** Croquis 152 : la fenêtre « Étapes » de l'autoradio, et le bouton « étape » qui l'ouvre. */
class EtapesAutoradioTest {
    @Test fun `up, down and remove become the order sent to the phone`() {
        assertEquals(GesteTrajet.Etapes(3, listOf(1, 0, 2)), EtapesAutoradio.monte(3, 1))
        assertEquals(GesteTrajet.Etapes(3, listOf(0, 2, 1)), EtapesAutoradio.descend(3, 1))
        assertEquals(GesteTrajet.Etapes(3, listOf(0, 2)), EtapesAutoradio.retire(3, 1))
        assertEquals(GesteTrajet.Etapes(2, null), EtapesAutoradio.auto(2))
        // Aux bords, ou hors de la liste : rien à envoyer.
        assertNull(EtapesAutoradio.monte(3, 0))
        assertNull(EtapesAutoradio.descend(3, 2))
        assertNull(EtapesAutoradio.retire(2, 5))
    }

    @Test fun `the step button opens the steps window once there is a step`() {
        val sans = DestinationTrame("Maison", 48.9, 2.3)
        val avec = sans.copy(etapes = listOf(LieuTrame("Boulangerie", 48.8, 2.2)))
        fun action(d: DestinationTrame) = Boutons.vue(EntreeBoutons(EtatColonne.Guide, true, true, d, ModeVoix.TOUT)).boutons.first { it.bouton == Bouton.Etape }.action
        assertEquals(ActionBouton.Ouvrir(SorteRecherche.Etape), action(sans))
        assertEquals(ActionBouton.Etapes, action(avec))
    }

    @Test fun `three steps at most, so adding is offered below three`() {
        assertEquals(true, EtapesAutoradio.peutAjouter(2))
        assertEquals(false, EtapesAutoradio.peutAjouter(3))
    }
}
