package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer

/** Les styles Lagune et Ardoise d'igor-geo (sources « mapbox:// », polices par la porte du site), vus par [StylesCarte.absolu]. */
class StylesCarteMapboxTest {
    private val base = "https://igor.example/site/app/geo/"

    /** Le style tel qu'igor-geo le rend (themes_mapbox.style) : une seule source, Mapbox Streets v8, et ses polices. */
    private fun styleIgorGeo(glyphs: String) = """{"version":8,"name":"Lagune nuit",
        "sources":{"mapbox":{"type":"vector","url":"mapbox://mapbox.mapbox-streets-v8"},
                   "ailleurs":{"type":"vector","url":"https://ailleurs.example/x.json"},
                   "tuiles":{"type":"raster","tiles":["https://ailleurs.example/{z}/{x}/{y}.png"]}},
        "glyphs":"$glyphs","layers":[]}"""

    private val porte = GeoSite("igor.example", "https://igor.example", { _, _, _ -> Answer(200, "{}") }, { null }, { _, _ -> mapOf("signe" to "oui") })

    @Test fun `avec mapbox, les sources mapbox sont gardees telles quelles, les autres retirees`() {
        val s = Json.parseToJsonElement(StylesCarte.absolu(styleIgorGeo("/site/app/geo/styles/fonts/oswald/{fontstack}/{range}.pbf"), base, mapbox = true)).jsonObject
        val sources = s["sources"]!!.jsonObject
        assertEquals("mapbox://mapbox.mapbox-streets-v8", sources["mapbox"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        assertFalse(sources.containsKey("ailleurs"))
        assertFalse(sources.containsKey("tuiles"))
    }

    @Test fun `des tuiles mapbox sont gardees aussi, une seule tuile d'ailleurs retire la source`() {
        val brut = """{"version":8,"sources":{"m":{"type":"vector","tiles":["mapbox://tiles/x/{z}/{x}/{y}.mvt"]},
            "melange":{"type":"vector","tiles":["mapbox://tiles/x/{z}/{x}/{y}.mvt","https://ailleurs.example/{z}.mvt"]}},"layers":[]}"""
        val sources = Json.parseToJsonElement(StylesCarte.absolu(brut, base, mapbox = true)).jsonObject["sources"]!!.jsonObject
        assertEquals("mapbox://tiles/x/{z}/{x}/{y}.mvt", sources["m"]!!.jsonObject["tiles"]!!.jsonArray[0].jsonPrimitive.content)
        assertFalse(sources.containsKey("melange"))
    }

    @Test fun `sans le parametre, une source mapbox reste retiree comme avant`() {
        val s = Json.parseToJsonElement(StylesCarte.absolu(styleIgorGeo("/site/app/geo/styles/fonts/oswald/{fontstack}/{range}.pbf"), base)).jsonObject
        assertTrue(s["sources"]!!.jsonObject.isEmpty())
    }

    @Test fun `les polices du style d'igor-geo deviennent l'adresse de la porte du site, et elle seule est signee`() {
        val attendu = "https://igor.example/site/app/geo/styles/fonts/oswald/{fontstack}/{range}.pbf"
        // igor-geo rend ses polices en adresse entière (le site lui donne son hôte public) ou en chemin seul.
        for (glyphs in listOf(attendu, "/site/app/geo/styles/fonts/oswald/{fontstack}/{range}.pbf")) {
            val s = Json.parseToJsonElement(StylesCarte.absolu(styleIgorGeo(glyphs), base, mapbox = true)).jsonObject
            assertEquals(attendu, s["glyphs"]!!.jsonPrimitive.content)
        }
        // Le moteur remplace la pile et la plage : l'adresse obtenue est signée par la porte ; une adresse mapbox://, jamais.
        val demandee = attendu.replace("{fontstack}", "Oswald%20Regular,Arial%20Unicode%20MS%20Regular").replace("{range}", "0-255")
        assertNotNull(porte.entetes("GET", demandee))
        assertNull(porte.entetes("GET", "mapbox://mapbox.mapbox-streets-v8"))
        assertNull(porte.entetes("GET", "https://api.mapbox.com/v4/mapbox.mapbox-streets-v8.json"))
    }

    @Test fun `avec mapbox, des polices d'un autre hote restent retirees`() {
        val s = Json.parseToJsonElement(StylesCarte.absolu(styleIgorGeo("https://ailleurs.example/fonts/{fontstack}/{range}.pbf"), base, mapbox = true)).jsonObject
        assertFalse(s.containsKey("glyphs"))
    }
}
