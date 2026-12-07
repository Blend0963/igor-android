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
        assertEquals(ResumeGuidage("Le bureau", "300 m · Tournez à droite"), r.copy(fleche = null))
    }

    @Test fun leResumePorteLaDistanceRestante() {
        assertEquals(1_234.0, GuidageEnCours.resume("Le bureau", null, restantM = 1_234.0).restantM)
        assertEquals(null, GuidageEnCours.resume("Le bureau", null).restantM)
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

    @Test fun jamaisDansLaVoitureLeGuidageContinueTantQuOnAvance() {
        // Un guidage à pied, ou une voiture sans Bluetooth connu : la règle des 3 minutes ne s'applique pas.
        val v = VeilleVoiture()
        var m = 5_000.0
        for (minute in 0..60) {
            assertFalse("minute $minute", v.regarde(enVoiture = false, maintenant = minute * 60_000L, restantM = m))
            m -= 80.0 // on marche : 80 m par minute
        }
    }

    // --- le plafond du guidage hors de la voiture (à pied) ---

    @Test fun aPiedVingtMinutesSansAvancerLeGuidageSArrete() {
        val v = VeilleVoiture()
        assertFalse(v.regarde(false, 0, 2_000.0))
        assertFalse(v.regarde(false, 5 * 60_000L, 1_500.0)) // a avancé : le compte repart d'ici
        // Arrêté sur place, le GPS qui tremble un peu : ce n'est pas avancer.
        assertFalse(v.regarde(false, 10 * 60_000L, 1_510.0))
        assertFalse(v.regarde(false, 20 * 60_000L, 1_490.0))
        assertFalse(v.regarde(false, 5 * 60_000L + VeilleVoiture.SANS_PROGRES_MS - 1, 1_495.0))
        assertTrue(v.regarde(false, 5 * 60_000L + VeilleVoiture.SANS_PROGRES_MS, 1_495.0))
    }

    @Test fun aPiedSansDistanceConnueVingtMinutesArretent() {
        val v = VeilleVoiture()
        assertFalse(v.regarde(false, 0))
        assertFalse(v.regarde(false, VeilleVoiture.SANS_PROGRES_MS - 1))
        assertTrue(v.regarde(false, VeilleVoiture.SANS_PROGRES_MS))
    }

    @Test fun aPiedQuatreHeuresAuPlus() {
        val v = VeilleVoiture()
        var m = 100_000.0
        var t = 0L
        while (t < VeilleVoiture.PLAFOND_MS) {
            assertFalse("à ${t / 60_000} min", v.regarde(false, t, m))
            t += 60_000; m -= 100.0
        }
        assertTrue(v.regarde(false, VeilleVoiture.PLAFOND_MS, m))
    }

    @Test fun dansLaVoitureLePlafondNeComptePas() {
        // Un bouchon de 30 minutes, ou un long trajet, dans la voiture : seule la règle de la voiture vaut.
        val v = VeilleVoiture()
        assertFalse(v.regarde(true, 0, 50_000.0))
        assertFalse(v.regarde(true, 30 * 60_000L, 50_000.0))
        assertFalse(v.regarde(true, 5 * 60 * 60_000L, 40_000.0))
    }

    @Test fun unNouveauGuidageRepartDeZeroPourLePlafond() {
        val v = VeilleVoiture()
        v.regarde(false, 0, 1_000.0)
        v.remet()
        assertFalse(v.regarde(false, VeilleVoiture.SANS_PROGRES_MS + 1, 3_000.0))
        assertFalse(v.regarde(false, 2 * VeilleVoiture.SANS_PROGRES_MS, 3_000.0))
        assertTrue(v.regarde(false, 2 * VeilleVoiture.SANS_PROGRES_MS + 1, 3_000.0))
    }

    @Test fun lesPlafondsSontDeVingtMinutesEtQuatreHeures() {
        assertEquals(20 * 60_000L, VeilleVoiture.SANS_PROGRES_MS)
        assertEquals(4 * 60 * 60_000L, VeilleVoiture.PLAFOND_MS)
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
