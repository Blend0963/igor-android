package work.igor.commun.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le mouvement du croquis 176 : quatre durées, et les crans qu'un curseur fait sentir sous le doigt. */
class MouvementTest {
    @Test fun `quatre durées, pas plus`() {
        assertEquals(listOf(120, 220, 320, 420), listOf(Mouvement.APPUI_MS, Mouvement.ETAT_MS, Mouvement.FEUILLE_MS, Mouvement.IGOR_MS))
        assertEquals(160, Mouvement.FONDU_AUTO_MS)
        assertEquals(280, Mouvement.PAGE_MS)
    }

    @Test fun `animations réduites, il ne reste qu'un fondu court`() {
        assertEquals(Mouvement.APPUI_MS, Mouvement.duree(Mouvement.FEUILLE_MS, reduit = true))
        assertEquals(Mouvement.FEUILLE_MS, Mouvement.duree(Mouvement.FEUILLE_MS, reduit = false))
    }

    @Test fun `un curseur fait sentir un cran tous les dix pour cent`() {
        assertFalse(Mouvement.cranFranchi(0.31f, 0.38f))
        assertTrue(Mouvement.cranFranchi(0.38f, 0.41f))
        assertTrue(Mouvement.cranFranchi(0.41f, 0.38f))
        assertFalse(Mouvement.cranFranchi(0.40f, 0.40f))
    }

    @Test fun `les deux butées d'un curseur se sentent, une seule fois`() {
        assertTrue(Mouvement.buteeAtteinte(0.97f, 1f))
        assertTrue(Mouvement.buteeAtteinte(0.02f, 0f))
        assertFalse(Mouvement.buteeAtteinte(1f, 1f))
        assertFalse(Mouvement.buteeAtteinte(0.5f, 0.6f))
    }

    @Test fun `un pas choisi d'un curseur à paliers fait un cran à chaque palier`() {
        assertTrue(Mouvement.cranFranchi(0.24f, 0.26f, pas = 0.25f))
        assertFalse(Mouvement.cranFranchi(0.26f, 0.40f, pas = 0.25f))
    }
}
