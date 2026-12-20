package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.BinaryAnswer
import work.igor.commun.explorer.PointGeo

/** La carte du tracé pour la notification de fin de trajet (igor-geo `POST /geo/trace.png`, croquis 147). */
class CarteTraceTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(100)

    @Test fun `the body holds only the points, 5 decimals, at most 2000`() {
        val trace = List(5000) { PointGeo(45.123456789 + it / 1e5, 4.987654321) }
        val corps = CarteTrace.corps(trace)!!.decodeToString()
        assertTrue(corps, corps.startsWith("{\"points\":[[45.12346,4.98765],"))
        assertEquals(CarteTrace.POINTS_MAX, Regex("\\[[-0-9.]+,[-0-9.]+]").findAll(corps).count())
        assertTrue(corps.endsWith("]]}"))
    }

    @Test fun `bad points are left out, fewer than two gives nothing`() {
        assertNull(CarteTrace.corps(listOf(PointGeo(48.0, 2.0), PointGeo(Double.NaN, 2.0), PointGeo(95.0, 2.0))))
    }

    @Test fun `only a real PNG of reasonable size is kept`() {
        assertNotNull(CarteTrace.image(BinaryAnswer(200, "image/png", png)))
        assertNull(CarteTrace.image(BinaryAnswer(403, "application/json", "{}".encodeToByteArray())))
        assertNull(CarteTrace.image(BinaryAnswer(200, "text/html", png)))
        assertNull(CarteTrace.image(BinaryAnswer(200, "image/png", "<html>".encodeToByteArray())))
        assertNull(CarteTrace.image(BinaryAnswer(200, "image/png", png + ByteArray(CarteTrace.IMAGE_MAX))))
    }
}
