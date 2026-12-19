package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SurvolTraceTest {
    /** Une montée vers le nord-est, 41 points, environ 6 km. */
    private val montee = (0..40).map { PointGeo(45.0 + it * 0.001, 6.0 + it * 0.001) }

    @Test fun `the fly-over shows the whole trace, runs along it, then lands at the start like a race preview`() {
        val e = SurvolTrace.trace(montee, montee.last())
        assertTrue(e.size >= 4)
        // 1. Le parcours entier, vu de haut.
        assertTrue(e.first().camera.zoom < e.last().camera.zoom)
        assertTrue(e.first().vol)
        // 2. Le long du tracé, dans son sens (vers le nord-est).
        val milieu = e.subList(1, e.size - 1)
        assertTrue(milieu.isNotEmpty())
        milieu.forEach { assertTrue("cap ${it.camera.cap}", it.camera.cap in 10.0..80.0) }
        // 3. Au départ, penchée comme la vue du pied.
        assertEquals(VueDuPied.INCLINAISON, e.last().camera.inclinaison, 0.0)
        assertTrue(Sentiers.distanceM(e.last().camera.centre, montee.first()) < Sentiers.distanceM(e.last().camera.centre, montee.last()))
        assertTrue("un aperçu, pas un film", e.sumOf { it.dureeMs } in 5_000L..9_000L)
    }

    @Test fun `a loop looks toward its farthest point, a ski run starts at the top looking down`() {
        val boucle = montee + montee.reversed()
        val e = SurvolTrace.trace(boucle, null)
        assertTrue(e.last().camera.cap in 10.0..80.0)
        // La boucle : la vue d'ensemble regarde aussi vers son point le plus loin, et le survol revient près du départ.
        assertTrue(e.first().camera.cap in 10.0..80.0)
        assertTrue(Sentiers.distanceM(e[e.size - 2].camera.centre, boucle.first()) < Sentiers.distanceM(e[1].camera.centre, boucle.first()) + 3_000)
        // La piste (OSM la trace du haut vers le bas) : on part du haut, on regarde la pente.
        val piste = SurvolTrace.piste(montee.reversed())
        assertTrue(Sentiers.distanceM(piste.last().camera.centre, montee.last()) < Sentiers.distanceM(piste.last().camera.centre, montee.first()))
        assertTrue(piste.last().camera.cap in 190.0..260.0)
    }

    @Test fun `a mountain in front of the camera makes it turn around the point or look from higher`() {
        val point = PointGeo(45.90, 6.80)
        // Un sommet de 2 500 m à 1,5 km au sud du point (la caméra, tournée vers le nord, est au sud) ; le reste à 1 000 m.
        val alt: (PointGeo) -> Double? = { p ->
            val dn = (p.lat - (point.lat - 1_500.0 / 111_320.0)) * 111_320.0
            val de = (p.lon - point.lon) * 111_320.0 * kotlin.math.cos(Math.toRadians(point.lat))
            1_000.0 + 2_500.0 * kotlin.math.exp(-(dn * dn + de * de) / (2 * 550.0 * 550.0))
        }
        val e = EtapeSurvol(CameraPied(point, 0.0, 60.0, 14.0), 900L, vol = false)
        val d = SurvolTrace.degage(e, alt, 800.0)
        assertTrue("la caméra a bougé", d.camera.cap != 0.0 || d.camera.inclinaison < 60.0)
        assertEquals(point, d.camera.centre)
        // Sur le plat, ou sans relief connu : rien ne change.
        assertEquals(e, SurvolTrace.degage(e, { 1_000.0 }, 800.0))
        assertEquals(e, SurvolTrace.degage(e, { null }, 800.0))
    }

    @Test fun `too short a trace has no fly-over`() {
        assertTrue(SurvolTrace.trace(listOf(PointGeo(45.0, 6.0), PointGeo(45.0001, 6.0)), null).isEmpty())
        assertTrue(SurvolTrace.trace(emptyList(), null).isEmpty())
    }
}
