package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** La part du téléphone d'un trajet guidé en voiture (croquis 147, B) : tracé, distance, arrivée, péages. */
class PartGuideeTest {
    /** Vers l'est, un point tous les [pas] mètres environ, un toutes les [s] secondes. */
    private fun roule(p: PartGuidee, de: Long, n: Int, pas: Double = 100.0, s: Long = 5_000, lat: Double = 48.0): Long {
        var t = de
        repeat(n) { i -> p.position(PointGeo(lat, 2.0 + i * pas / 74_400.0), t); t += s }
        return t
    }

    @Test fun `a guided trip gives the phone's part, with the destination when arrived`() {
        val p = PartGuidee("Lyon", peagesEur = 24.6)
        val fin = roule(p, 1_000_000, 101)
        val part = p.termine(fin, arrive = true)!!
        assertEquals(10_000.0, part.distanceM, 150.0)
        assertEquals(1_000_000, part.debut)
        assertEquals("Lyon", part.arrivee)
        assertEquals(24.6, part.peagesEur!!, 0.0)
        assertEquals(true, part.peagesEstime)
        assertTrue(part.trace.size in 2..101)
        assertNotNull(part.json())
    }

    @Test fun `stopped on the way, no destination and no tolls are claimed`() {
        val p = PartGuidee("Lyon", peagesEur = 24.6)
        val part = p.termine(roule(p, 0, 40), arrive = false)!!
        assertNull(part.arrivee)
        assertNull(part.peagesEur)
    }

    @Test fun `too short a trip is not kept`() {
        val p = PartGuidee("Boulangerie")
        assertNull(p.termine(roule(p, 0, 4), arrive = true))  // 300 m
        val q = PartGuidee(null)
        assertNull(q.termine(0, arrive = true))
    }

    @Test fun `a jump of the position (bad fix) is not counted as distance`() {
        val p = PartGuidee(null)
        var t = 0L
        for (i in 0 until 40) {
            if (i == 20) { p.position(PointGeo(45.0, 5.0), t); t += 5_000 }  // 400 km en 5 s : un faux relevé
            p.position(PointGeo(48.0, 2.0 + i * 100 / 74_400.0), t); t += 5_000
        }
        assertEquals(3_900.0, p.termine(t, arrive = false)!!.distanceM, 150.0)
    }

    @Test fun `close positions are not all kept in the trace`() {
        val p = PartGuidee(null)
        val t = roule(p, 0, 600, pas = 10.0, s = 1_000)  // 6 km, un point tous les 10 m
        val part = p.termine(t, arrive = true)!!
        assertTrue("${part.trace.size}", part.trace.size <= 260)
    }
}
