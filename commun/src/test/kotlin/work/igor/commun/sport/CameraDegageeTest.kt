package work.igor.commun.sport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * La caméra de la relecture qui ne reste pas derrière une montagne (12 décembre) : un relief inventé, une fonction
 * d'altitude en mémoire à la place de celle de Mapbox.
 */
class CameraDegageeTest {
    private val point = PointGeo(45.90, 6.80)
    private val hauteur = 800.0 // dp
    private val zoom = 14.0
    /** La caméra du survol au point, regardant vers le nord (cap 0), penchée à 60°. */
    private val cam = CameraSurvol(point.lat, point.lon, 0.0, 60.0, zoom, 0.0)

    /** Un sommet de [haut] m, de rayon [rayon] m, à [distance] m du point dans la direction [cap] ; le reste à 1 000 m. */
    private fun montagne(cap: Double, distance: Double, haut: Double = 2_500.0, rayon: Double = 550.0): (PointGeo) -> Double? {
        val r = Math.toRadians(cap)
        val c = PointGeo(point.lat + distance * cos(r) / 111_320.0, point.lon + distance * sin(r) / (111_320.0 * cos(Math.toRadians(point.lat))))
        return { p ->
            val dn = (p.lat - c.lat) * 111_320.0; val de = (p.lon - c.lon) * 111_320.0 * cos(Math.toRadians(point.lat))
            1_000.0 + haut * exp(-(dn * dn + de * de) / (2 * rayon * rayon))
        }
    }
    private val plat: (PointGeo) -> Double? = { 1_000.0 }

    @Test fun `on flat ground the point is seen, nothing changes`() {
        assertTrue(CameraDegagee.voit(plat, point, zoom, 0.0, 60.0, hauteur))
        val d = CameraDegagee(hauteur)
        assertEquals(Degagement.AUCUN, d.verifie(plat, cam))
    }

    @Test fun `a mountain between the camera and the point hides it`() {
        // La caméra regarde vers le nord : elle est au sud du point, à ~ 3,7 km ; la montagne à 1,5 km au sud la cache.
        val alt = montagne(180.0, 1_500.0)
        assertFalse(CameraDegagee.voit(alt, point, zoom, 0.0, 60.0, hauteur))
        // Vue d'à côté (cap 90 : la caméra à l'ouest), le point se voit.
        assertTrue(CameraDegagee.voit(alt, point, zoom, 90.0, 60.0, hauteur))
        // Une altitude inconnue (tuile pas chargée, pas de relief) : rien n'est caché.
        assertTrue(CameraDegagee.voit({ null }, point, zoom, 0.0, 60.0, hauteur))
    }

    @Test fun `hidden, the nearest bearing that clears the view is taken`() {
        // Une montagne large au sud : ±30° ne suffit pas, ±60° oui.
        val alt = montagne(180.0, 1_500.0)
        val d = CameraDegagee(hauteur)
        val r = d.verifie(alt, cam)
        assertEquals(60.0, kotlin.math.abs(r.ecartCap), 0.0)
        assertNull(r.inclinaison)
        assertTrue(CameraDegagee.voit(alt, point, zoom, r.ecartCap, 60.0, hauteur))
    }

    @Test fun `the side already taken is preferred, then the nearest to the current bearing`() {
        // Une montagne étroite au sud : à +30° (caméra au sud-sud-ouest) on voit, à −30° aussi ; le côté du dernier écart d'abord.
        val alt = montagne(180.0, 1_500.0, rayon = 300.0)
        val d = CameraDegagee(hauteur)
        val r = d.verifie(alt, cam)
        assertEquals(30.0, kotlin.math.abs(r.ecartCap), 0.0)
        val d2 = CameraDegagee(hauteur, Degagement(-60.0, null))
        // −60° ne voit plus (une autre montagne à l'est-sud-est, là où est alors la caméra) : le plus proche du cap actuel
        // (300°) est −30° ou −90° (30° chacun) ; à égalité, le plus près du cap du survol : −30°.
        val deux = { p: PointGeo -> maxOf(alt(p)!!, montagne(120.0, 1_500.0, rayon = 300.0)(p)!!) }
        assertEquals(-30.0, d2.verifie(deux, cam).ecartCap, 0.0)
    }

    @Test fun `no bearing clears it - the camera looks more from above`() {
        // Un cirque : des sommets tout autour, à 1,2 km.
        val cirque = { p: PointGeo -> (0 until 12).maxOf { k -> montagne(k * 30.0, 1_200.0, haut = 3_000.0, rayon = 450.0)(p)!! } }
        val d = CameraDegagee(hauteur)
        val r = d.verifie(cirque, cam)
        assertEquals(0.0, r.ecartCap, 0.0)
        assertTrue(r.inclinaison!! < 60.0)
        assertTrue(CameraDegagee.voit(cirque, point, zoom, 0.0, r.inclinaison!!, hauteur))
    }

