package work.igor.commun.montre

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.montre.parcours.GpxFlux
import work.igor.commun.montre.parcours.LectureGpx

/** « Rentrer » (conception « Finir la montre », § 2) : le cap, la distance, le texte, la demande à igor-geo, le GPX. */
class RentrerPoignetTest {
    private val maison = PointGeo(45.1885, 5.7245)

    @Test fun `the heading, rounded, from 0 to 359`() {
        assertEquals(180, RentrerPoignet.cap(PointGeo(45.0, 5.0), PointGeo(44.99, 5.0)))
        assertEquals(0, RentrerPoignet.cap(PointGeo(45.0, 5.0), PointGeo(45.01, 5.0)))
        assertEquals(90, RentrerPoignet.cap(PointGeo(45.0, 5.0), PointGeo(45.0, 5.01)))
        assertEquals(270, RentrerPoignet.cap(PointGeo(45.0, 5.0), PointGeo(45.0, 4.99)))
        // 359,6° s'arrondit au nord, jamais à 360.
        val presqueNord = Geodesie.projette(PointGeo(45.0, 5.0), 359.6, 1000.0)
        assertEquals(0, RentrerPoignet.cap(PointGeo(45.0, 5.0), presqueNord))
        val ici = Geodesie.projette(maison, 325.0, 2300.0)
        assertEquals(145, RentrerPoignet.cap(ici, maison))
    }

    @Test fun `the compass points, in French`() {
        assertEquals("N", RentrerPoignet.cardinal(0))
        assertEquals("N", RentrerPoignet.cardinal(22))
        assertEquals("NE", RentrerPoignet.cardinal(23))
        assertEquals("E", RentrerPoignet.cardinal(90))
        assertEquals("SE", RentrerPoignet.cardinal(145))
        assertEquals("S", RentrerPoignet.cardinal(180))
        assertEquals("SO", RentrerPoignet.cardinal(225))
        assertEquals("O", RentrerPoignet.cardinal(270))
        assertEquals("NO", RentrerPoignet.cardinal(315))
        assertEquals("N", RentrerPoignet.cardinal(359))
    }

    @Test fun `the distance, in metres then kilometres with a comma`() {
        assertEquals("40 m", RentrerPoignet.distance(42.0))
        assertEquals("850 m", RentrerPoignet.distance(848.0))
        assertEquals("1 km", RentrerPoignet.distance(996.0))
        assertEquals("1 km", RentrerPoignet.distance(1_020.0))
        assertEquals("2,3 km", RentrerPoignet.distance(2_310.0))
        assertEquals("9,9 km", RentrerPoignet.distance(9_940.0))
        assertEquals("10 km", RentrerPoignet.distance(9_960.0))
        assertEquals("12 km", RentrerPoignet.distance(12_400.0))
    }

    @Test fun `the line of the notification`() {
        val ici = Geodesie.projette(maison, 325.0, 2300.0)
        assertEquals("Maison : 2,3 km, cap 145° (SE)", RentrerPoignet.ligne(ici, maison))
        // Avec un itinéraire, sa longueur ; le cap reste celui de la maison.
        assertEquals("Maison : 3,1 km, cap 145° (SE)", RentrerPoignet.ligne(ici, maison, 3_080.0))
        assertEquals(RentrerPoignet.A_LA_MAISON, RentrerPoignet.ligne(Geodesie.projette(maison, 10.0, 20.0), maison))
    }

    @Test fun `the text says what became of the course`() {
        val ici = Geodesie.projette(maison, 325.0, 2300.0)
        assertEquals("Maison : 2,6 km, cap 145° (SE)\nParcours « Maison » sur la montre, à pied.",
            RentrerPoignet.texte(ici, maison, ModeRentrer.PIED, 2_600.0, ParcoursRentrer.Envoye))
        assertEquals("Maison : 2,8 km, cap 145° (SE)\nParcours « Maison » sur la montre, à vélo.",
            RentrerPoignet.texte(ici, maison, ModeRentrer.VELO, 2_800.0, ParcoursRentrer.Envoye))
        assertEquals("Maison : 2,6 km, cap 145° (SE)\nParcours non envoyé : La montre a refusé ce parcours.",
            RentrerPoignet.texte(ici, maison, ModeRentrer.PIED, 2_600.0, ParcoursRentrer.Refuse("La montre a refusé ce parcours.")))
        // Sans itinéraire : le cap et la distance à vol d'oiseau seuls.
        assertEquals("Maison : 2,3 km, cap 145° (SE)\nÀ vol d'oiseau : pas d'itinéraire.",
            RentrerPoignet.texte(ici, maison, ModeRentrer.PIED, 2_600.0, ParcoursRentrer.SansItineraire))
        assertEquals(RentrerPoignet.A_LA_MAISON, RentrerPoignet.texte(maison, maison, ModeRentrer.PIED, null, ParcoursRentrer.SansItineraire))
        assertTrue(RentrerPoignet.texte(ici, maison, ModeRentrer.PIED, 2_600.0, ParcoursRentrer.Refuse("x".repeat(500))).length <= QuestionsPoignet.REPONSE_MAX)
    }

    @Test fun `without the watch, the phone says so`() {
        val ici = Geodesie.projette(maison, 325.0, 2300.0)
        assertEquals("La montre n'est pas connectée : rien n'est parti.\nMaison : 2,3 km, cap 145° (SE)", RentrerPoignet.sansMontre(ici, maison))
    }

    @Test fun `the order of igor-geo, on foot or by bike, rounded to 5 decimals`() {
        val c = RentrerPoignet.corpsRoute(PointGeo(45.1234567, 5.7654321), maison, ModeRentrer.VELO)
        assertEquals(JsonArray(listOf(JsonPrimitive(45.12346), JsonPrimitive(5.76543))), c["from"])
        assertEquals(JsonArray(listOf(JsonPrimitive(45.1885), JsonPrimitive(5.7245))), c["to"])
        assertEquals("bicycle", c["mode"]!!.jsonPrimitive.content)
        assertEquals("fastest", c["route_type"]!!.jsonPrimitive.content)
        assertEquals(JsonArray(emptyList()), c["via"])
        assertEquals("pedestrian", RentrerPoignet.corpsRoute(maison, maison, ModeRentrer.PIED)["mode"]!!.jsonPrimitive.content)
    }

    @Test fun `the modes of the order`() {
        assertEquals(ModeRentrer.PIED, ModeRentrer.lis("pied"))
        assertEquals(ModeRentrer.VELO, ModeRentrer.lis("velo"))
        for (v in listOf(null, "", "Pied", "vélo", "voiture", " pied")) assertNull("$v", ModeRentrer.lis(v))
    }

    @Test fun `the GPX of the route is read back by the watch path`() {
        val trace = listOf(PointGeo(45.17, 5.70), PointGeo(45.18, 5.71), maison)
        val gpx = RentrerPoignet.gpx(trace)!!
        val l = GpxFlux.lis(gpx.byteInputStream())
        assertTrue(l is LectureGpx.Ok)
        l as LectureGpx.Ok
        assertEquals("Maison", l.nom)
        assertEquals(3, l.points.taille)
        assertEquals(45.1885, l.points.lat[2], 1e-7)
        // Moins de deux points (ou des positions impossibles), pas de parcours.
        assertNull(RentrerPoignet.gpx(listOf(maison)))
        assertNull(RentrerPoignet.gpx(listOf(maison, PointGeo(91.0, 5.0))))
    }
}
