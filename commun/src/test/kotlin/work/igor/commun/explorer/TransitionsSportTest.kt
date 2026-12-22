package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les transitions de la carte Igor Sport (croquis 164, planche D) : durées, vols, rebond, cibles. */
class TransitionsSportTest {
    @Test fun lesDureesDeChaqueMouvement() {
        assertEquals(AnimationCarte(1_000, vol = true), TransitionsSport.de(MouvementCarte.EPINGLE, reduites = false))
        assertEquals(AnimationCarte(900, vol = true), TransitionsSport.de(MouvementCarte.GROUPE, reduites = false))
        assertEquals(AnimationCarte(900, vol = false), TransitionsSport.de(MouvementCarte.SEANCE, reduites = false))
        assertEquals(AnimationCarte(700, vol = false), TransitionsSport.de(MouvementCarte.PORTION, reduites = false))
        // Le volet se pose en 250 ms : la carte suit au même pas.
        assertEquals(AnimationCarte(250, vol = false), TransitionsSport.de(MouvementCarte.VOLET, reduites = false))
    }

    @Test fun animationsReduitesPlusDeVolUnGlissementDe200ms() {
        for (m in listOf(MouvementCarte.EPINGLE, MouvementCarte.GROUPE, MouvementCarte.SEANCE, MouvementCarte.PORTION)) {
            assertEquals(m.name, AnimationCarte(200, vol = false), TransitionsSport.de(m, reduites = true))
        }
        // Le volet se pose d'un coup quand les animations sont coupées : la carte aussi.
        assertEquals(AnimationCarte(0, vol = false), TransitionsSport.de(MouvementCarte.VOLET, reduites = true))
    }

    @Test fun lesChangementsDEcranGlissentEt300ms() {
        assertEquals(300, TransitionsSport.dureeEcranMs(reduites = false))
        assertTrue(TransitionsSport.glisseEcran(reduites = false))
        // Réduites : un fondu court, sans glissement.
        assertTrue(TransitionsSport.dureeEcranMs(reduites = true) < 300)
        assertFalse(TransitionsSport.glisseEcran(reduites = true))
    }

    @Test fun leRebondEnTroisTempsSansRelayoutAChaqueImage() {
        // ×1,3 tout de suite, ×1,15 à 150 ms, et c'est fini : deux poses de « icon-size », pas une par image.
        assertEquals(listOf(0L to 1.3, 150L to 1.15), TransitionsSport.etapesRebond(reduites = false))
        // Animations réduites : posée grossie, sans rebond.
        assertEquals(listOf(0L to 1.15), TransitionsSport.etapesRebond(reduites = true))
    }

    @Test fun leZoomDUnGroupeTouche() {
        // Le zoom où le groupe se sépare, quand la carte le connaît.
        assertEquals(10.4, TransitionsSport.zoomGroupe(7.0, 10.4, 12.0), 0.0)
        // Sinon deux crans de plus, au plus 12 ; jamais en arrière.
        assertEquals(9.0, TransitionsSport.zoomGroupe(7.0, null, 12.0), 0.0)
        assertEquals(12.0, TransitionsSport.zoomGroupe(11.5, null, 12.0), 0.0)
        assertEquals(12.5, TransitionsSport.zoomGroupe(12.5, null, 12.0), 0.0)
        // Un zoom de séparation qui ne rapproche pas : la règle de secours.
        assertEquals(9.0, TransitionsSport.zoomGroupe(7.0, 6.0, 12.0), 0.0)
    }

    @Test fun leZoomDUnDepartTouche() {
        assertEquals(TransitionsSport.ZOOM_DEPART, TransitionsSport.zoomDepart(8.0), 0.0)
        assertEquals(15.2, TransitionsSport.zoomDepart(15.2), 0.0)
    }

    @Test fun laTailleDeLEpingleTouchee() {
        assertEquals("""["case",["==",["get","id"],"osm-r12"],1.3,1.0]""", StyleDepartsSport.tailleEpingle("osm-r12", 1.3))
        assertEquals("1.0", StyleDepartsSport.tailleEpingle(null, 1.3))
    }
}
