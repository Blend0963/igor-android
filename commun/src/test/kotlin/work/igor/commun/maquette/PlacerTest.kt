package work.igor.commun.maquette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** « Placer » (croquis 208) sur la maison inventée. */
class PlacerTest {
    private val p = PlanInvente.plan
    private val vue = VueMaquette(Geometrie(p), Placer.ANGLE)

    @Test fun `le doigt retrouve le point du plan qu'il montre, a toutes les hauteurs et sous tous les angles`() {
        for (a in listOf(Placer.ANGLE, Angle(-.62f, .98f), Angle(2.5f, .62f))) {
            val v = VueMaquette(Geometrie(p), a); val m = v.matrice(664f, 806f)
            for (z in listOf(0f, 20f, 90f, 165f)) for ((x, y) in listOf(150f to 160f, 500f to 700f, 850f to 1250f)) {
                val e = v.ecran(m, x, y, z); val s = v.sol(m, e.x, e.y, z)!!
                assertTrue("$a $z : $s", abs(s.first - x) < .5f && abs(s.second - y) < .5f)
            }
        }
    }
    @Test fun `posee, la maquette de Placer ne revient pas toute seule`() {
        vue.revient = false
        vue.poseDoigt(0); vue.glisse(40f, 0f, 660f, 20); vue.chemin(40f); vue.leveDoigt(40)
        assertNull(vue.retourA)
        vue.revient = true; vue.poseDoigt(1000); vue.leveDoigt(1200)
        assertEquals(1200 + VueMaquette.RETOUR_MS, vue.retourA)
    }
    @Test fun `un appareil reste dans les murs, et loin d'eux retourne au bac`() {
        assertEquals(Placer.Pose(Place3(500f, 600f, 90f), false), Placer.pose(p, 500f, 600f, 90f))
        assertEquals(Placer.Pose(Place3(124f, 118f, 20f), false), Placer.pose(p, 60f, 90f, 20f))
        assertEquals(Placer.Pose(Place3(877f, 1278f, 165f), true), Placer.pose(p, 900f, 1420f, 165f))
        assertEquals(165f, Placer.hauteurDeDepart("light.x")); assertEquals(20f, Placer.hauteurDeDepart("vacuum.x")); assertEquals(90f, Placer.hauteurDeDepart("igor.voix"))
    }
    @Test fun `les endroits ont le nom du plan`() { assertEquals("Salon", Placer.piece(p, 400f, 400f)); assertEquals("", Placer.piece(p, 400f, 1100f)) }

    @Test fun `un meuble glisse d'un bloc et s'arrete aux murs`() {
        val n = Placer.glisse(p, 0, 50f, 30f)
        assertEquals(Rectangle(230f, 290f, 350f, 590f), Placer.tour(n, 0))
        assertEquals("sa hauteur ne change pas", p.meubles.map { listOf(it.b, it.h, it.teinte) }, n.meubles.map { listOf(it.b, it.h, it.teinte) })
        assertEquals("les autres non plus", p.meubles.drop(2), n.meubles.drop(2))
        assertEquals(Rectangle(148f, 148f, 268f, 448f), Placer.tour(Placer.glisse(p, 0, -900f, -900f), 0))
    }
    @Test fun `un quart de tour, quatre fois, et il est revenu`() {
        val un = Placer.tour(Placer.tourne(p, 1), 1); val r = Placer.tour(p, 1)
        assertEquals(r.x1 - r.x0, un.y1 - un.y0, .01f); assertEquals(r.y1 - r.y0, un.x1 - un.x0, .01f)
        assertEquals(p.meubles, (1..4).fold(p) { q, _ -> Placer.tourne(q, 1) }.meubles)
    }
    @Test fun `un meuble se prend sous le doigt, jamais un meuble fixe`() {
        val m = vue.matrice(664f, 806f)
        fun sous(x: Float, y: Float) = vue.ecran(m, x, y, 0f).let { e -> Placer.meubleSous(p) { z -> vue.sol(m, e.x, e.y, z) } }
        assertEquals(0, sous(250f, 400f)); assertEquals(1, sous(590f, 390f)); assertNull("le lit est fixe", sous(330f, 1050f)); assertNull(sous(560f, 600f))
    }
    @Test fun `ce qu'on enregistre a la forme du site, au dixieme, et se relit pareil`() {
        val n = Placer.arrondi(Placer.glisse(p.copy(places = mapOf("light.salon" to Place3(400.04f, 380.26f, 90f))), 0, 10.333f, 0f))
        assertEquals("""{"rev":"abc","emplacements":{"light.salon":{"x":400.0,"y":380.3,"z":90.0}},"meubles":[[[190.3,260.0,310.3,560.0],[190.3,260.0,225.3,560.0]],[[480.0,320.0,700.0,460.0]],[[200.0,900.0,460.0,1200.0]],[[760.0,760.0,870.0,1160.0]]]}""", Placer.corps(n, "abc"))
        assertEquals(n, Placer.arrondi(n))
        assertEquals("190.3".toFloat(), n.meubles[0].x0)
    }
    @Test fun `les reponses du site`() {
        assertEquals("f00", Placer.revision(200, """{"ok":true,"rev":"f00"}""")); assertNull(Placer.revision(409, """{"rev":"x"}""")); assertNull(Placer.revision(200, "<html>"))
        assertEquals("Réservé au propriétaire d'Igor.", Placer.refus(403)); assertEquals("Le plan a changé : annulez, puis recommencez.", Placer.refus(409)); assertEquals("Pas enregistré. Réessayez.", Placer.refus(0))
        assertEquals(listOf(Placable("light.salon", "Salon"), Placable("igor.voix", "Voix d'Igor")),
            Placer.lisAppareils("""{"appareils":[{"entite":"light.salon","nom":"Salon","domaine":"light"},{"entite":"lock.porte","nom":"Porte"},3,{"entite":"light.salon","nom":"Bis"},{"entite":"igor.voix","nom":"Voix d'Igor"}]}"""))
        assertNull(Placer.lisAppareils("{}"))
    }
    @Test fun `le droit de modifier vient du site, et de lui seul`() {
        assertFalse(PlanMaison.lis(PlanInvente.reponse())!!.modifiable)
        assertTrue(PlanMaison.lis(PlanInvente.reponse().replace("\"modifiable\":false", "\"modifiable\":true"))!!.modifiable)
        assertFalse(PlanMaison.lis("""{"plan":${PlanInvente.PLAN},"rev":"a","modifiable":"true"}""")!!.modifiable)
    }
    @Test fun `la lumiere vite faite ressemble a la vraie`() {
        val l = Lumiere(Geometrie(p)); val vraie = l.lampe(400f, 380f); val vite = l.lampe(400f, 380f, vite = true)
        assertTrue(vraie.indices.sumOf { abs((vraie[it].toInt() and 255) - (vite[it].toInt() and 255)).toLong() } / vraie.size < 6)
    }
    @Test fun `l'ombre au pied d'un meuble le suit`() {
        val l = Lumiere(Geometrie(p)); assertFalse(l.contact().contentEquals(l.contact(Placer.glisse(p, 0, 60f, 60f).meubles)))
    }
}
