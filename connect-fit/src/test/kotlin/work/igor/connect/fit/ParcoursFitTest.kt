package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.CoursePoint
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.EventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitCourse
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitCoursePoint
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcoursFitTest {
    private val M = 1.0 / 111_195.0
    private val t0 = 1_765_000_000L

    /** Une ligne droite vers le nord. */
    private fun ligne(n: Int, pasM: Double = 20.0) =
        Triple(DoubleArray(n) { 45.0 + it * pasM * M }, DoubleArray(n) { 5.0 }, DoubleArray(n) { 1000.0 + it })

    /** Un L : 500 m vers le nord, puis 500 m vers l'est (virage à droite). */
    private fun enL(): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val la = mutableListOf<Double>(); val lo = mutableListOf<Double>()
        for (i in 0..25) { la += 45.0 + i * 20 * M; lo += 5.0 }
        for (i in 1..25) { la += 45.0 + 500 * M; lo += 5.0 + i * 20 * M / Math.cos(Math.toRadians(45.0)) }
        return Triple(la.toDoubleArray(), lo.toDoubleArray(), DoubleArray(la.size) { Double.NaN })
    }

    private fun fit(p: Triple<DoubleArray, DoubleArray, DoubleArray>, virages: Boolean = true, nom: String = "Essai") =
        ParcoursFit.construis(nom, p.first, p.second, p.third, virages, t0)

    @Test fun construitPuisRelit() {
        val p = ligne(100)
        assertTrue(ParcoursFit.relis(fit(p), p.first, p.second))
    }

    @Test fun typeEstCourses() {
        assertEquals(FileType.FILETYPE.COURSES, FitFile.parseIncoming(fit(ligne(10))).fileType)
    }

    @Test fun stopApresLesRecords() {
        val r = FitFile.parseIncoming(fit(enL())).records
        val dernierRecord = r.indexOfLast { it is FitRecord }
        val stop = r.indexOfFirst { it is FitEvent && it.eventType == EventType.STOP_DISABLE_ALL }
        val start = r.indexOfFirst { it is FitEvent && it.eventType == EventType.START }
        assertTrue(start in 0 until r.indexOfFirst { it is FitRecord })
        assertTrue(stop > dernierRecord)
    }

    @Test fun nomDansLeCours() {
        val c = FitFile.parseIncoming(fit(ligne(10), nom = "Lac Blanc")).records.filterIsInstance<FitCourse>().single()
        assertEquals("Lac Blanc", c.name)
    }

    @Test fun distanceEtAltitudeDansLesRecords() {
        val recs = FitFile.parseIncoming(fit(ligne(11))).records.filterIsInstance<FitRecord>()
        assertEquals(11, recs.size)
        assertEquals(200.0, recs.last().distance!!, 1.0)
        assertEquals(1010.0, recs.last().altitude!!.toDouble(), 0.5)
    }

    @Test fun viragesAjoutes() {
        val pts = FitFile.parseIncoming(fit(enL())).records.filterIsInstance<FitCoursePoint>()
        assertEquals(1, pts.size)
        assertEquals(CoursePoint.RIGHT, pts.single().type)
        assertEquals(500.0, pts.single().distance!!, 25.0)
    }

    @Test fun sansViragesAucunPointDeParcours() {
        assertTrue(FitFile.parseIncoming(fit(enL(), virages = false)).records.none { it is FitCoursePoint })
    }

    @Test fun relitRefuseUnOctetChange() {
        val p = ligne(100)
        val o = fit(p)
        for (k in listOf(20, o.size / 2, o.size - 3)) {
            val c = o.copyOf(); c[k] = (c[k] + 1).toByte()
            assertFalse("octet $k", ParcoursFit.relis(c, p.first, p.second))
        }
    }

    @Test fun relitRefuseDautresPoints() {
        val p = ligne(100)
        val o = fit(p)
        val autre = p.first.copyOf(); autre[50] += 0.001
        assertFalse(ParcoursFit.relis(o, autre, p.second))
        assertFalse(ParcoursFit.relis(o, p.first.copyOf(99), p.second.copyOf(99)))
    }

    @Test fun relitRefuseUnFichierQuiNestPasUnParcours() {
        assertFalse(ParcoursFit.relis(ByteArray(0), doubleArrayOf(), doubleArrayOf()))
        assertFalse(ParcoursFit.relis("pas un fit".toByteArray(), doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 2.0)))
    }

    @Test fun grosParcours() {
        val n = 20_000
        val p = Triple(DoubleArray(n) { 45.0 + it * 5 * M }, DoubleArray(n) { 5.0 + 0.001 * Math.sin(it / 30.0) }, DoubleArray(n) { 800.0 })
        val debut = System.nanoTime()
        val o = fit(p)
        assertTrue(ParcoursFit.relis(o, p.first, p.second))
        assertTrue(System.nanoTime() - debut < 20_000_000_000L)
    }
}
