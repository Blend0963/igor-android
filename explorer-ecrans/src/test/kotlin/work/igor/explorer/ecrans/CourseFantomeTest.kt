package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.FantomeSport
import work.igor.commun.montre.PointFantome
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.CourseFantome

class CourseFantomeTest {
    // Un fantôme qui a fait 0,009° de latitude (≈ 1 km) en 100 s, en ligne droite vers le nord, un point par seconde.
    private val f = FantomeSport("s1", 0L, 100, (0..100).map { PointFantome(45.0 + 0.00009 * it, 6.0, it.toDouble()) })
    private val trace = listOf(PointGeo(45.0, 6.0), PointGeo(45.009, 6.0))

    @Test fun lanceDessineLeFantomeEtSonTrace() = runTest {
        var t = 1_000L
        val c = CarteFactice(); val course = CourseFantome(maintenant = { t })
        course.lance(trace, c) { f }
        assertTrue(course.active.value)
        assertEquals(1, c.lignes[Couche.FANTOME]!!.size)
        assertEquals(45.0, c.points[Couche.FANTOME]!!.single().position.lat, 1e-9)
        t += 50_000
        course.tic(PointGeo(45.0045, 6.0), c)
        assertEquals(45.0045, c.points[Couche.FANTOME]!!.single().position.lat, 1e-6)
        assertEquals("Au coude à coude", course.ecart.value)
    }

    @Test fun enRetardLeTexteLeDit() = runTest {
        var t = 0L
        val c = CarteFactice(); val course = CourseFantome(maintenant = { t })
        course.lance(trace, c) { f }
        t = 50_000
        course.tic(PointGeo(45.0009, 6.0), c) // à 10 s du départ du fantôme, 40 s derrière lui
        assertEquals("Fantôme : 40 s devant", course.ecart.value)
    }

    @Test fun horsDuTracePasDEcart() = runTest {
        var t = 0L
        val c = CarteFactice(); val course = CourseFantome(maintenant = { t })
        course.lance(trace, c) { f }
        t = 10_000
        course.tic(PointGeo(45.0, 6.01), c)
        assertEquals("Loin du tracé du fantôme", course.ecart.value)
    }

    @Test fun sansPassageUnMotEtRienDessine() = runTest {
        val c = CarteFactice(); val course = CourseFantome(maintenant = { 0L })
        course.lance(trace, c) { null }
        assertTrue(!course.active.value)
        assertEquals("Pas encore de passage enregistré sur ce tracé.", course.mot.value)
        assertTrue(c.lignes[Couche.FANTOME].isNullOrEmpty())
    }

    @Test fun uneErreurDonneUnMot() = runTest {
        val c = CarteFactice(); val course = CourseFantome(maintenant = { 0L })
        course.lance(trace, c) { throw IllegalStateException("réseau") }
        assertTrue(!course.active.value)
        assertEquals("Igor n'a pas pu chercher le fantôme.", course.mot.value)
    }

    @Test fun arreterEfface() = runTest {
        val c = CarteFactice(); val course = CourseFantome(maintenant = { 0L })
        course.lance(trace, c) { f }
        course.arrete(c)
        assertTrue(!course.active.value)
        assertNull(course.ecart.value)
        assertTrue(c.lignes[Couche.FANTOME]!!.isEmpty() && c.points[Couche.FANTOME]!!.isEmpty())
    }

    @Test fun finDuFantome() = runTest {
        var t = 0L
        val c = CarteFactice(); val course = CourseFantome(maintenant = { t })
        course.lance(trace, c) { f }
        t = 130_000
        course.tic(null, c)
        assertEquals("Le fantôme est arrivé en 1 min 40", course.fin.value)
    }

    @Test fun arriveeAuBoutDuTraceDonneLeResultat() = runTest {
        var t = 0L
        val c = CarteFactice(); val course = CourseFantome(maintenant = { t })
        course.lance(trace, c) { f }
        t = 10_000
        course.tic(PointGeo(45.009, 6.0), c) // au bout, mais trop tôt (moins de la moitié du temps du fantôme)
        assertTrue(course.active.value)
        t = 92_000
        course.tic(PointGeo(45.009, 6.0), c)
        assertTrue(!course.active.value)
        val r = course.resultat.value!!
        assertEquals(92, r.chronoS); assertTrue(r.record)
        assertEquals("1:32", r.chrono()); assertEquals("FANTÔME BATTU DE 0:08", r.ecart())
        assertEquals("1:48:51", work.igor.explorer.ecrans.etat.ResultatCourse(6531, 6723).chrono())
    }
}
