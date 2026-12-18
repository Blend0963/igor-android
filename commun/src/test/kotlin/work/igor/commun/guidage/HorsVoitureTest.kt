package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 144, n° 3 et 4 : le guidage en pause quand on quitte la voiture, repris seul au retour. */
class HorsVoitureTest {
    private val min = 60_000L
    private val h = HorsVoiture()

    @Test fun `quitter la voiture 2 min a pied met en pause, revenir reprend`() {
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(0, guidageVoiture = true, enVoiture = true, vitesseMs = 0.0))
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(10_000, true, enVoiture = false, vitesseMs = 1.2))
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(10_000 + 2 * min - 1, true, false, 1.2))
        assertEquals(HorsVoiture.Suite.PAUSE, h.tic(10_000 + 2 * min, true, false, 1.2))
        assertTrue(h.enPause)
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(30 * min, true, false, 0.0))
        assertEquals(HorsVoiture.Suite.REPRISE, h.tic(40 * min, true, enVoiture = true, vitesseMs = 0.0))
        assertFalse(h.enPause)
    }

    @Test fun `jamais vu dans la voiture (guidage sans autoradio), jamais de pause`() {
        for (t in 0..60L) assertEquals(HorsVoiture.Suite.RIEN, h.tic(t * min, true, false, 0.0))
    }

    @Test fun `un Bluetooth qui saute en roulant ne met pas en pause`() {
        h.tic(0, true, true, 30.0)
        for (t in 1..10L) assertEquals(HorsVoiture.Suite.RIEN, h.tic(t * min, true, false, 30.0))
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(11 * min, true, true, 30.0))
    }

    @Test fun `une pause de plus de 12 h abandonne le guidage`() {
        h.tic(0, true, true, 0.0); h.tic(1, true, false, 0.0)
        assertEquals(HorsVoiture.Suite.PAUSE, h.tic(2 * min + 1, true, false, 0.0))
        assertEquals(HorsVoiture.Suite.ABANDON, h.tic(2 * min + 1 + 12 * 60 * min, true, false, 0.0))
        assertFalse(h.enPause)
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(13 * 60 * min, true, true, 0.0))
    }

    @Test fun `guidage arrete, tout s oublie`() {
        h.tic(0, true, true, 0.0); h.tic(1, true, false, 0.0); h.tic(2 * min + 1, true, false, 0.0)
        assertTrue(h.enPause)
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(3 * min, guidageVoiture = false, enVoiture = false, vitesseMs = 0.0))
        assertFalse(h.enPause)
        assertEquals(HorsVoiture.Suite.RIEN, h.tic(4 * min, false, true, 0.0))
    }
}
