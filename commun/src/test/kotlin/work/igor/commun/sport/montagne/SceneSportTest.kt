package work.igor.commun.sport.montagne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Territoire

/** Ce que chaque page montre sur la montagne (croquis 207). */
class SceneSportTest {
    private val ici = PointGeo(45.0, 5.0)
    private fun t(e: Emprise) = Terrain(Relief(e, 5, FloatArray(25)))
    private val ligne = (0..9).map { PointGeo(45.0 + it * .002, 5.0) }
    private val plie = CadreScene(false, 893f, 432f, 70f)

    @Test fun `un parcours - son pays, son cadre, sa couleur`() {
        val s = SceneSport(TraceVue("a", ligne, "#2F8BFF")); val e = s.emprise(null)!!; val i = s.image(t(e), plie)
        assertEquals("a", i.trace!!.parcours); assertEquals(Teinte.de("#2F8BFF"), i.teinte); assertEquals(0f, i.rev, 0f); assertEquals(1.22f, i.vue.demi, .15f); assertEquals(.92f, i.vue.z, 0f)
        assertEquals(e.km.toFloat() / 2, i.vue.x, .01f); assertNull(SceneSport().emprise(null))
    }

    @Test fun `une mesure change les couleurs, pas le parcours`() {
        val a = SceneSport(TraceVue("a", ligne, "#FF6B2C")); val b = SceneSport(TraceVue("a", ligne, "#FF6B2C"), "Pouls", ligne.indices.map { it / 9.0 }); val t = t(a.emprise(null)!!)
        assertNotEquals(a.cle, b.cle); val i = b.image(t, plie); assertEquals(1f, i.rev, 0f); assertEquals("a", i.trace!!.parcours); assertNotEquals(a.image(t, plie).trace!!.cle, i.trace!!.cle)
        val garde = HashMap<String, TraceScene>(); assertSame(a.image(t, plie, garde).trace, a.image(t, plie.copy(plein = true), garde).trace)
    }

    @Test fun `un pays sans parcours - autour de vous`() {
        val s = SceneSport(centre = ici, part = .475f, km = 24.0); val e = s.emprise(null)!!; assertEquals(24.0, e.km, 0.0); val i = s.image(t(e), plie)
        assertNull(i.trace); assertEquals(11.4f, i.vue.demi, .01f); assertEquals(12f, i.vue.x, .01f)
        val p = s.image(t(e), plie.copy(plein = true)); assertEquals(1f, p.vue.plein, 0f)
        val large = SceneSport(TraceVue("a", ligne, "#FF6B2C"), autres = listOf(TraceVue("b", ligne, "#2FE07A"), TraceVue("c", emptyList(), "#2FE07A")), part = .49f); assertEquals(1, large.image(t(large.emprise(null)!!), plie).autres.size)
    }

    @Test fun `en grand autour d'un lieu - il est au milieu de la place libre`() {
        val p = PointGeo(45.02, 5.82); val s = SceneSport(centre = p, grand = 1.45f); val e = Emprise(PointGeo(45.0, 5.8), 11.0)
        val v = s.image(t(e), CadreScene(false, 893f, 286f, 100f)).vue
        assertEquals(1f, v.plein, 0f); assertEquals(1.45f, v.d, 0f); assertEquals(.42f, v.cy, 0f)
        assertEquals(e.x(p).toFloat(), v.x, .001f); assertEquals(e.y(p).toFloat(), v.y, .001f)
        assertEquals(-.48f, s.image(t(e), CadreScene(true, 882f, 286f, 100f)).vue.cx, 0f)
        assertTrue(s.cle != SceneSport(centre = p, grand = 1.5f).cle)
    }

    @Test fun `le territoire s'allume a sa place`() {
        val z = Territoire(12, 250, .002, .003, 10, 1, 10.0, listOf(22500 to 1666), false); val s = SceneSport(centre = ici, km = 24.0, territoire = z)
        val i = s.image(t(s.emprise(null)!!), plie); assertEquals(1f, i.ter, 0f); assertEquals(1, (0 until i.cases!!.image.size step 4).count { i.cases!!.image[it].toInt() != 0 })
    }

    @Test fun `l'echelle d'une mesure ignore les points fous, et la rapide est chaude`() {
        val l = SceneSport.echelle((0..99).map { it.toDouble() } + 9999.0 + null); assertEquals(.98, l[100]!!, 0.0); assertNull(l[101]); assertTrue(l[50]!! in 0.4..0.6)
        assertTrue(SceneSport.echelle(listOf(300.0, 360.0, 420.0), inverse = true).let { it[0]!! > it[2]!! }); assertEquals(listOf(.5, .5), SceneSport.echelle(listOf(3.0, 3.0))); assertEquals(listOf(null), SceneSport.echelle(listOf(null)))
    }
}
