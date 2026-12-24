package work.igor.commun.explorer.bloc

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

class VolBlocTest {
    private val ici = PointGeo(48.8568, 2.348)
    private val m0 = MargesVue(84.0, 402.0, 0.0, 0.0); private val m1 = MargesVue(80.0, 110.0, 0.0, 0.0)
    private fun vue(zoom: Double = 14.85, cap: Double = -32.0) = VueBloc(ici, zoom, cap, 52.0, 411.0, 914.0, m0)

    @Test fun `un vol part d'ici et arrive juste`() {
        val la = PointGeo(48.9, 2.5)
        for (saute in listOf(true, false)) {
            val v = VolBloc(vue(), la, 11.4, 20.0, m1, 2400, saute)
            val a = v.a(0); val b = v.a(2400); val c = v.a(9000)
            assertEquals(ici.lat, a.centre.lat, 1e-9); assertEquals(14.85, a.zoom, 1e-9); assertEquals(-32.0, a.cap, 1e-9); assertEquals(m0, a.marges)
            assertEquals(la, b.centre); assertEquals(11.4, b.zoom, 1e-9); assertEquals(20.0, b.cap, 1e-9); assertEquals(m1, b.marges); assertEquals(b, c)
            // La fin rejoint le but sans saut.
            val f = v.a(2399); assertEquals(la.lat, f.centre.lat, 1e-3); assertEquals(la.lon, f.centre.lon, 1e-3); assertEquals(11.4, f.zoom, 1e-2)
        }
    }

    @Test fun `loin, le vol s'eleve au-dessus des deux bouts`() {
        val v = VolBloc(vue(), PointGeo(43.3, 5.4), 14.85, 0.0, m0, 2000, true)
        val plusHaut = (0..20).minOf { v.a(it * 100L).zoom }
        assertTrue("$plusHaut", plusHaut < 8)
        assertTrue((0..20).all { v.a(it * 100L).zoom.isFinite() && v.a(it * 100L).centre.lat in 43.0..49.0 })
    }

    @Test fun `sur place, seul le zoom change`() {
        for (z in listOf(5.0, 17.0, 14.85)) {
            val v = VolBloc(vue(), ici, z, -32.0, m0, 1000, true)
            var avant = v.a(0).zoom
            for (t in 50L..1000L step 50) { val p = v.a(t); assertEquals(ici.lat, p.centre.lat, 1e-9); assertTrue(if (z < 14) p.zoom <= avant + 1e-9 else p.zoom >= avant - 1e-9); avant = p.zoom }
        }
    }

    @Test fun `le cap prend le plus court chemin`() {
        val v = VolBloc(vue(cap = 170.0), ici, 14.85, -170.0, m0, 1000, false)
        assertTrue((0..10).all { abs(v.a(it * 100L).cap) >= 170 - 1e-6 })
    }

    @Test fun `la courbe est celle du croquis`() {
        assertEquals(0.0, VolBloc.courbe(0.0), 0.0); assertEquals(1.0, VolBloc.courbe(1.0), 0.0)
        assertEquals(0.8024, VolBloc.courbe(0.5), 1e-3)
    }
}
