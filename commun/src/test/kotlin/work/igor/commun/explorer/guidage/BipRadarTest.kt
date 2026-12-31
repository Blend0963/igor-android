package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Le bip du radar : seulement la voix coupée, en excès de vitesse, une fois par radar. */
class BipRadarTest {
    private val muet = ModeVoix.MUET

    @Test fun `un bip, une fois, en exces et la voix coupee`() {
        val b = BipRadar()
        assertTrue(b.avance(480.0, 80, false, 95.0, muet, 1000))
        for (i in 1..9) assertFalse(b.avance(480.0 - i * 50, 80, false, 95.0, muet, 1000L + i * 1000))
        // Le radar suivant sonne à son tour.
        assertTrue(b.avance(500.0, 80, false, 95.0, muet, 12_000))
    }

    @Test fun `rien dans les limites, puis le bip des que l'on depasse`() {
        val b = BipRadar()
        assertFalse(b.avance(480.0, 80, false, 80.0, muet, 0))
        assertFalse("à 2 km/h près", b.avance(460.0, 80, false, 82.0, muet, 1000))
        assertTrue(b.avance(300.0, 80, false, 86.0, muet, 2000))
    }

    @Test fun `rien quand la voix parle deja, sans limite connue, ou pour un feu`() {
        assertFalse(BipRadar().avance(300.0, 50, false, 90.0, ModeVoix.TOUT, 0))
        assertFalse(BipRadar().avance(300.0, 50, false, 90.0, ModeVoix.ALERTES, 0))
        assertFalse(BipRadar().avance(300.0, null, false, 90.0, muet, 0))
        assertFalse(BipRadar().avance(300.0, 50, true, 90.0, muet, 0))
        assertFalse(BipRadar().avance(300.0, 50, false, null, muet, 0))
        assertFalse(BipRadar().avance(null, null, false, 90.0, muet, 0))
    }

    @Test fun `un relevé sans radar entre deux ne le fait pas sonner deux fois`() {
        val b = BipRadar()
        assertTrue(b.avance(480.0, 80, false, 95.0, muet, 0))
        assertFalse(b.avance(null, null, false, 95.0, muet, 1000))
        assertFalse(b.avance(420.0, 80, false, 95.0, muet, 2000))
        assertTrue("longtemps après, un autre", b.avance(400.0, 80, false, 95.0, muet, 60_000))
    }

    @Test fun `le son est court, doux, et laisse la musique baisser`() {
        val s = BipRadar.son()
        assertTrue(s.size < BipRadar.FREQUENCE * 0.7)
        assertTrue((0 until (BipRadar.AVANCE_S * BipRadar.FREQUENCE).toInt()).all { s[it] == 0.toShort() })
        assertTrue(s.maxOf { abs(it.toInt()) } in 8_000..12_000)
        assertEquals(0, s.last().toInt())
        // Pas de saut entre deux échantillons (un clic).
        assertTrue((1 until s.size).all { abs(s[it] - s[it - 1]) < 1600 })
    }
}
