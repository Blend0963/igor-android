package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.GesteTrajet

/** La rangée des boutons du GPS : visibles, grisés, et le geste de chacun. */
class BoutonsTest {
    private val maison = Favori("Maison", 48.9, 2.3)
    private fun entree(etat: EtatColonne = EtatColonne.SansItineraire, tel: Boolean = true, guide: Boolean = false, voix: ModeVoix = ModeVoix.TOUT, travail: Favori? = null,
        waze: Boolean = false, largeur: Int = 1024, dest: work.igor.commun.guidage.DestinationTrame? = null) = EntreeBoutons(etat, tel, guide, dest, voix, maison, travail, waze, largeur)
    private fun VueBoutons.de(b: Bouton) = boutons.first { it.bouton == b }

    @Test fun `le telephone perdu, Stop reste l'arret du guidage interrompu`() {
        val b = Boutons.vue(EntreeBoutons(EtatColonne.Interrompu, false, false, null, ModeVoix.TOUT)).boutons.first { it.bouton == Bouton.Stop }
        assertTrue(b.actif); assertEquals(ActionBouton.Trajet(work.igor.commun.guidage.GesteTrajet.Arreter), b.action)
    }

    @Test fun `no route, the row and what each does`() {
        val v = Boutons.vue(entree())
        assertTrue(v.visible); assertTrue(v.noms)
        assertEquals(listOf(Bouton.Chercher, Bouton.Maison, Bouton.Stations, Bouton.Etape, Bouton.Voix, Bouton.Stop), v.boutons.map { it.bouton })
        assertEquals(listOf("chercher", "maison", "stations", "étape", "voix", "stop"), v.boutons.map { it.nom })
        assertEquals(ActionBouton.Ouvrir(SorteRecherche.Destination), v.de(Bouton.Chercher).action)
        assertEquals(ActionBouton.Trajet(GesteTrajet.Aller(48.9, 2.3, "Maison")), v.de(Bouton.Maison).action)
        assertEquals(ActionBouton.Ouvrir(SorteRecherche.Stations), v.de(Bouton.Stations).action)
        assertEquals(ActionBouton.Ouvrir(SorteRecherche.Etape), v.de(Bouton.Etape).action)
        // Rien à arrêter : Stop grisé.
        assertFalse(v.de(Bouton.Stop).actif); assertNull(v.de(Bouton.Stop).action); assertEquals(AccentBouton.Rouge, v.de(Bouton.Stop).accent)
    }

    @Test fun `guided, Stop stops, and so does it for a destination left without answer`() {
        val v = Boutons.vue(entree(EtatColonne.Guide, guide = true, dest = Trames.MAISON))
        assertEquals(ActionBouton.Trajet(GesteTrajet.Arreter), v.de(Bouton.Stop).action); assertTrue(v.de(Bouton.Stop).actif)
        assertTrue(Boutons.vue(entree(dest = Trames.MAISON)).de(Bouton.Stop).actif)
        // Guidé : « sur le trajet » après l'étape ; jamais sans guidage ni sans téléphone.
        assertEquals(listOf(Bouton.Chercher, Bouton.Maison, Bouton.Stations, Bouton.Etape, Bouton.SurLeTrajet, Bouton.Voix, Bouton.Stop), v.boutons.map { it.bouton })
        assertEquals(ActionBouton.SurLeTrajet, v.de(Bouton.SurLeTrajet).action)
        assertTrue(Boutons.vue(entree(EtatColonne.Guide, tel = false, guide = true)).boutons.none { it.bouton == Bouton.SurLeTrajet })
    }

    @Test fun `phone away, the five that need its map are greyed`() {
        val v = Boutons.vue(entree(EtatColonne.SurLaRoute, tel = false, travail = Favori("Travail", 48.8, 2.2), waze = true))
        assertEquals(listOf(Bouton.Chercher, Bouton.Maison, Bouton.Travail, Bouton.Stations, Bouton.Etape), v.boutons.filter { !it.actif && it.bouton != Bouton.Stop }.map { it.bouton })
        assertTrue(v.boutons.filter { !it.actif }.all { it.action == null })
        assertTrue(v.de(Bouton.Voix).actif); assertTrue(v.de(Bouton.Waze).actif)
    }

