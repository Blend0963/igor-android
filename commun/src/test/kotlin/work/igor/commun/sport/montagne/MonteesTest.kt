package work.igor.commun.sport.montagne

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/** Les montées d'un parcours et sa pente la plus raide, lues dans son profil (croquis 213). */
class MonteesTest {
    /** Des altitudes à égale distance, de coude en coude : (part du parcours, altitude). */
    private fun profil(vararg c: Pair<Double, Double>, n: Int = 101) = (0 until n).map { i ->
        val u = i / (n - 1.0); val b = c.indexOfFirst { it.first >= u }.coerceAtLeast(1)
        val (x0, z0) = c[b - 1]; val (x1, z1) = c[b]; z0 + (z1 - z0) * (u - x0) / (x1 - x0)
    }

    @Test fun `deux cotes, dans l'ordre du parcours, avec leur gain et leur pente`() {
        val l = Montees.de(profil(0.0 to 500.0, .2 to 700.0, .5 to 550.0, .8 to 950.0, 1.0 to 500.0), 10.0)
        assertEquals(listOf(200, 400), l.map { it.metres })
        assertEquals(0f, l[0].de, .011f); assertEquals(.2f, l[0].a, .011f)
        assertEquals(.5f, l[1].de, .011f); assertEquals(.8f, l[1].a, .011f)
        // 200 m en 2 km ; 400 m en 3 km.
        assertEquals(10, l[0].pentePct); assertEquals(13, l[1].pentePct)
    }

    @Test fun `un petit creux ne coupe pas une montee, une petite bosse n'en est pas une`() {
        assertEquals(1, Montees.de(profil(0.0 to 500.0, .3 to 700.0, .35 to 670.0, .7 to 900.0, 1.0 to 500.0), 8.0).size)
        assertTrue(Montees.de(profil(0.0 to 500.0, .5 to 560.0, 1.0 to 500.0), 8.0).isEmpty())
    }

    @Test fun `au plus trois, les plus hautes`() {
        val l = Montees.de(profil(0.0 to 0.0, .1 to 100.0, .2 to 0.0, .3 to 300.0, .4 to 0.0, .5 to 200.0, .6 to 0.0, .7 to 400.0, .8 to 0.0, 1.0 to 0.0), 12.0)
        assertEquals(listOf(300, 200, 400), l.map { it.metres })
    }

    @Test fun `un trou du profil est saute, un profil vide ne dit rien`() {
        val p = profil(0.0 to 500.0, 1.0 to 900.0).mapIndexed { i, z -> if (i in 40..45) null else z }
        assertEquals(listOf(400), Montees.de(p, 5.0).map { it.metres })
        assertTrue(Montees.de(emptyList(), 5.0).isEmpty()); assertTrue(Montees.de(listOf(null, 3.0), 5.0).isEmpty()); assertTrue(Montees.de(p, 0.0).isEmpty())
        assertNull(Montees.plusRaidePct(emptyList(), 5.0)); assertNull(Montees.plusRaidePct(p, 0.0))
    }

    @Test fun `le plus raide se mesure sur cent metres au moins, en descente aussi`() {
        // 1 km, un point tous les 10 m : 100 m à 40 %, le reste à 10 %.
        val z = ArrayList<Double>().apply { add(1000.0); repeat(100) { add(last() - if (it in 30..39) 4.0 else 1.0) } }
        assertEquals(40, Montees.plusRaidePct(z, 1.0))
    }
}
