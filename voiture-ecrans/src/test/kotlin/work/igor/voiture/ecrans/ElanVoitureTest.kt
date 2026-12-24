package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElanVoitureTest {
    /** Lance la voiture et la laisse s'arrêter : le chemin (images) et la durée (ms). */
    private fun roule(vitesse: Float, pas: Long): Pair<Float, Long> {
        var e = TourVoiture.elan(vitesse); var chemin = 0f; var ms = 0L
        while (e != 0f && ms < 10_000) { val (c, r) = TourVoiture.lancee(e, pas); assertTrue(kotlin.math.abs(r) < kotlin.math.abs(e)); chemin += c; e = r; ms += pas }
        return chemin to ms
    }

    @Test fun `lancee, elle continue du meme cote que le doigt, puis s'arrete`() {
        val (chemin, ms) = roule(0.5f, 16)
        assertTrue("$chemin", chemin < -30f); assertTrue("$ms", ms in 1000..3000)
        assertTrue(roule(-0.5f, 16).first > 30f)
    }

    @Test fun `plus le geste est vif, plus elle va loin, jusqu'a un tour environ`() {
        assertTrue(-roule(0.2f, 16).first < -roule(0.5f, 16).first)
        assertTrue(-roule(20f, 16).first in 45f..60f)
    }

    @Test fun `un doigt arrete avant de lacher ne la lance pas`() {
        assertEquals(0f, TourVoiture.elan(0f), 0f); assertEquals(0f, TourVoiture.elan(0.03f), 0f)
    }

    @Test fun `un autoradio lent la mene au meme endroit`() { assertEquals(roule(0.5f, 16).first, roule(0.5f, 48).first, 3f) }
}