    @Test fun `work only when declared, Waze only when installed, a favourite without a place is greyed`() {
        val v = Boutons.vue(entree(travail = Favori("Travail", null, null), waze = true))
        assertEquals(listOf(Bouton.Chercher, Bouton.Maison, Bouton.Travail, Bouton.Stations, Bouton.Etape, Bouton.Voix, Bouton.Waze, Bouton.Stop), v.boutons.map { it.bouton })
        assertFalse(v.de(Bouton.Travail).actif)
        assertEquals(ActionBouton.Waze("https://waze.com/ul"), v.de(Bouton.Waze).action); assertEquals(AccentBouton.Waze, v.de(Bouton.Waze).accent)
        assertEquals(ActionBouton.Waze("https://waze.com/ul?ll=48.90000,2.30000&navigate=yes"), Boutons.vue(entree(waze = true, dest = Trames.MAISON)).de(Bouton.Waze).action)
    }

    @Test fun `the voice goes all, alerts, mute, and round again`() {
        val tout = Boutons.vue(entree(voix = ModeVoix.TOUT)).de(Bouton.Voix)
        assertEquals("volume-high", tout.picto); assertEquals(ActionBouton.Voix(ModeVoix.ALERTES), tout.action); assertEquals(AccentBouton.Aucun, tout.accent)
        assertEquals(ActionBouton.Voix(ModeVoix.MUET), Boutons.vue(entree(voix = ModeVoix.ALERTES)).de(Bouton.Voix).action)
        val muet = Boutons.vue(entree(voix = ModeVoix.MUET)).de(Bouton.Voix)
        assertEquals("volume-off", muet.picto); assertEquals(ActionBouton.Voix(ModeVoix.TOUT), muet.action); assertEquals(AccentBouton.Allume, muet.accent)
    }

    @Test fun `offline the row goes, a narrow screen keeps the pictograms only`() {
        assertFalse(Boutons.vue(entree(EtatColonne.VehiculeSeul)).visible)
        assertFalse(Boutons.vue(entree(largeur = 599)).noms); assertTrue(Boutons.vue(entree(largeur = 600)).noms)
    }

    @Test fun `a place chosen, a stop on the way when guided, else the destination`() {
        val lieu = LieuChoisi("Station Un", 48.91, 2.31)
        assertEquals(GesteTrajet.Etape(48.91, 2.31, "Station Un"), Boutons.choix(lieu, SorteRecherche.Stations, guide = true))
        assertEquals(GesteTrajet.Etape(48.91, 2.31, "Station Un"), Boutons.choix(lieu, SorteRecherche.Etape, guide = true))
        assertEquals(GesteTrajet.Aller(48.91, 2.31, "Station Un"), Boutons.choix(lieu, SorteRecherche.Etape, guide = false))
        assertEquals(GesteTrajet.Aller(48.91, 2.31, "Station Un"), Boutons.choix(lieu, SorteRecherche.Destination, guide = true))
        assertEquals(60, (Boutons.choix(lieu.copy(nom = "x".repeat(90)), SorteRecherche.Destination, false) as GesteTrajet.Aller).nom.length)
        assertEquals("destination", Boutons.nom("  ")); assertEquals("Rue A", Boutons.nom(" Rue\tA "))
    }

    @Test fun `the last places chosen here, thirty kept, three shown, a name once`() {
        var l = emptyList<LieuChoisi>()
        for (i in 1..35) l = LieuxRecents.ajoute(l, LieuChoisi("Lieu $i", 48.0, 2.0))
        assertEquals(30, l.size)
        assertEquals(listOf("Lieu 35", "Lieu 34", "Lieu 33"), l.take(3).map { it.nom })
        assertEquals("Lieu 6", l.last().nom)
        l = LieuxRecents.ajoute(l, LieuChoisi("Lieu 20", 48.1, 2.1))
        assertEquals(listOf("Lieu 20", "Lieu 35", "Lieu 34"), LieuxRecents.montres(l).map { it.nom })
        assertEquals(30, l.size); assertEquals(1, l.count { it.nom == "Lieu 20" })
    }

    @Test fun `the history filtered while typing, accents and case ignored`() {
        val l = listOf(LieuChoisi("Gare de l'Est", 48.87, 2.36), LieuChoisi("Bureau", 48.85, 2.35), LieuChoisi("Écluse du Pont", 48.0, 2.0))
        assertEquals(l, LieuxRecents.filtre(l, ""))
        assertEquals(l, LieuxRecents.filtre(l, " g "))
        assertEquals(listOf("Gare de l'Est"), LieuxRecents.filtre(l, "GARE").map { it.nom })
        assertEquals(listOf("Écluse du Pont"), LieuxRecents.filtre(l, "ecluse").map { it.nom })
        assertEquals(listOf("Écluse du Pont"), LieuxRecents.filtre(l, "du  pont").map { it.nom })
        assertEquals(emptyList<LieuChoisi>(), LieuxRecents.filtre(l, "piscine"))
    }
}
