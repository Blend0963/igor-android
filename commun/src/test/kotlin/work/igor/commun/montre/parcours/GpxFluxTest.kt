package work.igor.commun.montre.parcours

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class GpxFluxTest {
    private fun lis(s: String): LectureGpx = GpxFlux.lis(ByteArrayInputStream(s.toByteArray(Charsets.UTF_8)))
    private fun ok(s: String): LectureGpx.Ok = lis(s).let { assertTrue("attendu Ok : $it", it is LectureGpx.Ok); it as LectureGpx.Ok }
    private fun refus(s: String): RaisonGpx = lis(s).let { assertTrue("attendu Refus : $it", it is LectureGpx.Refus); (it as LectureGpx.Refus).raison }

    private val entete = """<?xml version="1.0" encoding="UTF-8"?>"""

    @Test fun petitTraceLu() {
        val r = ok("""$entete<gpx version="1.1"><trk><name>Tour du lac</name>
            <trkseg><trkpt lat="45.1" lon="5.7"><ele>210.5</ele></trkpt><trkpt lat="45.2" lon="5.8"><ele>220</ele></trkpt></trkseg>
            <trkseg><trkpt lat='45.3' lon='5.9'/></trkseg></trk></gpx>""")
        assertEquals("Tour du lac", r.nom)
        assertEquals(3, r.points.taille)
        assertEquals(45.3, r.points.lat[2], 1e-9)
        assertEquals(5.9, r.points.lon[2], 1e-9)
        assertEquals(210.5, r.points.ele[0], 1e-9)
        assertTrue(r.points.ele[2].isNaN())
        assertEquals(1, r.traces)
    }

    @Test fun routeAccepteeSansTrace() {
        val r = ok("""<gpx><rte><name>Route</name><rtept lat="1" lon="2"/><rtept lat="1.1" lon="2.1"/></rte></gpx>""")
        assertEquals("Route", r.nom)
        assertEquals(2, r.points.taille)
    }

    @Test fun seulementDesReperesRefuse() {
        assertEquals(RaisonGpx.SANS_TRACE, refus("""<gpx><wpt lat="1" lon="2"/><wpt lat="1.1" lon="2.1"/><wpt lat="1.2" lon="2.2"/></gpx>"""))
    }

    @Test fun premierTraceSeulement() {
        val r = ok("""<gpx><trk><trkseg><trkpt lat="1" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk>
            <trk><trkseg><trkpt lat="3" lon="3"/><trkpt lat="4" lon="4"/></trkseg></trk>
            <trk><trkseg><trkpt lat="5" lon="5"/></trkseg></trk></gpx>""")
        assertEquals(2, r.points.taille)
        assertEquals(2.0, r.points.lat[1], 0.0)
        assertEquals(3, r.traces)
    }

    @Test fun leNomDUnPointNestPasLeNomDuTrace() {
        val r = ok("""<gpx><trk><trkseg><trkpt lat="1" lon="1"><name>P1</name></trkpt><trkpt lat="2" lon="2"/></trkseg></trk></gpx>""")
        assertEquals(null, r.nom)
    }

    @Test fun doctypeRefuse() {
        assertEquals(RaisonGpx.DTD, refus("""$entete<!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/passwd">]><gpx><trk><trkseg><trkpt lat="1" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk></gpx>"""))
    }

    @Test fun entiteRefusee() {
        assertEquals(RaisonGpx.DTD, refus("""<gpx><!ENTITY a "b"><trk><trkseg><trkpt lat="1" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk></gpx>"""))
    }

    @Test fun bomEtCrlfLus() {
        val r = ok("﻿$entete\r\n<gpx>\r\n<trk>\r\n<trkseg>\r\n<trkpt lat=\"1\"\r\n lon=\"1\"/>\r\n<trkpt lat=\"2\" lon=\"2\"/>\r\n</trkseg></trk></gpx>\r\n")
        assertEquals(2, r.points.taille)
    }

    @Test fun commentairesEtCdataIgnores() {
        val r = ok("""<gpx><!-- <trkpt lat="9" lon="9"/> --><trk><name><![CDATA[A & B]]></name><trkseg><trkpt lat="1" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk></gpx>""")
        assertEquals("A & B", r.nom)
        assertEquals(2, r.points.taille)
    }

    @Test fun entitesDuNomDecodees() {
        assertEquals("Col d'Ornon", ok("""<gpx><trk><name>Col d&apos;Ornon</name><trkseg><trkpt lat="1" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk></gpx>""").nom)
    }

    @Test fun horsBornesIgnores() {
        assertEquals(RaisonGpx.TROP_PEU, refus("""<gpx><trk><trkseg><trkpt lat="91" lon="1"/><trkpt lat="2" lon="181"/><trkpt lat="NaN" lon="1"/><trkpt lat="2" lon="2"/></trkseg></trk></gpx>"""))
    }

    @Test fun altitudeAberranteOubliee() {
        val r = ok("""<gpx><trk><trkseg><trkpt lat="1" lon="1"><ele>20000</ele></trkpt><trkpt lat="2" lon="2"><ele>-501</ele></trkpt><trkpt lat="3" lon="3"><ele>8848</ele></trkpt></trkseg></trk></gpx>""")
        assertTrue(r.points.ele[0].isNaN())
        assertTrue(r.points.ele[1].isNaN())
        assertEquals(8848.0, r.points.ele[2], 0.0)
    }

    @Test fun pasUnGpx() {
        assertEquals(RaisonGpx.ILLISIBLE, refus("""<html><body>bonjour</body></html>"""))
        assertEquals(RaisonGpx.ILLISIBLE, refus(""))
    }

    @Test fun baliseJamaisFermee() {
        val debut = System.nanoTime()
        assertEquals(RaisonGpx.ILLISIBLE, refus("<gpx><trk><trkseg><trkpt lat=\"1\" lon=\"1\"/><trkpt lat=\"2\" lon=\"2\"/><trkpt " + "a".repeat(5_000_000)))
        assertTrue(System.nanoTime() - debut < 5_000_000_000L)
    }

    @Test fun tropGrosArrete() {
        var lus = 0L
        val sansFin = object : InputStream() {
            val motif = "<!-- remplissage -->".toByteArray()
            var i = 0
            override fun read(): Int { lus++; return motif[i++ % motif.size].toInt() }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                for (k in 0 until len) b[off + k] = motif[(i + k) % motif.size]
                i += len; lus += len; return len
            }
        }
        val debut = System.nanoTime()
        val r = GpxFlux.lis(java.io.SequenceInputStream(ByteArrayInputStream("<gpx>".toByteArray()), sansFin))
        assertEquals(LectureGpx.Refus(RaisonGpx.TROP_GROS), r)
        assertTrue("lu $lus octets", lus <= GpxFlux.TAILLE_MAX + 1_000_000)
        assertTrue(System.nanoTime() - debut < 15_000_000_000L)
    }

    @Test fun grosFichierLuEnEntier() {
        // Environ 30 Mo, 400 000 points : une longue randonnée horodatée.
        val sb = StringBuilder("<gpx><trk><trkseg>")
        for (k in 0 until 400_000) sb.append("<trkpt lat=\"").append(45 + k * 1e-6).append("\" lon=\"5.5\"><ele>1000</ele><time>2026-12-10T08:00:00Z</time></trkpt>\n")
        sb.append("</trkseg></trk></gpx>")
        val r = ok(sb.toString())
        assertEquals(400_000, r.points.taille)
    }

    @Test fun tropDePointsArrete() {
        val gpx = "<gpx><trk><trkseg>" + (1..20).joinToString("") { "<trkpt lat=\"45.$it\" lon=\"5.$it\"/>" } + "</trkseg></trk></gpx>"
        assertEquals(LectureGpx.Refus(RaisonGpx.TROP_DE_POINTS), GpxFlux.lis(gpx.byteInputStream(), pointsMax = 10))
        assertTrue(GpxFlux.lis(gpx.byteInputStream(), pointsMax = 20) is LectureGpx.Ok)
    }
}
