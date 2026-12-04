package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les stations sur la carte : une épingle des transports, pas de bulle ; les seuils de zoom ; les incidents en vue large. */
class StationsCarteTest {
    private val ici = PointGeo(48.89, 2.24)
    private fun station(mode: String, vararg refs: String, lon: Double = ici.lon) =
        Station(PointGeo(ici.lat, lon), mode, "#E2231A", refs.firstOrNull().orEmpty(), refs.joinToString(" · "), refs.map { LigneDeStation(mode, it, "#E2231A") })
    private fun calque(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun `the pictogram follows the mode - metro, train for RER and rail, tram, bus`() {
        assertEquals("subway-variant", Gares.picto("subway")); assertEquals("tram", Gares.picto("tram")); assertEquals("bus", Gares.picto("bus"))
        for (m in listOf("rer", "train", "transilien", "rail", "", "funicular")) assertEquals("train", Gares.picto(m))
        // Chacun a son épingle dessinée d'avance.
        for (m in listOf("subway", "rer", "tram", "bus")) assertTrue(Epingles.image(Famille.TRANSPORT, Gares.picto(m)) in Epingles.images())
    }

    @Test fun `stations from zoom 12,5, bus stops from zoom 15 only`() {
        assertEquals(12.5, Gares.zoomMin("subway"), 0.0); assertEquals(12.5, Gares.zoomMin("rer"), 0.0); assertEquals(12.5, Gares.zoomMin("tram"), 0.0)
        assertEquals(15.0, Gares.zoomMin("bus"), 0.0)
        val toutes = listOf(station("subway", "1"), station("rer", "A"), station("tram", "T2"), station("bus", "141"))
        assertTrue(Gares.aMontrer(toutes, 11.0, null).isEmpty())
        assertTrue(Gares.aMontrer(toutes, 12.49, null).isEmpty())
        assertEquals(listOf("subway", "rer", "tram"), Gares.aMontrer(toutes, 12.5, null).map { it.mode })
        assertEquals(3, Gares.aMontrer(toutes, 14.99, null).size)
        assertEquals(4, Gares.aMontrer(toutes, 15.0, null).size)
    }

    @Test fun `a list read close up does not stay when zooming out - only the view, never more than the cap`() {
        // Lue de près (les bus compris), puis la vue s'éloigne : les bus s'en vont.
        val lues = (0 until 500).map { station("bus", "$it", lon = 2.24 + it * 0.00005) } + station("subway", "1")
        assertEquals(listOf("subway"), Gares.aMontrer(lues, 13.0, null).map { it.mode })
        // Dans la vue (élargie d'une fois sa taille), les plus proches du centre, jamais plus que le plafond.
        val vue = Vue(2.24, 48.88, 2.25, 48.90)
        val vues = Gares.aMontrer(lues, 16.0, vue)
        assertEquals(Gares.MAX_STATIONS, vues.size)
        assertTrue(vues.all { it.position.lon in 2.23..2.26 })
        // Le centre de la vue est à 2,245 (la station 100) : les plus proches sont gardées, celle du bord de la vue élargie non.
        assertTrue(vues.any { it.badge == "50" }); assertTrue(vues.any { it.badge == "100" }); assertFalse(vues.any { it.badge == "399" })
        // Hors de la vue élargie : rien.
        assertTrue(Gares.aMontrer(lues, 16.0, Vue(3.0, 48.88, 3.01, 48.90)).isEmpty())
        assertEquals(7, Gares.aMontrer(lues, 16.0, null, max = 7).size)
    }

    @Test fun `under the pin - three lines at most then +N, only from zoom 15,2`() {
        val s = station("subway", "1", "4", "7", "11", "14")
        assertNull(Gares.lignesDessous(s, 15.19))
        assertEquals("1 · 4 · 7 +2", Gares.lignesDessous(s, 15.2))
        assertEquals("1 · 4 · 7", Gares.lignesDessous(station("subway", "1", "4", "7"), 16.0))
        assertEquals("141", Gares.lignesDessous(station("bus", "141"), 16.0))
        // Une ligne citée deux fois ne compte qu'une fois.
        assertEquals("43 · 93", Gares.lignesDessous(station("bus", "43", "93", "43"), 16.0))
        // Sans le détail des lignes : le texte du serveur (« a · b · c »), ou l'ancien (séparé par des espaces).
        val sans = Station(ici, "bus", "#7D8796", "43", "43 · 73 · 93 · N11", emptyList())
        assertEquals("43 · 73 · 93 +1", Gares.lignesDessous(sans, 16.0))
        assertEquals("1 · 4 · 7 +2", Gares.lignesDessous(sans.copy(refs = "1 4 7 11 14"), 16.0))
        assertNull(Gares.lignesDessous(sans.copy(refs = ""), 18.0))
        assertEquals("43 · 73 +2", Gares.lignesDessous(sans, 16.0, max = 2))
    }

    @Test fun `the zoom steps - one more each time a threshold is passed`() {
        assertEquals(listOf(9.5, 10.0, 12.5, 13.0, 13.0, 15.0, 15.2), Gares.PALIERS)
        assertEquals(0, Gares.palier(9.0)); assertEquals(2, Gares.palier(11.0)); assertEquals(3, Gares.palier(12.5))
        assertEquals(5, Gares.palier(14.9)); assertEquals(6, Gares.palier(15.0)); assertEquals(7, Gares.palier(15.2)); assertEquals(7, Gares.palier(20.0))
        // Du zoom 15,5 au zoom 11 : le palier change, les écrans sont prévenus.
        assertTrue(Gares.palier(15.5) != Gares.palier(11.0))
    }

    @Test fun `the pin layer of the stations - minzoom on the layer, each point's own zoom, lines under from 15,2, no overlapping text`() {
        val e = calque(CalquesPoints.epingles("x-epingle", "x", false, zoomMin = Gares.ZOOM_STATIONS, zoomTitres = Gares.ZOOM_REFS))
        assertEquals(12.5, e["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("""["all",["!=",["get","forme"],""],[">=",["zoom"],["coalesce",["get","zmin"],0]]]""", e["filter"].toString())
        val l = e["layout"]!!.jsonObject
        assertEquals("""["step",["zoom"],"",15.2,["get","titre"]]""", l["text-field"].toString())
        assertNull(l["text-allow-overlap"]); assertNull(l["text-ignore-placement"])
        assertEquals("true", l["text-optional"].toString())
        // La taille : celle des autres épingles, en pixels, bornée (36 × 45 dp × 0,7 au plus hors voiture : 25 × 32).
        assertEquals(calque(CalquesPoints.epingles("y", "y", false))["layout"]!!.jsonObject["icon-size"], l["icon-size"])
        assertTrue(l["icon-size"].toString().endsWith(""",18,["case",["==",["get","forme"],"voiture"],1.133,0.7]]"""))
        // Les autres couches : comme avant (ni minzoom, ni zoom dans le filtre).
        val autre = calque(CalquesPoints.epingles("y", "y", false))
        assertNull(autre["minzoom"]); assertEquals("""["!=",["get","forme"],""]""", autre["filter"].toString())
        assertEquals("""["get","titre"]""", autre["layout"]!!.jsonObject["text-field"].toString())
        // Les autres calques de points de la couche portent le même minzoom.
        assertEquals(12.5, calque(CalquesPoints.insignes("i", "x", gras = true, zoomMin = 12.5))["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(12.5, calque(CalquesPoints.etiquettes("t", "x", zoomMin = 12.5))["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertNull(calque(CalquesPoints.insignes("i", "x", gras = true))["minzoom"])
        assertEquals("""["all",["==",["get","image"],""],[">=",["zoom"],["coalesce",["get","zmin"],0]]]""", CalquesPoints.filtreAvecZoom("image", ""))
    }

    @Test fun `Mapbox's stop names - only from zoom 15,2, one line lower when Igor's pin writes its lines`() {
        val sans = calque(Epingles.calqueArrets(emptySet(), insignes = false))["layout"]!!.jsonObject
        assertEquals("""["step",["zoom"],"",15.2,["get","name"]]""", sans["text-field"].toString())
        assertEquals("[0,0.2]", sans["text-offset"].toString())
        assertEquals("false", sans["icon-allow-overlap"].toString()); assertNull(sans["text-allow-overlap"])
        assertEquals("[0,1.3]", calque(Epingles.calqueArrets(emptySet(), insignes = true))["layout"]!!.jsonObject["text-offset"].toString())
    }

    // --- les incidents ---
    private fun incident(id: String, sorte: String = "closed", routes: List<String> = emptyList(), retard: Int = 0) =
        Incident(id, sorte, "Route fermée", sorte == "closed", "", "", "", routes, retard, listOf(ici))

    @Test fun `incidents - none in a wide view, main roads only up to zoom 13, all of them close up`() {
        val rue = incident("rue"); val a86 = incident("a86", routes = listOf("A86")); val n13 = incident("n13", "works", listOf("N 13"))
        val accident = incident("acc", "accident"); val bouchon = incident("jam", "jam", retard = 420); val d9 = incident("d9", routes = listOf("D9"))
        assertFalse(Alertes.important(rue)); assertFalse(Alertes.important(d9)); assertFalse(Alertes.important(incident("j", "jam", retard = 60)))
        assertTrue(Alertes.important(a86)); assertTrue(Alertes.important(n13)); assertTrue(Alertes.important(accident)); assertTrue(Alertes.important(bouchon))
        val tous = listOf(rue, a86, d9, n13, accident, bouchon)
        assertTrue(Alertes.aDessiner(tous, 9.99).isEmpty())
        assertEquals(listOf("a86", "n13", "acc", "jam"), Alertes.aDessiner(tous, 11.0).map { it.id })
        assertEquals(4, Alertes.aDessiner(tous, 12.99).size)
        assertEquals(listOf("a86", "n13", "acc", "jam", "rue", "d9"), Alertes.aDessiner(tous, 13.0).map { it.id })
        // Sans zoom connu : comme de près. Jamais plus que le plafond, les importants gardés.
        assertEquals(6, Alertes.aDessiner(tous, null).size)
        val foule = (0 until 100).map { incident("r$it") } + a86
        assertEquals(Alertes.MAX_INCIDENTS, Alertes.aDessiner(foule, 16.0).size)
        assertEquals("a86", Alertes.aDessiner(foule, 16.0).first().id)
    }
}
