package work.igor.explorer.ecrans

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Parcours
import work.igor.explorer.ecrans.carte.CadrageJonction
import work.igor.explorer.ecrans.carte.RectDp
import work.igor.explorer.ecrans.carte.ZoneVisible
import work.igor.explorer.ecrans.carte.ZoomJonction
import work.igor.explorer.ecrans.etat.JonctionsDuGuidage

/*
 * Le cadrage du zoom de jonction (capture du 10 décembre 2026 : à 60 m d'un rond-point, la flèche hors de l'écran et
 * le rond-point en bas) : la voiture toujours dans la zone que les panneaux laissent voir, la jonction au milieu de
 * cette zone quand c'est possible, un zoom qui ne fait que se resserrer, doucement, sur chaque format d'écran.
 * Positions et mises en page inventées, mesurées sur la capture (Pixel Fold plié, 2,625 px par dp).
 */

/** Pixel Fold plié, comme la capture : bandeau, vitesse, puce, boutons, panneau du bas (dp). */
private val PLIE = ZoneVisible(411.0, 900.0, listOf(
    RectDp(23.0, 68.0, 389.0, 187.0), RectDp(23.0, 197.0, 75.0, 305.0), RectDp(85.0, 197.0, 389.0, 223.0),
    RectDp(356.0, 376.0, 400.0, 524.0), RectDp(0.0, 743.0, 411.0, 900.0),
))
/** Le même, avec « Se garer près de l'arrivée » ouvert (s'il l'était encore). */
private val PLIE_PARKINGS = PLIE.copy(obstacles = PLIE.obstacles + RectDp(85.0, 231.0, 389.0, 400.0))
/** Pixel Fold déplié, portrait et paysage : le bandeau garde 520 dp au plus. */
private val DEPLIE_PORTRAIT = ZoneVisible(701.0, 841.0, listOf(
    RectDp(12.0, 60.0, 532.0, 180.0), RectDp(12.0, 190.0, 70.0, 300.0), RectDp(640.0, 330.0, 690.0, 480.0), RectDp(0.0, 700.0, 701.0, 841.0),
))
private val DEPLIE_PAYSAGE = ZoneVisible(841.0, 701.0, listOf(
    RectDp(12.0, 40.0, 532.0, 160.0), RectDp(12.0, 170.0, 70.0, 280.0), RectDp(780.0, 260.0, 830.0, 410.0), RectDp(0.0, 560.0, 841.0, 701.0),
))
/** L'autoradio (la mise en page large) : le virage à gauche, l'arrivée et les boutons à droite, la barre en bas. */
private fun autoradio(l: Double, h: Double) = ZoneVisible(l, h, listOf(
    RectDp(12.0, 8.0, 342.0, 150.0), RectDp(12.0, 160.0, 70.0, 270.0), RectDp(l - 262.0, 8.0, l - 12.0, 360.0), RectDp(0.0, h - 56.0, l, h),
))
private val FORMATS = mapOf(
    "plié" to PLIE, "plié, parkings" to PLIE_PARKINGS, "déplié portrait" to DEPLIE_PORTRAIT, "déplié paysage" to DEPLIE_PAYSAGE,
    "autoradio 1024×600" to autoradio(1024.0, 600.0), "autoradio 1280×720" to autoradio(1280.0, 720.0),
)

private const val LAT0 = 48.80
private const val LON = 2.30
private const val PAS = 0.0008993

private fun pt(i: Double) = PointGeo(LAT0 + i * PAS, LON)