    @Test fun `hysteresis - back to the flight bearing only once it is clearly clear, no flip-flop at the edge`() {
        val alt = montagne(180.0, 1_500.0)
        val d = CameraDegagee(hauteur)
        val ecart = d.verifie(alt, cam)
        assertTrue(ecart != Degagement.AUCUN)
        // La montagne s'abaisse juste assez pour que le cap du survol voie, de justesse : on garde l'écart.
        var h = 2_500.0
        while (!CameraDegagee.voit(montagne(180.0, 1_500.0, haut = h), point, zoom, 0.0, 60.0, hauteur)) h -= 10
        assertEquals(ecart, d.verifie(montagne(180.0, 1_500.0, haut = h), cam))
        // Bien dégagé (plus de montagne) : retour au cap du survol.
        assertEquals(Degagement.AUCUN, d.verifie(plat, cam))
    }

    @Test fun `transitions are smoothed - the bearing by the shortest way, no jump`() {
        assertEquals(0.0, CameraDegagee.lisse(0.0, 60.0, 0), 1e-9)
        val un = CameraDegagee.lisse(0.0, 60.0, 100)
        assertTrue(un > 0 && un < 10)
        var x = 0.0
        repeat(100) { x = CameraDegagee.lisse(x, 60.0, 100) }
        assertEquals(60.0, x, 0.5)
        // 170 → −170 : par 180, pas par 0.
        val c = CameraDegagee.lisseCap(170.0, -170.0, 400)
        assertTrue(c > 170.0 || c < -170.0)
    }

    @Test fun `the finger during the flight keeps its turn and tilt`() {
        val doigt = DoigtSurvol()
        doigt.pose(10.0, 60.0, 14.0)
        doigt.lit(40.0, 50.0, 14.0) // l'utilisateur a tourné de 30° et redressé de 10° entre deux images
        val (cap, inc, z) = doigt.applique(12.0, 60.0, 14.0)
        assertEquals(42.0, cap, 1e-9); assertEquals(50.0, inc, 1e-9); assertEquals(14.0, z, 1e-9)
        // Sans geste, rien ne dérive.
        doigt.pose(cap, inc, z); doigt.lit(cap, inc, z)
        assertEquals(Triple(42.0, 50.0, 14.0), doigt.applique(12.0, 60.0, 14.0))
        doigt.oublie()
        assertEquals(Triple(12.0, 60.0, 14.0), doigt.applique(12.0, 60.0, 14.0))
    }

    @Test fun `a second gesture in the same pause is kept too, no jump at the restart`() {
        val doigt = DoigtSurvol()
        doigt.pose(0.0, 60.0, 14.0)
        doigt.lit(40.0, 60.0, 14.0) // en pause : tourner de 40°, lâcher
        doigt.lit(40.0, 40.0, 14.0) // puis pencher de 20°, lâcher (aucune image posée entre les deux)
        assertEquals(Triple(40.0, 40.0, 14.0), doigt.applique(0.0, 60.0, 14.0))
    }

    /** Le relief n'est connu que là où Mapbox a ses tuiles : ici, au sud du point (±20°) seulement. */
    private fun connuAuSud(alt: (PointGeo) -> Double?): (PointGeo) -> Double? = { p ->
        val dn = (p.lat - point.lat) * 111_320.0; val de = (p.lon - point.lon) * 111_320.0 * cos(Math.toRadians(point.lat))
        val cap = (Math.toDegrees(kotlin.math.atan2(de, dn)) + 360) % 360
        if (kotlin.math.hypot(dn, de) < 30 || kotlin.math.abs(cap - 180) <= 20) alt(p) else null
    }

    @Test fun `an unknown relief is not a clear view - a verified lower pitch beats an unverified bearing`() {
        val alt = connuAuSud(montagne(180.0, 1_500.0))
        val r = CameraDegagee(hauteur).verifie(alt, cam)
        assertEquals(0.0, r.ecartCap, 0.0)
        assertTrue(r.inclinaison!! < 60.0)
        assertTrue(CameraDegagee.voit(montagne(180.0, 1_500.0), point, zoom, 0.0, r.inclinaison!!, hauteur))
    }

    @Test fun `an unknown reading never moves the camera - neither away from the current bearing nor back`() {
        val inconnu: (PointGeo) -> Double? = { p -> if (p == point) 1_000.0 else null }
        assertEquals(Degagement(60.0, null), CameraDegagee(hauteur, Degagement(60.0, null)).verifie(inconnu, cam))
        assertEquals(Degagement.AUCUN, CameraDegagee(hauteur).verifie(inconnu, cam))
        assertEquals(Degagement(60.0, null), CameraDegagee(hauteur, Degagement(60.0, null)).verifie({ null }, cam))
    }
}
