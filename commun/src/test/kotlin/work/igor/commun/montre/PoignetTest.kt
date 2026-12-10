package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.connect.contrat.CommandeMusique
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.SorteDemande

/** Trouver le téléphone et la musique : les règles, sans Android. */
class PoignetTest {
    @Test fun `trouver le telephone sonne si le reglage le veut, s'arrete toujours`() {
        assertEquals(GesteTrouver.Sonner, TrouverRegles.geste(SorteDemande.TrouverTelephone, voulu = true))
        assertNull(TrouverRegles.geste(SorteDemande.TrouverTelephone, voulu = false))
        assertEquals(GesteTrouver.Arreter, TrouverRegles.geste(SorteDemande.TrouverTelephoneFin, voulu = true))
        assertEquals(GesteTrouver.Arreter, TrouverRegles.geste(SorteDemande.TrouverTelephoneFin, voulu = false))
        assertNull(TrouverRegles.geste(SorteDemande.Musique, voulu = true))
        assertEquals(120_000L, TrouverRegles.DUREE_MS)
    }

    @Test fun `les commandes de musique de la montre`() {
        assertEquals(CommandeLecteur.Bascule, MusiqueRegles.commande(CommandeMusique.BASCULE))
        assertEquals(CommandeLecteur.Lecture, MusiqueRegles.commande(CommandeMusique.LECTURE))
        assertEquals(CommandeLecteur.Pause, MusiqueRegles.commande(CommandeMusique.PAUSE))
        assertEquals(CommandeLecteur.Suivant, MusiqueRegles.commande(CommandeMusique.SUIVANT))
        assertEquals(CommandeLecteur.Precedent, MusiqueRegles.commande(CommandeMusique.PRECEDENT))
        assertEquals(CommandeLecteur.VolumePlus, MusiqueRegles.commande(CommandeMusique.VOLUME_PLUS))
        assertEquals(CommandeLecteur.VolumeMoins, MusiqueRegles.commande(CommandeMusique.VOLUME_MOINS))
        assertNull(MusiqueRegles.commande("ejecter"))
        assertNull(MusiqueRegles.commande(null))
    }

    @Test fun `ce qui joue devient Musique, en secondes et en pourcentage`() {
        assertEquals(Musique(true, "Un titre", "Un groupe", "Un album", 215, 61, 47),
            MusiqueRegles.musique(true, "Un titre", "Un groupe", "Un album", 215_400, 61_900, 7, 15))
    }

    @Test fun `les vides deviennent nuls, les nombres faux aussi`() {
        assertEquals(Musique(false), MusiqueRegles.musique(false, " ", "", null, -1, -5, 3, 0))
        assertEquals(Musique(false, volume = 100), MusiqueRegles.musique(false, null, null, null, null, null, 20, 15))
    }
}
