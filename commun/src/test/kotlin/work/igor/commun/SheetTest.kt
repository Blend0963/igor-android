package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun st(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
private inline fun <reified T : Option> List<Option>.one(label: String) = filterIsInstance<T>().single { it.label == label }

/** Croquis 53: the long press's lines, each with its value now, and the players' own sources. */
class SheetLinesTest {
    @Test fun `a warm white lamp says « chaud », its colour none, its effect none`() {
        val o = optionsFor(st("light.a", "on", """{"supported_color_modes":["color_temp","hs"],"color_mode":"color_temp","color_temp_kelvin":2700,"hs_color":[30,60],"effect_list":["Arc-en-ciel"],"effect":"none"}"""))
        assertEquals("chaud", o.one<Option.White>("Blanc").summary())
        assertEquals(2700, o.one<Option.White>("Blanc").kelvin)
        val hue = o.one<Option.Hue>("Couleur")
        // Home Assistant gives a white lamp a hue too: it is no colour chosen.
        assertNull(hue.current)
        assertEquals("aucune", hue.summary())
        assertEquals("aucun", o.one<Option.Choices>("Ambiances").summary())
    }

    @Test fun `a lamp in colour shows its colour, its white is no value, its effect by name`() {
        val o = optionsFor(st("light.a", "on", """{"supported_color_modes":["color_temp","hs"],"color_mode":"hs","hs_color":[240,100],"color_temp_kelvin":null,"effect_list":["Feu"],"effect":"Feu"}"""))
        val hue = o.one<Option.Hue>("Couleur")
        assertEquals(0xFF0000FF, hue.current)
        assertEquals(240.0, hue.hue!!, 0.01)
        assertEquals(100.0, hue.saturation!!, 0.01)
        assertNull(hue.summary())
        assertEquals("—", o.one<Option.White>("Blanc").summary())
        assertEquals("Feu", o.one<Option.Choices>("Ambiances").summary())
    }

    @Test fun `whites in words, from warm to cold`() {
        assertEquals("chaud", whiteWords(2200))
        assertEquals("chaud", whiteWords(3000))
        assertEquals("neutre", whiteWords(4000))
        assertEquals("froid", whiteWords(6500))
    }

    @Test fun `a lamp without color_mode, a kelvin says white`() {
        val o = optionsFor(st("light.a", "on", """{"supported_color_modes":["color_temp","rgb"],"color_temp_kelvin":5000,"rgb_color":[255,200,150]}"""))
        assertEquals("froid", o.one<Option.White>("Blanc").summary())
        assertNull(o.one<Option.Hue>("Couleur").current)
    }

    @Test fun `modes and sources say the chosen one, or none`() {
        val fan = optionsFor(st("fan.a", "on", """{"preset_modes":["Normal","Nuit"],"preset_mode":"Nuit"}"""))
        assertEquals("Nuit", fan.one<Option.Choices>("Mode").summary())
        assertEquals(Layout.Page, fan.one<Option.Choices>("Mode").layout)
        val clim = optionsFor(st("climate.a", "cool", """{"hvac_modes":["off","cool"]}"""))
        assertEquals("Froid", clim.one<Option.Choices>("Mode").summary())
        val tv = optionsFor(st("media_player.a", "on", """{"source_list":["HDMI 1","Netflix"]}"""))
        assertEquals("aucune", tv.one<Option.Choices>("Source").summary())
    }

    @Test fun `a fan of more than five speeds gets its own page`() {
        val o = optionsFor(st("fan.a", "on", """{"percentage":50,"percentage_step":10}"""))
        assertEquals(Layout.Page, o.one<Option.Choices>("Vitesse").layout)
        assertEquals("5", o.one<Option.Choices>("Vitesse").summary())
    }
}

class PlayerSourcesTest {
    private val projector = st("media_player.p", "on", """{"source_list":["HDMI 1","HDMI 2","Netflix","YouTube","USB"],"source":"HDMI 1"}""")
    private val spec = TileSpec("media_player.p", "Projecteur", null, sources = linkedMapOf("HDMI 1" to "Shield", "HDMI 2" to "PS5"))

    @Test fun `with sources on its tile, only those, under their names, the real name small, in big buttons`() {
        val src = optionsFor(projector, spec).one<Option.Choices>("Source")
        assertEquals(Layout.Big, src.layout)
        assertEquals(listOf("Shield", "PS5"), src.choices.map { it.label })
        assertEquals(listOf("HDMI 1", "HDMI 2"), src.choices.map { it.detail })
        assertEquals(listOf(true, false), src.choices.map { it.selected })
        val call = src.choices[1].call
        assertEquals("media_player.select_source", call.service)
        // The site is told the real name, never the name shown.
        assertEquals(JsonPrimitive("HDMI 2"), call.data["source"])
        assertEquals(JsonPrimitive("HDMI 2"), call.aim!!.attributes["source"])
    }

    @Test fun `without sources on its tile, every source, as a page`() {
        val src = optionsFor(projector, TileSpec("media_player.p", null, null)).one<Option.Choices>("Source")
        assertEquals(Layout.Page, src.layout)
        assertEquals(5, src.choices.size)
        assertEquals("HDMI 1", src.summary())
        assertEquals(5, optionsFor(projector).one<Option.Choices>("Source").choices.size)
    }

    @Test fun `the sources kept are shown even when the player lists none (off, or not said)`() {
        val bare = st("media_player.p", "on")
        assertEquals(listOf("Shield", "PS5"), optionsFor(bare, spec).one<Option.Choices>("Source").choices.map { it.label })
    }

    @Test fun `a source named as itself carries no small name`() {
        val same = spec.copy(sources = mapOf("HDMI 1" to "HDMI 1"))
        assertNull(optionsFor(projector, same).one<Option.Choices>("Source").choices.single().detail)
    }

    @Test fun `the tile says the source by its name`() {
        val playing = st("media_player.p", "on", """{"source":"HDMI 2"}""")
        assertEquals("PS5", tileLook(spec, playing).detail)
        assertEquals("HDMI 2", tileLook(TileSpec("media_player.p", null, null), playing).detail)
    }
}

class TileSourcesReadTest {
    private fun tiles(tile: String): TileSpec {
        val card = Json.parseToJsonElement("""{"type":"custom:igor-tiles-card","tiles":[$tile]}""") as JsonObject
        return (Card.of(card) as Card.Tiles).tiles.single()
    }

    @Test fun `sources read in their order`() {
        val t = tiles("""{"entity":"media_player.p","sources":{"HDMI 1":"Shield","HDMI 2":"PS5"}}""")
        assertEquals(listOf("HDMI 1" to "Shield", "HDMI 2" to "PS5"), t.sources.toList())
    }

    @Test fun `no sources, or not a dictionary, is no sources and never a crash`() {
        assertTrue(tiles("""{"entity":"media_player.p"}""").sources.isEmpty())
        assertTrue(tiles("""{"entity":"media_player.p","sources":"HDMI 1"}""").sources.isEmpty())
        assertTrue(tiles("""{"entity":"media_player.p","sources":[1,2]}""").sources.isEmpty())
        assertTrue(tiles("""{"entity":"media_player.p","sources":null}""").sources.isEmpty())
    }

    @Test fun `a value that is not text, or blank, is left out`() {
        val t = tiles("""{"entity":"media_player.p","sources":{"HDMI 1":"Shield","HDMI 2":3,"HDMI 3":{"a":1},"HDMI 4":"  ","":"Rien"}}""")
        assertEquals(listOf("HDMI 1" to "Shield"), t.sources.toList())
    }

    @Test fun `names held to 60 letters, 20 sources at most`() {
        val long = "x".repeat(100)
        val t = tiles("""{"entity":"media_player.p","sources":{"$long":"$long"}}""")
        assertEquals(60, t.sources.keys.single().length)
        assertEquals(60, t.sources.values.single().length)
        val many = (1..30).joinToString(",") { "\"S$it\":\"N$it\"" }
        val m = tiles("""{"entity":"media_player.p","sources":{$many}}""").sources
        assertEquals(20, m.size)
        assertEquals("S1", m.keys.first())
    }

    @Test fun `the tiles of the real dashboard still read, without sources`() {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        val b = Board.of(RawBoard("Admin", (o["views"] as JsonArray).toList(), emptyMap()))
        val tiles = b.views.flatMap { v -> v.columns.flatten() }.filterIsInstance<Card.Tiles>().flatMap { it.tiles }
        assertTrue(tiles.isNotEmpty())
        assertTrue(tiles.all { it.sources.isEmpty() })
    }
}
