package work.igor.commun.guidage

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.Bandeau

class GuidageEnCoursTest {
    @After fun nettoie() { GuidageEnCours.publie(null); GuidageEnCours.arrete = null }

    // --- le texte court de la notification « Guidage en cours » ---

    @Test fun laProchaineManoeuvreAvecSaDistance() {
        val r = GuidageEnCours.resume("Le bureau", Bandeau("arrow-right", "300 m", "Tournez à droite"))
        assertEquals(ResumeGuidage("Le bureau", "300 m · Tournez à droite"), r)
    }

    @Test fun sansDistanceLeTexteSeul() {
        val r = GuidageEnCours.resume("Le bureau", Bandeau("routes", "", "Route déviée · nouvel itinéraire", sorte = "attente"))
        assertEquals("Route déviée · nouvel itinéraire", r.texte)
    }

    @Test fun avantLePremierBandeauLaDestination() {
        assertEquals("Vers Le bureau", GuidageEnCours.resume("Le bureau", null).texte)
        // Sans nom (un point touché sur la carte) : rien d'inventé.
        assertEquals("Vers la destination", GuidageEnCours.resume("", null).texte)
    }

    @Test fun unTexteTropLongEstCoupe() {
        val r = GuidageEnCours.resume("X", Bandeau("arrow-right", "1,2 km", "Tournez à droite sur " + "la très longue avenue ".repeat(10)))
        assertTrue(r.texte.length <= GuidageEnCours.TEXTE_MAX)
        assertTrue(r.texte.endsWith("…"))
    }

    // --- le pont entre le moteur d'Explorer et l'application ---

    @Test fun lePontPublieEtEfface() {
        assertFalse(GuidageEnCours.actif)
        GuidageEnCours.publie(ResumeGuidage("Le bureau", "Vers Le bureau"))
        assertTrue(GuidageEnCours.actif)
        assertEquals("Le bureau", GuidageEnCours.resume.value?.destination)
        GuidageEnCours.publie(null)
        assertFalse(GuidageEnCours.actif)
        assertNull(GuidageEnCours.resume.value)
    }

    @Test fun arreterSansMoteurNeFaitRien() {
        assertFalse(GuidageEnCours.arreter())
        var appels = 0
        GuidageEnCours.arrete = { appels++ }
        assertTrue(GuidageEnCours.arreter())
        assertEquals(1, appels)
    }

    // --- « plus dans la voiture depuis 3 minutes » ---

    @Test fun jamaisDansLaVoitureLeGuidageContinue() {
        // Un guidage à pied, ou une voiture sans Bluetooth connu : la règle ne s'applique pas.
        val v = VeilleVoiture()
        assertFalse(v.regarde(enVoiture = false, maintenant = 0))
        assertFalse(v.regarde(enVoiture = false, maintenant = 60 * 60_000L))
    }

    @Test fun sortiDeLaVoitureTroisMinutesLeGuidageSArrete() {
        val v = VeilleVoiture()
        assertFalse(v.regarde(true, 0))
        assertFalse(v.regarde(false, 10_000))
        assertFalse(v.regarde(false, 10_000 + VeilleVoiture.DELAI_MS - 1))
        assertTrue(v.regarde(false, 10_000 + VeilleVoiture.DELAI_MS))
    }

    @Test fun revenuDansLaVoitureAvantTroisMinutesLeCompteRepart() {
        val v = VeilleVoiture()
        v.regarde(true, 0)
        v.regarde(false, 1_000)
        assertFalse(v.regarde(true, 120_000))
        assertFalse(v.regarde(false, 130_000))
        assertFalse(v.regarde(false, 130_000 + VeilleVoiture.DELAI_MS - 1))
        assertTrue(v.regarde(false, 130_000 + VeilleVoiture.DELAI_MS))
    }

    @Test fun unNouveauGuidageOublieLaVoiture() {
        val v = VeilleVoiture()
        v.regarde(true, 0)
        v.regarde(false, 1_000)
        v.remet()
        assertFalse(v.regarde(false, 1_000 + 2 * VeilleVoiture.DELAI_MS))
    }

    @Test fun leDelaiEstDeTroisMinutes() = assertEquals(180_000L, VeilleVoiture.DELAI_MS)
}
