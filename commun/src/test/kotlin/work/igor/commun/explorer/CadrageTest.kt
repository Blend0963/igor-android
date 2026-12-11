package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le cadrage d'un tracé (défaut du 11 décembre 2026 : l'aperçu montrait la France entière, Explorer aucun tracé).
 * Lieux inventés : une boucle autour d'un point fictif.
 */
class CadrageTest {
    private val centre = PointGeo(45.0, 5.0)

    /** Une boucle de [rayonM] mètres autour de [c], [n] points. */
    private fun boucle(c: PointGeo = centre, rayonM: Double = 800.0, n: Int = 120) = (0 until n).map { i ->
        val a = 2 * Math.PI * i / n
        PointGeo(c.lat + rayonM * sin(a) / 111_195.0, c.lon + rayonM * cos(a) / (111_195.0 * cos(Math.toRadians(c.lat))))
    }

    private fun dedans(points: List<PointGeo>, cam: Cadrage.Camera, l: Double, h: Double, m: MargesCadre, inclinaison: Double = 0.0) =
        points.all { p ->
            val e = Cadrage.projette(p, cam, l, h, inclinaison)!!
            e.first >= m.gauche - 0.5 && e.first <= l - m.droite + 0.5 && e.second >= m.haut - 0.5 && e.second <= h - m.bas + 0.5
        }

    @Test fun `une boucle est cadree serree, centree, tout le trace dans la zone libre`() {
        val b = boucle()
        val m = MargesCadre(32, 32, 32, 32)
        val cam = Cadrage.camera(b, 400.0, 300.0, m)!!
        assertTrue(dedans(b, cam, 400.0, 300.0, m))
        // Serré : un quart de zoom de plus et le tracé déborde.
        assertFalse(dedans(b, cam.copy(zoom = cam.zoom + 0.25), 400.0, 300.0, m))
        assertEquals(centre.lat, cam.centre.lat, 1e-4)
        assertEquals(centre.lon, cam.centre.lon, 1e-4)
        // Une boucle de 1,6 km sur 300 dp : bien plus près que la France entière (zoom 5).
        assertTrue("zoom ${cam.zoom}", cam.zoom in 12.0..15.0)
    }

    @Test fun `les panneaux sont pris en compte, le trace est centre dans ce qui reste`() {
        val b = boucle()
        val m = MargesCadre(haut = 110, droite = 72, bas = 220, gauche = 16)
        val cam = Cadrage.camera(b, 412.0, 860.0, m)!!
        assertTrue(dedans(b, cam, 412.0, 860.0, m))
        val ys = b.map { Cadrage.projette(it, cam, 412.0, 860.0)!!.second }
        val xs = b.map { Cadrage.projette(it, cam, 412.0, 860.0)!!.first }
        assertEquals((110 + 860 - 220) / 2.0, (ys.min() + ys.max()) / 2, 1.0)
        assertEquals((16 + 412 - 72) / 2.0, (xs.min() + xs.max()) / 2, 1.0)
    }

    @Test fun `la carte penchee en 3D garde tout le trace dans la zone libre`() {
        val b = boucle(rayonM = 3_000.0)
        val m = MargesCadre(110, 72, 220, 16)
        val cam = Cadrage.camera(b, 412.0, 860.0, m, inclinaison = 60.0)!!
        assertTrue(dedans(b, cam, 412.0, 860.0, m, 60.0))
        assertFalse(dedans(b, cam.copy(zoom = cam.zoom + 0.25), 412.0, 860.0, m, 60.0))
    }

    @Test fun `un seul point, ou un trace tres court, est montre de pres sans zoom extreme`() {
        val un = Cadrage.camera(listOf(centre), 400.0, 300.0, MargesCadre(32, 32, 32, 32))!!
        assertEquals(centre.lat, un.centre.lat, 1e-9); assertEquals(centre.lon, un.centre.lon, 1e-9)
        assertEquals(Cadrage.ZOOM_MAX, un.zoom, 1e-9)
        val court = Cadrage.camera(listOf(centre, PointGeo(45.00003, 5.00003)), 400.0, 300.0, MargesCadre(32, 32, 32, 32))!!
        assertEquals(Cadrage.ZOOM_MAX, court.zoom, 1e-9)
        assertEquals(45.000015, court.centre.lat, 1e-6)
    }

    @Test fun `les points invalides sont ecartes, et sans point valide il n'y a pas de cadre`() {
        val b = boucle()
        val avecFaux = b + listOf(PointGeo(0.0, 0.0), PointGeo(Double.NaN, 5.0), PointGeo(95.0, 5.0), PointGeo(45.0, 200.0))
        val cam = Cadrage.camera(avecFaux, 400.0, 300.0, MargesCadre(32, 32, 32, 32))!!
        assertEquals(Cadrage.camera(b, 400.0, 300.0, MargesCadre(32, 32, 32, 32)), cam)
        assertNull(Cadrage.camera(emptyList(), 400.0, 300.0, MargesCadre(32, 32, 32, 32)))
        assertNull(Cadrage.camera(listOf(PointGeo(0.0, 0.0), PointGeo(Double.NaN, Double.NaN)), 400.0, 300.0, MargesCadre(32, 32, 32, 32)))
        assertFalse(Cadrage.valide(PointGeo(0.0, 0.0)))
        assertTrue(Cadrage.valide(centre))
    }

    @Test fun `une carte pas encore mesuree ne donne pas de cadre, des marges trop grandes sont reduites`() {
        assertNull(Cadrage.camera(boucle(), 0.0, 0.0, MargesCadre(32, 32, 32, 32)))
        val b = boucle()
        val cam = Cadrage.camera(b, 200.0, 200.0, MargesCadre(150, 150, 150, 150))
        assertNotNull(cam)
        assertTrue(dedans(b, cam!!, 200.0, 200.0, MargesCadre(0, 0, 0, 0)))
    }
}
