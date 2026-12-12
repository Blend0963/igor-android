package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La zone que montre une caméra penchée : un trapèze, couvert par une boîte (Gares, recherche dans la zone regardée). */
class ZoneVisibleTest {
    private val defense = PointGeo(48.892, 2.238)

    @Test fun `flat, the zone is the screen rectangle (same as Carreaux vue)`() {
        val plat = Carreaux.vue(defense, 15.0, 400, 800)
        val v = ZoneVisible.vue(defense, 15.0, 0.0, 0.0, 400, 800)
        assertEquals(plat.ouest, v.ouest, 1e-5); assertEquals(plat.est, v.est, 1e-5)
        assertEquals(plat.sud, v.sud, 1e-5); assertEquals(plat.nord, v.nord, 1e-5)
    }

    @Test fun `pitched at 60 degrees, the top of the screen sees much further, the bottom a little nearer`() {
        val k = ZoneVisible.trapeze(400, 800, 60.0)
        val (bas, haut) = k[0].second to k[2].second
        assertEquals(2.37 * 800, haut, 10.0)   // 2,37 hauteurs d'écran devant, contre 0,5 à plat
        assertEquals(-0.63 * 800, bas, 10.0)
        assertTrue(k[2].first > 2 * k[1].first) // le haut plus large que le bas
    }

    @Test fun `the pitch is bounded, and so is the far edge`() {
        assertEquals(ZoneVisible.trapeze(400, 800, 60.0), ZoneVisible.trapeze(400, 800, 85.0))
        assertTrue(ZoneVisible.trapeze(400, 800, 60.0)[2].second <= ZoneVisible.LOIN_MAX * 800)
    }

    @Test fun `the bearing turns the zone - looking east, the far side is east`() {
        val p = 650.0 // m
        val nord = PointGeo(defense.lat + p / 111_320.0, defense.lon)
        val est = PointGeo(defense.lat, defense.lon + p / (111_320.0 * Math.cos(Math.toRadians(defense.lat))))
        val versNord = ZoneVisible.vue(defense, 17.0, 0.0, 60.0, 400, 800)
        assertTrue(versNord.contient(nord)); assertFalse(versNord.contient(est))
        val versEst = ZoneVisible.vue(defense, 17.0, 90.0, 60.0, 400, 800)
        assertTrue(versEst.contient(est)); assertFalse(versEst.contient(nord))
        // À plat, ni l'un ni l'autre (157 m de demi-hauteur au zoom 17).
        assertFalse(Carreaux.vue(defense, 17.0, 400, 800).contient(nord))
    }

    @Test fun `a station at the top of a map pitched at 60 degrees is kept`() {
        val haut = Station(PointGeo(defense.lat + 650 / 111_320.0, defense.lon), "rer", "#E2231A", "A", "A", listOf(LigneDeStation("rer", "A", "#E2231A")))
        assertTrue(Gares.aMontrer(listOf(haut), 17.0, Carreaux.vue(defense, 17.0, 400, 800)).isEmpty()) // la vue à plat la perdait
        assertEquals(listOf(haut), Gares.aMontrer(listOf(haut), 17.0, ZoneVisible.vue(defense, 17.0, 0.0, 60.0, 400, 800)))
    }

    @Test fun `the radius covers the farthest corner`() {
        val plat = ZoneVisible.rayonM(defense, 15.0, 0.0, 0.0, 400, 800)
        assertEquals(Math.hypot(200.0, 400.0) * Carreaux.metresParDp(15.0, defense.lat), plat, 1.0)
        assertTrue(ZoneVisible.rayonM(defense, 15.0, 0.0, 60.0, 400, 800) > 4 * plat)
    }

    @Test fun `a point is inside the seen trapezoid, not just its box`() {
        val k = ZoneVisible.coins(defense, 16.0, 0.0, 60.0, 400, 800)
        val v = ZoneVisible.vue(defense, 16.0, 0.0, 60.0, 400, 800)
        assertTrue(ZoneVisible.contient(k, defense))
        // Le coin bas gauche de la boîte : dans la boîte, hors du trapèze (étroit en bas).
        val coinBoite = PointGeo(v.sud + 1e-6, v.ouest + 1e-6)
        assertTrue(v.contient(coinBoite)); assertFalse(ZoneVisible.contient(k, coinBoite))
        // Une marge l'agrandit un peu, autour de son milieu.
        val t = (defense.lat - k[1].lat) / (k[2].lat - k[1].lat)
        val bord = k[1].lon + t * (k[2].lon - k[1].lon) // le bord droit, à la hauteur du centre
        val juste = PointGeo(defense.lat, defense.lon + (bord - defense.lon) * 1.05)
        assertFalse(ZoneVisible.contient(k, juste)); assertTrue(ZoneVisible.contient(k, juste, marge = 0.15))
    }

    @Test fun `pitched at 60, past the cap, the stops nearest the camera centre are kept, and none outside the screen`() {
        val k = ZoneVisible.coins(defense, 16.0, 0.0, 60.0, 400, 800)
        val v = ZoneVisible.vue(defense, 16.0, 0.0, 60.0, 400, 800)
        val dx = v.est - v.ouest; val dy = v.nord - v.sud
        // 2 000 arrêts de bus sur la boîte élargie d'une fois sa taille (ce que lit igor-geo autour), et un sous le centre.
        val bus = (0 until 50).flatMap { i -> (0 until 40).map { j ->
            Station(PointGeo(v.sud - dy + j * 3 * dy / 40, v.ouest - dx + i * 3 * dx / 50), "bus", "#727986", "", "", emptyList())
        } }
        val pied = Station(PointGeo(defense.lat - 20 / 111_320.0, defense.lon), "bus", "#727986", "", "", emptyList())
        val vues = Gares.aMontrer(bus + pied, 16.0, k, defense, max = 50)
        assertEquals(50, vues.size)
        assertTrue(pied in vues)
        assertTrue(vues.all { ZoneVisible.contient(k, it.position, marge = Gares.MARGE_ZONE) })
        // L'ancienne façon (la boîte élargie, triée depuis son centre, loin devant) le perdait.
        assertFalse(pied in Gares.aMontrer(bus + pied, 16.0, v, max = 50))
    }
}
