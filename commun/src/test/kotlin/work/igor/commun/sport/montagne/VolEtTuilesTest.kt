package work.igor.commun.sport.montagne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/** Les enchaînements d'une page à l'autre (croquis 207), et les départs lus dans une tuile. */
class VolEtTuilesTest {
    private val pays = Terrain(Relief(Emprise(PointGeo(45.0, 5.0), 11.0), 5, FloatArray(25)))
    private val ailleurs = Terrain(Relief(Emprise(PointGeo(46.0, 6.0), 11.0), 5, FloatArray(25)))
    private fun trace(p: String, m: String = "") = TraceScene(p, p + m, Trace(pays, listOf(1f to 1f, 2f to 2f)))
    private val base = ImageMontagne(pays, VueMontagne(a = 0f), trace("a"))

    @Test fun `la premiere scene est la tout de suite, et sans animations toutes les autres aussi`() {
        val v = VolMontagne(); assertNull(v.avance(0)); v.va(base, 0, false); assertSame(base, v.image); assertFalse(v.encore)
        val b = base.copy(vue = VueMontagne(a = 2f)); v.va(b, 10, true); assertSame(b, v.image); assertFalse(v.encore)
    }

    @Test fun `une autre trace - l'ancienne s'eteint, la neuve se dessine`() {
        val v = VolMontagne(); v.va(base, 0, false); val b = base.copy(trace = trace("b"), vue = VueMontagne(x = 7f)); v.va(b, 1000, false)
        v.avance(1080).let { assertEquals("a", it!!.trace!!.cle); assertTrue(it.viv in .1f..<.9f) }
        v.avance(1161).let { assertEquals("b", it!!.trace!!.cle); assertTrue(it.prog < .01f); assertEquals(5.5f, it.vue.x, .01f) }
        assertTrue(v.encore); assertSame(b, v.avance(1160 + 1050)); assertFalse(v.encore)
    }

    @Test fun `un autre pays - a plat, puis il se releve`() {
        val v = VolMontagne(); v.va(base, 0, false); val b = ImageMontagne(ailleurs, VueMontagne(a = 1f)); v.va(b, 0, false)
        v.avance(279).let { assertSame(pays, it!!.terrain); assertEquals(0f, it.vue.lev, .01f) }
        v.avance(281).let { assertSame(ailleurs, it!!.terrain); assertEquals(0f, it.vue.lev, .01f); assertEquals(1f, it.vue.a, 0f) }
        assertSame(b, v.avance(2000))
    }

    @Test fun `la meme trace, une autre mesure - elle ne se redessine pas`() {
        val v = VolMontagne(); v.va(base, 0, false); v.va(base.copy(trace = trace("a", "·Pouls"), rev = 1f), 0, false)
        v.avance(10).let { assertEquals("a·Pouls", it!!.trace!!.cle); assertEquals(1f, it.prog, 0f) }; v.avance(260); assertFalse(v.encore)
    }

    @Test fun `le cap revient par le plus court, et le doigt arrete le vol`() {
        val v = VolMontagne(); v.va(base.copy(vue = VueMontagne(a = 6.2f)), 0, false); val b = base.copy(vue = VueMontagne(a = 0f)); v.va(b, 0, false)
        assertTrue(v.avance(350)!!.vue.a > 6.2f)
        v.arrete(); assertFalse(v.encore); assertTrue(v.image!!.vue.a > 6.2f); assertNotSame(b, v.image)
    }

    @Test fun `le cadrage est celui du croquis`() {
        val c = CadrageMontagne.bloc(VueMontagne(), false, 893f, 432f, 70f, false); assertEquals(.92f, c.z, 0f); assertEquals(1 - 502 / 893f, c.cy, 1e-6f)
        CadrageMontagne.bloc(VueMontagne(), true, 882f, 432f, 70f, true).let { assertEquals(-.5f, it.cx, 0f); assertEquals(.5f, it.z, 0f); assertEquals(0f, it.a, 0f) }
        assertEquals(.15f, CadrageMontagne.tourne(VueMontagne(), 0f, 900f).i, 0f)
        assertEquals(Teinte.ORANGE, Teinte.de("rouge")); assertEquals(1f, Teinte.de("#00FF00").v, 0f)
    }

    // --- les tuiles ---
    private fun ByteArrayOutputStream.n(v: Long) { var x = v; while (x > 127) { write((x and 127 or 128).toInt()); x = x ushr 7 }; write(x.toInt()) }
    private fun bloc(k: Int, b: ByteArray) = ByteArrayOutputStream().apply { n((k shl 3 or 2).toLong()); n(b.size.toLong()); write(b) }.toByteArray()
    private fun nombre(k: Int, v: Long) = ByteArrayOutputStream().apply { n((k shl 3).toLong()); n(v) }.toByteArray()
    private fun double(v: Double) = ByteArrayOutputStream().apply { write(3 shl 3 or 1); val l = v.toRawBits(); for (i in 0..7) write((l ushr 8 * i).toInt()) }.toByteArray()
    private fun suite(vararg v: Int) = ByteArrayOutputStream().apply { v.forEach { n(it.toLong()) } }.toByteArray()
    private fun depart(x: Int, y: Int) = bloc(2, bloc(2, suite(0, 0, 1, 1, 2, 2)) + nombre(3, 1) + bloc(4, suite(9, x * 2, y * 2)))
    private fun tuile(vararg t: ByteArray, nom: String = "departs") = bloc(3, bloc(1, nom.toByteArray()) + t.fold(ByteArray(0)) { a, b -> a + b } + bloc(3, "id".toByteArray()) + bloc(3, "km".toByteArray()) + bloc(3, "dp".toByteArray()) + bloc(4, bloc(1, "osm-r12".toByteArray())) + bloc(4, double(14.2)) + bloc(4, nombre(5, 1120)) + nombre(5, 4096))

    @Test fun `les departs d'une tuile, avec leurs attributs et leur place`() {
        val c = Emprise(PointGeo(45.0, 5.0), 11.0).carreaux.first().copy(z = 12)
        val t = tuile(depart(2048, 2048), depart(5000, 10)); val l = TuileDeparts.lis(t, c)
        assertEquals(1, l.size); assertEquals("osm-r12", l[0].texte("id")); assertEquals(14.2, l[0].reel("km")!!, 0.0); assertEquals(1120.0, l[0].reel("dp")!!, 0.0)
        assertEquals((c.x + .5) / 4096 * 360 - 180, l[0].point.lon, 1e-9)
        val g = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(t) } }.toByteArray(); assertEquals(l, TuileDeparts.lis(g, c))
        assertTrue(TuileDeparts.lis(tuile(depart(1, 1), nom = "traces"), c).isEmpty())
    }

    @Test fun `une tuile abimee ne donne rien, sans jamais lever`() {
        val c = Carreau(12, 2100, 1480); val t = tuile(depart(2048, 2048))
        for (n in t.indices) TuileDeparts.lis(t.copyOf(n), c)
        for (n in t.indices) TuileDeparts.lis(t.clone().also { it[n] = -1 }, c)
        assertTrue(TuileDeparts.lis(byteArrayOf(0x1f, 0x8b.toByte(), 1, 2), c).isEmpty()); assertTrue(TuileDeparts.lis(ByteArray(0), c).isEmpty())
    }
}
