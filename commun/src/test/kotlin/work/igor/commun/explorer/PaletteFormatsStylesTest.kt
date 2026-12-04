package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteFormatsStylesTest {
    // --- la palette : le croquis 59, et pour la nuit la palette « E. Atelier » du croquis 65 ---
    @Test fun `the Atelier night (croquis 65, E) and the croquis 59 day`() {
        val n = PaletteExplorer.NUIT
        assertEquals("#0B0B0A", n.sol); assertEquals("#10100F", n.ilot); assertEquals("#1F1E1C", n.batimentHaut); assertEquals("#191817", n.batiment)
        assertEquals("#131211", n.batimentCote)
        assertEquals("#6F6A62", n.rue); assertEquals("#A8A195", n.grandAxe); assertEquals("#E2A94A", n.autoroute); assertEquals("#857F73", n.rail)
        assertEquals("#153A22", n.vegetation); assertEquals("#3FA052", n.arbres); assertEquals("#104A75", n.eau); assertEquals("#DCD6CA", n.nom)
        assertEquals("#E9E4DA", PaletteExplorer.JOUR.sol); assertEquals("#EAC27A", PaletteExplorer.JOUR.autoroute)
        assertEquals("#B9CDD4", PaletteExplorer.JOUR.eau); assertEquals("#E6E0D6", PaletteExplorer.JOUR.batimentHaut)
        assertEquals("#6CC4F5", PaletteExplorer.NUIT.itineraire); assertEquals("#2F8FD0", PaletteExplorer.JOUR.itineraire)
        assertEquals("#E0372F", PaletteExplorer.TRACE); assertEquals("#E2A94A", PaletteExplorer.ALERTE); assertEquals("#5CC28F", PaletteExplorer.BON)
        assertEquals("#6B665E", PaletteExplorer.AUTRES_ITINERAIRES)
        assertEquals("#1B1A18", PaletteExplorer.CARTE)
        // Le liseré sombre de l'itinéraire, pour qu'il se détache des routes claires.
        assertEquals("#0E2E42", PaletteExplorer.LISERE_ITINERAIRE)
    }

    @Test fun `every colour is plain hex`() {
        val hex = Regex("^#[0-9A-F]{6}$")
        for (p in listOf(PaletteExplorer.NUIT, PaletteExplorer.JOUR)) { assertEquals(14, p.toutes().size); for (c in p.toutes()) assertTrue(c, hex.matches(c)) }
        for (c in PaletteExplorer.application()) assertTrue(c, hex.matches(c))
        for (c in listOf(PaletteExplorer.LISERE_ITINERAIRE, PaletteExplorer.LISERE_AUTRES_ITINERAIRES)) assertTrue(c, hex.matches(c))
    }

    @Test fun `Igor's theme - Mapbox Standard in the Atelier colours, night only, colours kept, no Mapbox place labels`() {
        for (e in Eclairage.entries) {
            val c = PaletteExplorer.configStandard(ThemeCarte.IGOR, e).toMap()
            assertEquals("night", c["lightPreset"])
            // « monochrome » ôterait leur couleur aux arbres : le thème qui garde les couleurs.
            assertEquals("default", c["theme"])
            assertEquals("#0B0B0A", c["colorLand"]); assertEquals("#104A75", c["colorWater"]); assertEquals("#153A22", c["colorGreenspace"])
            assertEquals("#6F6A62", c["colorRoads"]); assertEquals("#A8A195", c["colorTrunks"]); assertEquals("#E2A94A", c["colorMotorways"])
            assertEquals("#1F1E1C", c["colorBuildings"]); assertEquals("#DCD6CA", c["colorPlaceLabels"]); assertEquals("#DCD6CA", c["colorRoadLabels"])
            for (k in listOf("colorCommercial", "colorEducation", "colorMedical", "colorIndustrial")) assertEquals("#10100F", c[k])
            assertEquals(false, c["showPointOfInterestLabels"]); assertEquals(false, c["showTransitLabels"])
            // Aucun réglage inventé pour les arbres ni le rail.
            assertTrue(c.keys.none { it.contains("Tree", ignoreCase = true) || it.contains("Rail", ignoreCase = true) })
        }
    }

    @Test fun `Mapbox's theme - its own colours, the chosen light, Igor's pins instead of its place labels`() {
        val jour = PaletteExplorer.configStandard(ThemeCarte.MAPBOX, Eclairage.JOUR).toMap()
        assertEquals(mapOf("lightPreset" to "day", "theme" to "default", "showPointOfInterestLabels" to false, "showTransitLabels" to false), jour)
        assertEquals("dawn", PaletteExplorer.configStandard(ThemeCarte.MAPBOX, Eclairage.AUBE).toMap()["lightPreset"])
        assertEquals("dusk", PaletteExplorer.configStandard(ThemeCarte.MAPBOX, Eclairage.CREPUSCULE).toMap()["lightPreset"])
        assertEquals("night", PaletteExplorer.configStandard(ThemeCarte.MAPBOX, Eclairage.NUIT).toMap()["lightPreset"])
        // Aucune couleur d'Igor dans le thème Mapbox.
        for (e in Eclairage.entries) assertTrue(PaletteExplorer.configStandard(ThemeCarte.MAPBOX, e).none { it.first.startsWith("color") })
        assertEquals(PaletteExplorer.NUIT, PaletteExplorer.sol(Eclairage.CREPUSCULE))
        assertEquals(PaletteExplorer.JOUR, PaletteExplorer.sol(Eclairage.AUBE))
    }

    // --- les formats ---
    @Test fun `distances in French`() {
        assertEquals("0 m", Formats.distance(0.0)); assertEquals("350 m", Formats.distance(348.0)); assertEquals("950 m", Formats.distance(951.0))
        assertEquals("1,2 km", Formats.distance(1180.0)); assertEquals("21,7 km", Formats.distance(21_700.0)); assertEquals("214 km", Formats.distance(214_300.0))
        assertEquals("1 km", Formats.distance(996.0))
    }

    @Test fun `durations in French`() {
        assertEquals("moins d'une minute", Formats.duree(20.0)); assertEquals("4 min", Formats.duree(240.0)); assertEquals("38 min", Formats.duree(2280.0))
        assertEquals("1 h", Formats.duree(3600.0)); assertEquals("2 h 05", Formats.duree(7500.0)); assertEquals("1 j 2 h", Formats.duree(93_600.0))
    }

    @Test fun `hours, prices and delays`() {
        val t = java.time.ZonedDateTime.of(2026, 12, 3, 18, 42, 0, 0, java.time.ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()
        assertEquals("18:42", Formats.heure(t, java.time.ZoneId.of("Europe/Paris")))
        assertEquals("1,79 €", Formats.prix(1.79)); assertEquals("2,90 €", Formats.prix(2.9))
        assertEquals("+6 min", Formats.retard(360.0)); assertEquals("", Formats.retard(20.0))
        assertEquals("47", Formats.vitesse(13.1)) // m/s → km/h
    }

    // --- les styles des fonds autres que Mapbox ---
    @Test fun `a raster style, as the engine reads it`() {
        val s = Json.parseToJsonElement(StylesCarte.raster("https://igor.example/site/app/geo/basemap/{z}/{x}/{y}.png", 512, 19, "#181715")).jsonObject
        assertEquals(8, s["version"]!!.jsonPrimitive.content.toInt())
        val src = s["sources"]!!.jsonObject["igor-fond"]!!.jsonObject
        assertEquals("https://igor.example/site/app/geo/basemap/{z}/{x}/{y}.png", src["tiles"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals(512, src["tileSize"]!!.jsonPrimitive.content.toInt())
        assertEquals("background", s["layers"]!!.jsonArray[0].jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test fun `addresses of a style served by igor-geo are made whole, under the site only`() {
        val base = "https://igor.example/site/app/geo/"
        val brut = """{"version":8,"glyphs":"/site/app/geo/spare/fonts/{fontstack}/{range}.pbf","sources":{"s":{"type":"vector","tiles":["/site/app/geo/spare/{z}/{x}/{y}.mvt","spare/x/{z}.mvt"]},
            "o":{"type":"raster","tiles":["https://ailleurs.example/{z}.png"]},"u":{"type":"vector","url":"/site/app/geo/spare/t.json"}},"layers":[]}"""
        val s = Json.parseToJsonElement(StylesCarte.absolu(brut, base)).jsonObject
        assertEquals("https://igor.example/site/app/geo/spare/fonts/{fontstack}/{range}.pbf", s["glyphs"]!!.jsonPrimitive.content)
        val t = s["sources"]!!.jsonObject["s"]!!.jsonObject["tiles"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("https://igor.example/site/app/geo/spare/{z}/{x}/{y}.mvt", "https://igor.example/site/app/geo/spare/x/{z}.mvt"), t)
        // Une source d'ailleurs est retirée : le style d'igor-geo ne fait sortir la carte que vers le site.
        assertFalse(s["sources"]!!.jsonObject.containsKey("o"))
        assertEquals("https://igor.example/site/app/geo/spare/t.json", s["sources"]!!.jsonObject["u"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        // Déjà entières sous le site : gardées.
        val deja = StylesCarte.absolu("""{"version":8,"sources":{"s":{"type":"vector","tiles":["https://igor.example/site/app/geo/spare/{z}/{x}/{y}.mvt"]}},"layers":[]}""", base)
        assertTrue(deja.contains("https://igor.example/site/app/geo/spare/{z}/{x}/{y}.mvt"))
        assertEquals(JsonObject(emptyMap()).toString(), StylesCarte.absolu("pas un style", base).let { if (it == "{}") it else "x" })
    }
}
