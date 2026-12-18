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
    // --- la palette du croquis 59 ---
    @Test fun `the croquis 59 colours, night and day`() {
        assertEquals("#181715", PaletteExplorer.NUIT.sol); assertEquals("#E9E4DA", PaletteExplorer.JOUR.sol)
        assertEquals("#6B5530", PaletteExplorer.NUIT.autoroute); assertEquals("#EAC27A", PaletteExplorer.JOUR.autoroute)
        assertEquals("#17242B", PaletteExplorer.NUIT.eau); assertEquals("#B9CDD4", PaletteExplorer.JOUR.eau)
        assertEquals("#302D29", PaletteExplorer.NUIT.batimentHaut); assertEquals("#E6E0D6", PaletteExplorer.JOUR.batimentHaut)
        assertEquals("#6CC4F5", PaletteExplorer.NUIT.itineraire); assertEquals("#2F8FD0", PaletteExplorer.JOUR.itineraire)
        assertEquals("#E0372F", PaletteExplorer.TRACE); assertEquals("#E2A94A", PaletteExplorer.ALERTE); assertEquals("#5CC28F", PaletteExplorer.BON)
        assertEquals("#6B665E", PaletteExplorer.AUTRES_ITINERAIRES)
        assertEquals("#1B1A18", PaletteExplorer.CARTE)
    }

    @Test fun `every colour is plain hex`() {
        val hex = Regex("^#[0-9A-F]{6}$")
        for (p in listOf(PaletteExplorer.NUIT, PaletteExplorer.JOUR)) for (c in p.toutes()) assertTrue(c, hex.matches(c))
        for (c in PaletteExplorer.application()) assertTrue(c, hex.matches(c))
    }

    @Test fun `Mapbox Standard by the light - faded by day and dawn, default at dusk and night, never Mapbox's place labels`() {
        assertEquals(mapOf("lightPreset" to "day", "theme" to "faded", "showPointOfInterestLabels" to false, "showTransitLabels" to false),
            PaletteExplorer.configStandard(Eclairage.JOUR).toMap())
        assertEquals(mapOf("lightPreset" to "dawn", "theme" to "faded", "showPointOfInterestLabels" to false, "showTransitLabels" to false),
            PaletteExplorer.configStandard(Eclairage.AUBE).toMap())
        assertEquals(mapOf("lightPreset" to "dusk", "theme" to "default", "showPointOfInterestLabels" to false, "showTransitLabels" to false),
            PaletteExplorer.configStandard(Eclairage.CREPUSCULE).toMap())
        assertEquals(mapOf("lightPreset" to "night", "theme" to "default", "showPointOfInterestLabels" to false, "showTransitLabels" to false),
            PaletteExplorer.configStandard(Eclairage.NUIT).toMap())
        // Pas encore résolu : la nuit, par prudence (le moteur ne reçoit jamais AUTO).
        assertEquals("night", PaletteExplorer.configStandard(Eclairage.AUTO).toMap()["lightPreset"])
        // Aucune couleur d'Igor posée sur Mapbox.
        for (e in Eclairage.entries) assertTrue(PaletteExplorer.configStandard(e).none { it.first.startsWith("color") })
        assertEquals(PaletteExplorer.NUIT, PaletteExplorer.sol(Eclairage.CREPUSCULE))
        assertEquals(PaletteExplorer.JOUR, PaletteExplorer.sol(Eclairage.AUBE))
    }

    @Test fun `Igor noir for the remote screen - the original all-black theme, monochrome at night with Igor's night colours`() {
        val c = PaletteExplorer.configNoire().toMap()
        assertEquals("night", c["lightPreset"]); assertEquals("monochrome", c["theme"])
        assertEquals(false, c["showPointOfInterestLabels"]); assertEquals(false, c["showTransitLabels"])
        assertEquals("#181715", c["colorLand"]); assertEquals("#17242B", c["colorWater"]); assertEquals("#1A2620", c["colorGreenspace"])
        assertEquals("#2B2925", c["colorRoads"]); assertEquals("#3E3831", c["colorTrunks"]); assertEquals("#6B5530", c["colorMotorways"])
        assertEquals("#302D29", c["colorBuildings"]); assertEquals("#8D867B", c["colorPlaceLabels"]); assertEquals("#8D867B", c["colorRoadLabels"])
    }

    // --- les formats ---
    @Test fun `the Mapbox styles - Standard, or Standard Satellite when the satellite view is on, the same Standard as the Sport map`() {
        assertEquals("mapbox://styles/mapbox/standard", StylesCarte.MAPBOX_STANDARD)
        assertEquals("mapbox://styles/mapbox/standard-satellite", StylesCarte.MAPBOX_SATELLITE)
        assertEquals(StylesCarte.MAPBOX_STANDARD, StylesCarte.mapbox(satellite = false))
        assertEquals(StylesCarte.MAPBOX_SATELLITE, StylesCarte.mapbox(satellite = true))
        assertEquals(StylesCarte.MAPBOX_STANDARD, work.igor.commun.sport.FondSport.Standard.style)
    }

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
