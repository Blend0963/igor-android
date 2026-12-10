package work.igor.commun.montre.parcours

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

class EchangeParcoursTest {
    @Test fun gpxEcritPuisRelu() {
        val l1 = listOf(PointGeo(45.1234567, 5.7654321), PointGeo(45.1244567, 5.7664321))
        val l2 = listOf(PointGeo(45.2, 5.8), PointGeo(45.21, 5.81), PointGeo(45.22, 5.82))
        val gpx = EchangeParcours.gpx("Lac <Blanc> & \"Cie\"", listOf(l1, l2))
        val l = GpxFlux.lis(gpx.byteInputStream()) as LectureGpx.Ok
        assertEquals("Lac <Blanc> & \"Cie\"", l.nom)
        assertEquals(5, l.points.taille)
        assertEquals(45.1234567, l.points.lat[0], 1e-9)
        assertEquals(5.82, l.points.lon[4], 1e-9)
        assertTrue(l.points.ele.all { it.isNaN() })
    }

    @Test fun nomDeFichierSur() {
        assertTrue(EchangeParcours.nomValide(EchangeParcours.nouveauNom(1_796_500_000_000L)))
        assertTrue(!EchangeParcours.nomValide("../files/x.gpx"))
        assertTrue(!EchangeParcours.nomValide("a.txt"))
    }
}
