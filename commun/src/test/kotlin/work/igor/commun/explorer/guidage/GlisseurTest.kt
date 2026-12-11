package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Le repère image par image (conception « GPS fluide » du 11 décembre 2026). */
class GlisseurTest {
    private val base = PointGeo(48.80, 2.30)
    private fun ici(nord: Double, est: Double = 0.0) = Geodesie.projette(Geodesie.projette(base, 0.0, nord), 90.0, est)
    private val droite = (0..20).map { ici(it * 50.0) }

    /** Un quart de rond-point de 20 m de rayon, centré sur base, de l'est vers le nord (sens inverse des aiguilles). */
    private val quart = (0..30).map { i -> val ang = Math.toRadians(i * 3.0); ici(20.0 * Math.sin(ang), 20.0 * Math.cos(ang)) }

    private fun images(g: Glisseur, de: Long, a: Long): List<Glisse> = (de..a step 33).mapNotNull { g.position(it) }

    @Test fun `sur une ligne droite, le repere avance a chaque image sans a coups et rejoint le GPS`() {
        val g = Glisseur()
        g.recoit(Cible(ici(100.0), 0.0, 10.0, 0, droite))
        g.recoit(Cible(ici(110.0), 0.0, 10.0, 1000, droite))
        val vues = images(g, 1000, 2000)
        val pas = vues.zipWithNext { x, y -> Geodesie.distance(x.point, y.point) }
        assertTrue("toujours en avant", vues.zipWithNext().all { (x, y) -> y.point.lat >= x.point.lat - 1e-9 })
        assertTrue("pas plus de 0,8 m par image : ${pas.maxOrNull()}", pas.all { it < 0.8 })
        assertTrue("des images qui bougent", pas.count { it > 0.05 } > 25)
        // À 2 s, le GPS prolongé dit 120 m.
        assertEquals(120.0, Geodesie.distance(base, vues.last().point), 3.0)
    }

    @Test fun `dans un rond-point, chaque image est sur la route, jamais au milieu`() {
        val g = Glisseur()
        g.recoit(Cible(quart[0], 0.0, 8.0, 0, quart))
        g.recoit(Cible(quart[30], 270.0, 8.0, 4000, quart))
        // Jusqu'au bout du quart (au-delà, il continue tout droit : un autre essai).
        val vues = images(g, 0, 4000)
        assertTrue(vues.isNotEmpty())
        for (v in vues) {
            val d = Geodesie.surLigne(v.point, quart)!!.distance
            assertTrue("à $d m de la route", d < 0.5)
        }
        // La corde aurait passé à environ 6 m du centre : le repère reste à 20 m.
        assertTrue(vues.all { Geodesie.distance(base, it.point) > 19.0 })
    }

    @Test fun `un GPS un peu en arriere ne fait pas reculer, un GPS loin en arriere fait sauter`() {
        val g = Glisseur()
        g.recoit(Cible(ici(100.0), 0.0, 10.0, 0, droite))
        val avant = g.position(900)!!
        g.recoit(Cible(ici(100.0), 0.0, 0.0, 1000, droite))
        assertTrue(Geodesie.distance(base, g.position(1033)!!.point) >= Geodesie.distance(base, avant.point) - 0.01)
        g.recoit(Cible(ici(40.0), 0.0, 10.0, 2000, droite))
        assertEquals(40.0, Geodesie.distance(base, g.position(2000)!!.point), 1.0)
    }

    @Test fun `a l arret, rien ne derive`() {
        val g = Glisseur()
        g.recoit(Cible(ici(100.0), 0.0, 0.0, 0, droite))
        val a = g.position(100)!!; val b = g.position(5000)!!
        assertEquals(0.0, Geodesie.distance(a.point, b.point), 0.01)
    }

    @Test fun `position brute, sans ligne, glisse puis s arrete apres 2,5 s sans nouvelles`() {
        val g = Glisseur()
        g.recoit(Cible(ici(0.0), 0.0, 10.0, 0, null))
        g.recoit(Cible(ici(10.0), 0.0, 10.0, 1000, null))
        val vues = images(g, 1000, 6000)
        val pas = vues.zipWithNext { x, y -> Geodesie.distance(x.point, y.point) }
        assertTrue(pas.all { it < 1.5 })
        // Prolongée de 2,5 s au plus : 35 m, pas 60.
        assertEquals(35.0, Geodesie.distance(base, vues.last().point), 2.0)
    }

    @Test fun `une nouvelle ligne proche reprend du point montre, sans saut`() {
        val g = Glisseur()
        g.recoit(Cible(ici(100.0), 0.0, 10.0, 0, droite))
        val vu = g.position(1000)!!
        val autre = (0..20).map { ici(it * 50.0, 0.5) }
        g.recoit(Cible(ici(112.0, 0.5), 0.0, 10.0, 1000, autre))
        assertTrue(Geodesie.distance(vu.point, g.position(1033)!!.point) < 1.5)
    }

    @Test fun `le cap suit la route, adouci`() {
        val g = Glisseur()
        g.recoit(Cible(quart[0], 0.0, 8.0, 0, quart))
        val c = g.position(500)!!.cap
        assertNotNull(c)
        assertTrue("cap $c", Geodesie.ecart(c!!, 0.0) < 30)
    }

    @Test fun `rien recu, rien a montrer`() {
        assertNull(Glisseur().position(0))
    }

    @Test fun `au bout d un morceau de route, le repere continue tout droit au lieu de se figer`() {
        // Un morceau de 100 m (bord de tuile, petite voie) : la cible à 90 m, 10 m/s.
        val court = listOf(ici(0.0), ici(100.0))
        val g = Glisseur()
        g.recoit(Cible(ici(90.0), 0.0, 10.0, 0, court))
        val vues = images(g, 0, 1500)
        val fin = Geodesie.distance(base, vues.last().point)
        assertTrue("au-delà du bout (100 m) : $fin", fin > 100.0 + 2.0)
        assertEquals(0.0, Geodesie.distance(ici(fin), vues.last().point), 0.5)  // dans l'axe
    }

    @Test fun `un releve arrive 2 s apres le precedent, le repere ne s arrete pas en route`() {
        val g = Glisseur()
        g.recoit(Cible(ici(100.0), 0.0, 10.0, 0, droite))
        val vues = images(g, 0, 2000)
        val pas = vues.zipWithNext { x, y -> Geodesie.distance(x.point, y.point) }
        assertTrue("il bouge jusqu'au bout : ${pas.takeLast(5)}", pas.takeLast(5).all { it > 0.2 })
    }
}
