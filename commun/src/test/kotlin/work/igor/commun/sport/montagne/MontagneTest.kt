package work.igor.commun.sport.montagne

import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import java.util.Base64
import kotlin.math.abs

/** Le moteur de la montagne d'Igor Sport (croquis 207), sur des reliefs simples et inventés. */
class MontagneTest {
    private val ici = PointGeo(45.0, 5.0)
    private fun plat(m: Int) = Altitudes(ShortArray(256 * 256) { m.toShort() })
    private fun relief(km: Double = 11.0, n: Int = Emprise.POINTS, h: (Float, Float) -> Float): Relief { val pas = km.toFloat() / (n - 1); return Relief(Emprise(ici, km), n, FloatArray(n * n) { h((it % n) * pas, (it / n) * pas) }) }
    private fun Byte.u() = toInt() and 255

    @Test fun `un carreau se lit dans l'ordre du site, et rien d'autre`() {
        val b = ByteArray(256 * 256 * 2); b[0] = 0x25; b[1] = 0x09; b[2] = -5; b[3] = -1
        val t = Base64.getEncoder().encodeToString(b)
        val a = Altitudes.lis(Json.parseToJsonElement("""{"ok":true,"alt":"$t"}"""))!!
        assertEquals(2341, a.m[0].toInt()); assertEquals(-5, a.m[1].toInt()); assertArrayEquals(b, a.octets())
        for (faux in listOf("""{"ok":false,"alt":"$t"}""", """{"ok":true,"alt":"AAAA"}""", """{"ok":true,"alt":"é"}""", """{"ok":true}""", "[]")) assertNull(Altitudes.lis(Json.parseToJsonElement(faux)))
    }

    @Test fun `le bloc de onze kilometres ne demande que quelques carreaux`() {
        val e = Emprise(ici, 11.0)
        assertEquals(12, e.z); assertTrue(e.carreaux.size in 4..9)
        assertEquals(e.carreaux.size, e.carreaux.toSet().size)
        for (km in Emprise.COTES) for (lat in listOf(-60.0, 0.0, 45.0, 70.0)) assertTrue("$km $lat", Emprise(PointGeo(lat, 5.0), km).carreaux.size <= 16)
    }

    @Test fun `un point va dans le bloc et en revient`() {
        val e = Emprise(ici, 11.0)
        assertEquals(5.5, e.x(ici), 1e-6); assertEquals(5.5, e.y(ici), 1e-6)
        val p = e.point(2.0, 9.0); assertEquals(2.0, e.x(p), 1e-6); assertEquals(9.0, e.y(p), 1e-6)
        assertTrue(p.lon < ici.lon && p.lat < ici.lat)
        // Un kilomètre au nord est un kilomètre dans le bloc.
        assertEquals(4.5, e.y(PointGeo(45.0 + 1 / 111.2, 5.0)), 0.01)
        assertFalse(e.contient(PointGeo(46.0, 5.0)))
    }

    @Test fun `le plus petit bloc ou la trace tient`() {
        assertEquals(11.0, Emprise.autour(listOf(ici, PointGeo(45.03, 5.03)))!!.km, 0.0)
        assertEquals(24.0, Emprise.autour(listOf(ici, PointGeo(45.1, 5.0)))!!.km, 0.0)
        assertNull(Emprise.autour(emptyList())); assertNull(Emprise.autour(listOf(PointGeo(-40.0, 0.0), PointGeo(60.0, 5.0))))
    }

    @Test fun `pas de bloc tant qu'un carreau manque, et la mer est a plat`() {
        val e = Emprise(ici, 11.0); val l = e.carreaux
        assertNull(e.assemble(l.drop(1).associateWith { plat(100) }))
        val r = e.assemble(l.associateWith { plat(100) })!!
        assertEquals(100f, r.min, 0f); assertEquals(100f, r.max, 0f)
        assertEquals(0f, e.assemble(l.associateWith { plat(-40) })!!.max, 0f)
        // Une altitude qui monte vers l'est monte dans le bloc, sans marche entre deux carreaux.
        val pente = l.associateWith { c -> Altitudes(ShortArray(65536) { ((c.x - l[0].x) * 256 + it % 256).toShort() }) }
        val m = e.assemble(pente)!!; val pas = (m.m[1] - m.m[0])
        for (i in 1 until m.n) assertEquals(pas, m.m[i] - m.m[i - 1], .01f)
    }

    @Test fun `sur un terrain plat, rien ne fait d'ombre`() {
        val t = Terrain(relief { _, _ -> 500f })
        assertEquals(161 * 161 * 3, t.sommets.size); assertEquals(160 * 160 * 6, t.triangles.size); assertEquals(161 * 161 - 1, t.triangles.max())
        val k = (160 * 321 + 160) * 4
        assertEquals(127, t.image[k].u()); assertEquals(127, t.image[k + 1].u()); assertEquals(255, t.image[k + 2].u()); assertEquals(255, t.image[k + 3].u())
    }

