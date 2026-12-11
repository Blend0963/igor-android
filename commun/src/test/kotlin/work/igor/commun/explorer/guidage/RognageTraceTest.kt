package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Le tracé pâli exactement sous la flèche : la fraction « line-progress » d'une abscisse en mètres, et la flèche portée sur le tracé. */
class RognageTraceTest {
    private val degre = 111_195.08

    /** Un tracé droit vers le nord, de la latitude [de] à [a], un point tous les [pas] degrés. */
    private fun nord(de: Double, a: Double, pas: Double = 0.001, lon: Double = 2.0) =
        generateSequence(de) { it + pas }.takeWhile { it <= a + 1e-12 }.map { PointGeo(it, lon) }.toList()

    @Test fun `start is 0, end is 1, beyond is bounded`() {
        val r = RognageTrace(nord(48.0, 48.1))
        assertEquals(0.0, r.fraction(0.0), 1e-12)
        assertEquals(1.0, r.fraction(r.total), 1e-12)
        assertEquals(0.0, r.fraction(-50.0), 1e-12)
        assertEquals(1.0, r.fraction(r.total + 500), 1e-12)
        assertEquals(0.0, r.fraction(Double.NaN), 1e-12)
    }

    @Test fun `east-west at one latitude - Mercator stretches evenly, the middle stays the middle`() {
        val l = List(101) { PointGeo(48.0, 2.0 + it * 0.001) }
        val r = RognageTrace(l)
        assertEquals(0.5, r.fraction(r.total / 2), 1e-9)
        assertEquals(0.25, r.fraction(r.total / 4), 1e-9)
    }

    @Test fun `north-south across latitudes - the fraction is Mercator's, not the metres'`() {
        // De l'équateur à 60° N : un mètre vers le nord y vaut deux fois plus de Mercator qu'à l'équateur.
        val r = RognageTrace(nord(0.0, 60.0, pas = 0.05))
        val milieu = r.fraction(r.total / 2)  // vers 30° N en mètres
        // Le Mercator de 0 à 30° rapporté à celui de 0 à 60° (ln tan(45° + φ/2)) : 0,4185.
        fun y(phi: Double) = kotlin.math.ln(kotlin.math.tan(Math.PI / 4 + Math.toRadians(phi) / 2))
        assertEquals(y(30.0) / y(60.0), milieu, 2e-3)
        assertTrue("moins que la moitié en Mercator", milieu < 0.45)
    }

    @Test fun `the same as the traffic gradient - one measure for both`() {
        // DegradeTrafic place ses arrêts dans la même projection : un bouchon qui commence à 40 % des mètres.
        val trace = nord(10.0, 50.0, pas = 0.1)
        val r = RognageTrace(trace)
        val idx = 160
        val arrets = DegradeTrafic.arrets(trace, listOf(work.igor.commun.explorer.Troncon(idx, trace.size - 1, 2, 0, "jam")), rampeM = 1.0)
        val debutRouge = arrets.first { it.niveau == 2 }.fraction
        assertEquals(debutRouge, r.fraction(r.metres(idx)), 1e-6)
    }

    @Test fun `a point on the line gives its abscissa, searched near the hint`() {
        val l = nord(48.0, 48.1)
        val r = RognageTrace(l)
        val a = r.abscisse(PointGeo(48.05, 2.00003), pres = 5_500.0)!!
        assertEquals(0.05 * degre, a, 3.0)
        // L'indice un peu derrière (la flèche a avancé depuis) : trouvée quand même.
        val b = r.abscisse(PointGeo(48.0502, 2.0), pres = 5_560.0)!!
        assertEquals(0.0502 * degre, b, 3.0)
    }

    @Test fun `off the line - no abscissa`() {
        val r = RognageTrace(nord(48.0, 48.1))
        assertNull(r.abscisse(PointGeo(48.05, 2.01), pres = 5_560.0))
    }

    @Test fun `a loop - the hint keeps the right pass`() {
        // Aller vers le nord puis retour vers le sud à 10 m : la flèche au retour reste au retour.
        val aller = nord(48.0, 48.01, pas = 0.0005)
        val retour = aller.reversed().map { PointGeo(it.lat, it.lon + 0.000135) }
        val r = RognageTrace(aller + retour)
        val tour = r.metres(aller.size - 1)
        val p = PointGeo(48.005, 2.000135)
        val a = r.abscisse(p, pres = tour + 500)!!
        assertTrue("au retour : $a > $tour", a > tour)
    }

    @Test fun `too short a line - nothing to trim`() {
        val r = RognageTrace(listOf(PointGeo(48.0, 2.0)))
        assertEquals(0.0, r.fraction(10.0), 0.0)
        assertNull(r.abscisse(PointGeo(48.0, 2.0), 0.0))
    }
}
