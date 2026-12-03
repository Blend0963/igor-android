package work.igor.commun

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPOutputStream

class PmTilesTest {
    @Test fun `tile ids follow the Hilbert curve of the PMTiles spec`() {
        assertEquals(0L, PmTiles.tileId(0, 0, 0))
        assertEquals(1L, PmTiles.tileId(1, 0, 0))
        assertEquals(2L, PmTiles.tileId(1, 0, 1))
        assertEquals(3L, PmTiles.tileId(1, 1, 1))
        assertEquals(4L, PmTiles.tileId(1, 1, 0))
        assertEquals(5L, PmTiles.tileId(2, 0, 0))
        // Le premier identifiant d'un niveau z est la somme des 4^k pour k < z.
        assertEquals(((1L shl 26) - 1) / 3, PmTiles.tileId(13, 0, 0))
    }

    @Test fun `out of range tiles have no id`() {
        assertNull(PmTiles.tileIdOrNull(1, 2, 0))
        assertNull(PmTiles.tileIdOrNull(-1, 0, 0))
        assertNull(PmTiles.tileIdOrNull(27, 0, 0))
    }

    @Test fun `reads the header, then the tiles through the root directory`() {
        val f = Fabrique(gzipDirs = true)
        val p = PmTiles.ouvre(f.lecture())
        assertEquals(0, p.entete.minZoom)
        assertEquals(2, p.entete.maxZoom)
        assertEquals(2.35, p.entete.centreLon, 1e-6)
        assertEquals(48.85, p.entete.centreLat, 1e-6)
        assertEquals(PmTiles.Compression.GZIP, p.entete.compressionTuiles)
        assertArrayEquals("z0".toByteArray(), p.tuile(0, 0, 0))
        assertArrayEquals("z1-1-1".toByteArray(), p.tuile(1, 1, 1))
        assertArrayEquals("z1-1-1".toByteArray(), p.tuile(1, 1, 0)) // couvert par la répétition (run length 2)
        assertNull(p.tuile(1, 0, 0))
        assertNull(p.tuile(2, 3, 3))
    }

    @Test fun `follows a leaf directory`() {
        val f = Fabrique(gzipDirs = false, feuille = true)
        val p = PmTiles.ouvre(f.lecture())
        assertArrayEquals("z0".toByteArray(), p.tuile(0, 0, 0))
        assertArrayEquals("z1-1-1".toByteArray(), p.tuile(1, 1, 1))
    }

    @Test fun `refuses what is not a PMTiles v3 file`() {
        val faux = ByteArray(200)
        val r = runCatching { PmTiles.ouvre(PmTiles.Lecture { o, n -> faux.copyOfRange(o.toInt(), (o + n).toInt().coerceAtMost(faux.size)) }) }
        assertTrue(r.isFailure)
    }

    @Test fun `gzip tiles are unpacked for the map engine`() {
        val brut = "tuile".toByteArray()
        val gz = ByteArrayOutputStream().also { GZIPOutputStream(it).use { g -> g.write(brut) } }.toByteArray()
        assertArrayEquals(brut, PmTiles.decompresse(gz, PmTiles.Compression.GZIP))
        assertArrayEquals(brut, PmTiles.decompresse(brut, PmTiles.Compression.AUCUNE))
    }

    /** Un petit fichier PMTiles v3 fabriqué à la main : trois tuiles, dont une répétée. */
    private class Fabrique(val gzipDirs: Boolean, val feuille: Boolean = false) {
        fun varint(out: ByteArrayOutputStream, v0: Long) {
            var v = v0
            while (v >= 0x80) { out.write(((v and 0x7f) or 0x80).toInt()); v = v ushr 7 }
            out.write(v.toInt())
        }
        data class E(val id: Long, val off: Long, val len: Long, val run: Long)
        fun dir(es: List<E>): ByteArray {
            val o = ByteArrayOutputStream()
            varint(o, es.size.toLong())
            var last = 0L
            es.forEach { varint(o, it.id - last); last = it.id }
            es.forEach { varint(o, it.run) }
            es.forEach { varint(o, it.len) }
            es.forEachIndexed { i, e ->
                val prev = es.getOrNull(i - 1)
                if (prev != null && e.off == prev.off + prev.len) varint(o, 0) else varint(o, e.off + 1)
            }
            val b = o.toByteArray()
            return if (!gzipDirs) b else ByteArrayOutputStream().also { GZIPOutputStream(it).use { g -> g.write(b) } }.toByteArray()
        }

        fun lecture(): PmTiles.Lecture {
            val t0 = "z0".toByteArray(); val t1 = "z1-1-1".toByteArray()
            val donnees = t0 + t1
            // Tuile 0 (z0), tuile 3 (z1 1 1) répétée sur 3 et 4.
            val entrees = listOf(E(0, 0, t0.size.toLong(), 1), E(3, t0.size.toLong(), t1.size.toLong(), 2))
            val racine: ByteArray
            val feuilles: ByteArray
            if (feuille) {
                feuilles = dir(entrees)
                racine = dir(listOf(E(0, 0, feuilles.size.toLong(), 0)))
            } else { racine = dir(entrees); feuilles = ByteArray(0) }
            val h = ByteBuffer.allocate(127).order(ByteOrder.LITTLE_ENDIAN)
            h.put("PMTiles".toByteArray()); h.put(3)
            val racineOff = 127L
            val metaOff = racineOff + racine.size
            val feuilleOff = metaOff
            val donneesOff = feuilleOff + feuilles.size
            h.putLong(racineOff); h.putLong(racine.size.toLong())
            h.putLong(metaOff); h.putLong(0)
            h.putLong(feuilleOff); h.putLong(feuilles.size.toLong())
            h.putLong(donneesOff); h.putLong(donnees.size.toLong())
            h.putLong(3); h.putLong(2); h.putLong(2)
            h.put(1) // groupé
            h.put(if (gzipDirs) 2 else 1) // compression interne
            h.put(2) // tuiles en gzip
            h.put(1) // MVT
            h.put(0); h.put(2)
            h.putInt(-50000000); h.putInt(410000000); h.putInt(99000000); h.putInt(516000000)
            h.put(10); h.putInt(23500000); h.putInt(488500000)
            val tout = h.array() + racine + feuilles + donnees
            return PmTiles.Lecture { o, n -> tout.copyOfRange(o.toInt(), (o + n).toInt().coerceAtMost(tout.size)) }
        }
    }
}

class StyleIgorTest {
    @Test fun `the offline style reads local tiles, with local glyphs`() {
        val s = StyleIgor.json("http://127.0.0.1:4321", minZoom = 0, maxZoom = 14, avecNoms = true)
        assertTrue(s.contains("\"tiles\":[\"http://127.0.0.1:4321/tuiles/{z}/{x}/{y}.pbf\"]"))
        assertTrue(s.contains("\"maxzoom\":14"))
        assertTrue(s.contains("\"source-layer\":\"osm\""))
        assertTrue(s.contains("place-names"))
        assertTrue(!s.contains("demotiles"))
    }

    @Test fun `the light style has no text`() {
        val s = StyleIgor.json("http://127.0.0.1:1", 0, 14, avecNoms = false)
        assertTrue(!s.contains("\"symbol\""))
        assertTrue(s.contains("roads"))
    }
}