    @Test fun `une crete fait de l'ombre du cote oppose au soleil`() {
        // Une muraille nord-sud au milieu ; le soleil vient du nord-ouest.
        val t = Terrain(relief { x, _ -> if (abs(x - 5.5f) < .2f) 1500f else 500f })
        fun ombre(x: Float) = t.image[(160 * 321 + (x / 11 * 320).toInt()) * 4 + 2].u()
        assertTrue(ombre(6.0f) < 100); assertEquals(255, ombre(3f))
        assertEquals(1f * Terrain.HAUT, t.hauteur(5.5f, 5.5f), 1e-4f); assertEquals(0f, t.hauteur(1f, 1f), 1e-4f); assertEquals(0f, t.hauteur(-5f, 99f), 1e-4f)
    }

    @Test fun `la trace compte en distance et garde ses bouts`() {
        val t = Terrain(relief { _, _ -> 0f })
        val tr = Trace(t, listOf(1f to 5f, 2f to 5f, 2f to 5f, 5f to 5f), listOf(0.0, null, null, 1.0))
        assertEquals(3, tr.x.size); assertEquals(.25f, tr.fractions[1], 1e-5f)
        assertEquals(3f, tr.point(.5f).first, 1e-4f); assertEquals(1f, tr.point(-1f).first, 0f); assertEquals(5f, tr.point(2f).first, 1e-4f)
        assertEquals(12, tr.sommets); assertEquals(.5f, tr.valeurs[1], 0f)
        val g = Trace.G; fun d(x: Float, y: Float) = tr.lueur[((y / 11 * g).toInt() * g + (x / 11 * g).toInt()) * 4].u()
        assertTrue(d(3f, 5f) <= 2); assertTrue(d(3f, 8f) in 60..80)
        val longue = List(5000) { it / 1000f to 1f }; assertTrue(Trace(t, longue).x.size <= Trace.POINTS_MAX); assertEquals(4.999f, Trace(t, longue).x.last(), 0f)
        assertEquals(0, Trace(t, emptyList()).sommets); assertEquals(0, Trace(t, listOf(1f to 1f)).sommets); assertEquals(1f, Trace(t, listOf(1f to 1f)).point(.7f).first, 0f)
    }

    @Test fun `le centre du bloc tombe au centre de l'ecran, ou au decalage demande`() {
        val t = Terrain(relief { _, _ -> 0f })
        val p = CameraMontagne(t, VueMontagne(), 412f, 893f).ecran(5.5f, 5.5f)
        assertEquals(206f, p.x, .5f); assertTrue(p.vu); assertTrue(abs(p.y - 446f) < 40)
        val q = CameraMontagne(t, VueMontagne(cx = -.5f), 850f, 882f).ecran(5.5f, 5.5f); assertEquals(212.5f, q.x, .5f)
        // À plat, le nord en haut : l'est est à droite, le sud en bas.
        val c = CameraMontagne(t, VueMontagne(a = 0f, i = .02f), 412f, 893f)
        assertTrue(c.ecran(6f, 5.5f).x > c.ecran(5f, 5.5f).x); assertTrue(c.ecran(5.5f, 6f).y > c.ecran(5.5f, 5f).y)
        assertFalse(c.ecran(1f, 5.5f).vu)
    }

    @Test fun `une crete cache ce qui est derriere elle`() {
        val t = Terrain(relief { _, y -> if (abs(y - 6.5f) < .3f) 1500f else 0f })
        // L'œil est au sud (cap nul) : le nord du mur est caché, le sud se voit.
        val c = CameraMontagne(t, VueMontagne(a = 0f, i = 1.2f), 412f, 893f)
        assertFalse(c.ecran(5.5f, 5.8f).vu); assertTrue(c.ecran(5.5f, 7.6f).vu)
    }

    @Test fun `le cadre d'une trace reste dans le terrain`() {
        val t = Terrain(relief { _, _ -> 0f })
        val (x, y, d) = CameraMontagne.cadre(Trace(t, listOf(.2f to .2f, 1f to 1f)), 11f)
        assertEquals(1.2f, d, 0f); assertEquals(1.2f, x, 0f); assertEquals(1.2f, y, 0f)
        assertEquals(5.5f, CameraMontagne.cadre(Trace(t, listOf(0f to 0f, 11f to 11f)), 11f).third, 0f)
    }

    @Test fun `le territoire n'allume que ses cases`() {
        val g = CasesTerritoire.image(24f, sequenceOf(12.1 to 0.1, -1.0 to 3.0, 24.0 to 2.0))
        assertEquals(255, g[24 * 4].u()); assertEquals(1, (0 until 48 * 48).count { g[it * 4].u() == 255 })
    }
}