/** Tout droit vers le nord, un point tous les 100 m, un rond-point à [a] m. */
private fun parcours(a: Int, manoeuvre: String = "ROUNDABOUT_RIGHT"): Parcours {
    val pts = (0 until 41).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
    fun pas(at: Int, m: String, plus: String = "") = """{"at":$at,"loc":[$LON,${LAT0 + at / 100.0 * PAS}],"maneuver":"$m"$plus}"""
    val etapes = listOf(pas(500, "STRAIGHT", ""","refs":["A 99"]"""), pas(a, manoeuvre, if (manoeuvre.startsWith("ROUND")) ""","exit":"1"""" else ""","text":"Prenez la sortie 14""""), pas(4000, "ARRIVE"))
    val t = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":4000,"duration":300,"mode":"car","steps":[${etapes.joinToString(",")}]}]}"""
    return Parcours(Lecture.itineraires(Json.parseToJsonElement(t)).routes.single())
}

class CadrageJonctionTest {
    private fun kmh(v: Double) = v / 3.6
    private val marge = CadrageJonction.MARGE_DP - 0.5

    private fun dans(z: ZoomJonction, zone: ZoneVisible, p: PointGeo, marge: Double = this.marge): Boolean {
        val (x, y) = CadrageJonction.versEcran(z.centre, z.zoom, z.cap, zone.largeurDp, zone.hauteurDp, p)
        val l = zone.libre()
        return x >= l.gauche + marge && x <= l.droite - marge && y >= l.haut + marge && y <= l.bas - marge
    }

    @Test fun `the free zone - the largest rectangle no panel covers`() {
        assertEquals(RectDp(0.0, 0.0, 400.0, 800.0), ZoneVisible(400.0, 800.0, emptyList()).libre())
        val l = PLIE.libre()
        for (o in PLIE.obstacles) assertTrue("$o", !l.croise(o))
        // La capture : plus de 150 000 dp² libres (≈ 280 × 556 dp), pas un ruban.
        assertTrue("${l.largeur} × ${l.hauteur}", l.largeur * l.hauteur > 150_000 && l.largeur > 250 && l.hauteur > 400)
        // Un panneau ouvert sur toute la hauteur ne laisse pas une zone vide : la zone garde au moins un morceau utile.
        val pleine = ZoneVisible(400.0, 800.0, listOf(RectDp(0.0, 0.0, 400.0, 800.0)))
        assertTrue(pleine.libre().largeur >= 200 && pleine.libre().hauteur >= 200)
    }

    @Test fun `the junction at the centre of the visible zone, the car in it, on the capture's layout`() {
        val j = pt(10.0); val v = pt(9.4)
        val c = CadrageJonction.cadre(j, listOf(pt(10.3)), v, 0.0, PLIE, CadrageJonction.zoomCible(j, listOf(pt(10.3)), v, 0.0, PLIE, 15.0, 17.5))
        val l = PLIE.libre()
        val (jx, jy) = CadrageJonction.versEcran(c.centre, c.zoom, 0.0, PLIE.largeurDp, PLIE.hauteurDp, j)
        assertEquals((l.gauche + l.droite) / 2, jx, 1.0); assertEquals((l.haut + l.bas) / 2, jy, 1.0)
        val (vx, vy) = CadrageJonction.versEcran(c.centre, c.zoom, 0.0, PLIE.largeurDp, PLIE.hauteurDp, v)
        assertTrue(vy in l.haut + marge..l.bas - marge && vx in l.gauche + marge..l.droite - marge)
        // Au plus fort : la voiture (60 m avant) touche presque le bord.
        assertTrue(vy > l.bas - CadrageJonction.MARGE_DP - 15)
    }

    @Test fun `heading east, the car comes from the left of the north-up world but from the bottom of the screen`() {
        val j = PointGeo(LAT0, LON); val v = Geodesie.projette(j, 270.0, 120.0); val sortie = Geodesie.projette(j, 0.0, 40.0)
        val z = CadrageJonction.zoomCible(j, listOf(sortie), v, 90.0, PLIE, 15.0, 17.5)
        val c = CadrageJonction.cadre(j, listOf(sortie), v, 90.0, PLIE, z)
        val (vx, vy) = CadrageJonction.versEcran(c.centre, c.zoom, 90.0, 411.0, 900.0, v)
        val (jx, jy) = CadrageJonction.versEcran(c.centre, c.zoom, 90.0, 411.0, 900.0, j)
        assertEquals(jx, vx, 1.0); assertTrue(vy > jy)
    }

    @Test fun `too far to fit at the widest zoom - the car stays in, the junction as near the centre as it can`() {
        val j = pt(10.0); val v = pt(4.0)
        val z = CadrageJonction.zoomCible(j, emptyList(), v, 0.0, PLIE, 15.0, 17.5)
        assertEquals(15.0, z, 1e-9)
        val c = CadrageJonction.cadre(j, emptyList(), v, 0.0, PLIE, z)
        val l = PLIE.libre()
        val (_, vy) = CadrageJonction.versEcran(c.centre, c.zoom, 0.0, 411.0, 900.0, v)
        val (_, jy) = CadrageJonction.versEcran(c.centre, c.zoom, 0.0, 411.0, 900.0, j)
        assertEquals(l.bas - CadrageJonction.MARGE_DP, vy, 1.0)
        assertTrue(jy < (l.haut + l.bas) / 2)
    }

    @Test fun `approaching a roundabout on every screen - car always visible, junction centred near it, zoom only tightens, gently`() {
        for ((nom, zone) in FORMATS) {
            val p = parcours(1000)
            val j = JonctionsDuGuidage { zone }
            var avant: ZoomJonction? = null
            var t = 0L
            var i = 8.4
            var vus = 0
            while (i < 10.9) {
                val v = pt(i)
                val z = j.avance(p, i * 100, kmh(40.0), true, null, v, true, null, t).zoom
                if (z != null) {
                    vus++
                    assertTrue("$nom à ${i * 100} m : la voiture hors de la zone", dans(z, zone, v))
                    assertTrue("$nom : zoom ${z.zoom}", z.zoom in CadrageJonction.ZOOM_MIN_VILLE..CadrageJonction.ZOOM_MAX)
                    avant?.let { a ->
                        assertTrue("$nom à ${i * 100} m : le zoom recule (${a.zoom} → ${z.zoom})", z.zoom >= a.zoom - 1e-9)
                        assertTrue("$nom : un saut de zoom (${a.zoom} → ${z.zoom})", z.zoom - a.zoom <= CadrageJonction.VITESSE_ZOOM * 1.0 + 1e-9)
                        assertEquals(a.depuis, z.depuis)
                    }
                    // 80 m et moins avant l'entrée : la jonction au milieu de la zone (à 15 % près de sa taille).
                    if (i in 9.2..10.0) {
                        val l = zone.libre()
                        val (jx, jy) = CadrageJonction.versEcran(z.centre, z.zoom, z.cap, zone.largeurDp, zone.hauteurDp, z.jonction)
                        assertEquals("$nom : jonction en x", (l.gauche + l.droite) / 2, jx, l.largeur * 0.15)
                        assertEquals("$nom : jonction en y", (l.haut + l.bas) / 2, jy, l.hauteur * 0.15)
                        assertTrue("$nom : la jonction dans la zone", dans(z, zone, z.jonction, 0.0))
                    }
                    avant = z
                }
                i += kmh(40.0) / 100; t += 1_000
            }
            assertTrue(nom, vus > 15)
            assertTrue("$nom : le zoom se resserre (${avant!!.zoom})", avant.zoom > 16.0)
        }
    }

    @Test fun `motorway exit from 500 m - the car is visible from the first second on the folded phone`() {
        val p = parcours(2000, "MOTORWAY_EXIT_RIGHT")
        val j = JonctionsDuGuidage { PLIE }
        var t = 0L
        var i = 14.9
        var vus = 0
        while (i < 20.3) {
            val z = j.avance(p, i * 100, kmh(110.0), true, null, pt(i), true, null, t).zoom
            if (z != null) { vus++; assertTrue("à ${i * 100} m", dans(z, PLIE, pt(i))); assertTrue(z.zoom >= CadrageJonction.ZOOM_MIN_AUTOROUTE) }
            i += kmh(110.0) / 100; t += 1_000
        }
        assertTrue(vus > 10)
    }

    @Test fun `the layout changes (Fold unfolded mid-approach) - the next frame follows the new zone`() {
        val p = parcours(1000)
        var zone = PLIE
        val j = JonctionsDuGuidage { zone }
        assertNotNull(j.avance(p, 880.0, kmh(30.0), true, null, pt(8.8), true, null, 0).zoom)
        zone = DEPLIE_PAYSAGE
        val z = j.avance(p, 890.0, kmh(30.0), true, null, pt(8.9), true, null, 1_000).zoom!!
        assertTrue(dans(z, zone, pt(8.9)))
    }
}
