package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'onde de la voix ne dit que ce que le micro entend. */
class OndeVoixTest {
    @Test fun `au silence une ligne droite qui n'avance pas`() {
        assertEquals(0f, OndeVoix.hauteur(0f), 0f); assertEquals(0f, OndeVoix.hauteur(0.03f), 0f)
        assertFalse(OndeVoix.avance(OndeVoix.hauteur(0f), reduit = false))
    }

    @Test fun `la hauteur est le niveau du micro`() {
        assertEquals(0.3f, OndeVoix.hauteur(0.3f), 0f); assertEquals(1f, OndeVoix.hauteur(1.4f), 0f)
        assertTrue(OndeVoix.avance(0.3f, reduit = false))
    }

    @Test fun `avec les mouvements reduits elle suit la voix sans avancer`() {
        assertEquals(0.8f, OndeVoix.hauteur(0.8f), 0f)
        assertFalse(OndeVoix.avance(0.8f, reduit = true))
    }
}
