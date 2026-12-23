package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
private fun tile(id: String?, vararg more: Pair<String, String>) = TileSpec(entity = id, name = null, icon = null,
    service = more.toMap()["service"], lit = more.toMap()["lit"], tap = more.toMap()["tap"])

class TileColourTest {
    // Croquis 54, choix B : allumée, la tuile prend la couleur de sa chose ; plus jamais de tuile blanche.
    @Test fun `a lit tile takes its kind's colour, a lamp its own`() {
        val red = s("light.a", "on", """{"rgb_color":[255,0,0]}""")
        assertEquals(0xFFFF0000, tileColour(tile("light.a"), red, tileLook(tile("light.a"), red)))
        val tv = s("media_player.p", "on")
        assertEquals(0xFFB48CE0, tileColour(tile("media_player.p"), tv, tileLook(tile("media_player.p"), tv)))
        val closed = s("cover.v", "closed")
        val fermer = tile("cover.v", "service" to "cover.close_cover", "lit" to "closed")
        assertEquals(0xFF5CC28F, tileColour(fermer, closed, tileLook(fermer, closed)))
        val docked = s("vacuum.r", "docked")
        val base = tile("vacuum.r", "service" to "vacuum.return_to_base", "lit" to "docked")
        assertEquals(0xFF5CC28F, tileColour(base, docked, tileLook(base, docked)))
        val sw = s("switch.x", "on")
        assertEquals(0xFFE0A33A, tileColour(tile("switch.x"), sw, tileLook(tile("switch.x"), sw)))
        val fan = s("fan.f", "on")
        assertEquals(0xFF4FC8BD, tileColour(tile("fan.f"), fan, tileLook(tile("fan.f"), fan)))
    }

    @Test fun `an unlit tile has no colour`() {
        val off = s("light.a", "off")
        assertNull(tileColour(tile("light.a"), off, tileLook(tile("light.a"), off)))
    }
}

class TileLookTest {
    @Test fun `un lecteur en pause est gris, avec son mot, et en lecture il est allume`() {
        val t = tile("media_player.a")
        val pause = tileLook(t, s("media_player.a", "paused"))
        assertEquals(false, pause.on); assertEquals("en pause", pause.detail)
        for (e in listOf("idle", "standby", "off")) assertEquals(e, false, tileLook(t, s("media_player.a", e)).on)
        for (e in listOf("playing", "buffering", "on")) assertEquals(e, true, tileLook(t, s("media_player.a", e)).on)
    }

    @Test fun `a lamp lit in red takes its colour and says its brightness`() {
        val l = tileLook(tile("light.a"), s("light.a", "on", """{"rgb_color":[255,0,0],"brightness":128}"""))
        assertTrue(l.on)
        assertEquals(0xFFFF0000, l.color)
        assertEquals("50 %", l.detail)
    }

    @Test fun `a lamp in hue and saturation is converted`() {
        assertEquals(0xFF00FF00, tileLook(tile("light.a"), s("light.a", "on", """{"hs_color":[120,100]}""")).color)
    }

    @Test fun `a white lamp takes its warmth, an on-off lamp Igor's white`() {
        val warm = tileLook(tile("light.a"), s("light.a", "on", """{"color_temp_kelvin":2700}""")).color!!
        assertTrue((warm shr 16 and 0xFF) > (warm and 0xFF))
        assertEquals(IGOR_WHITE, tileLook(tile("light.a"), s("light.a", "on")).color)
        assertEquals("allumée", tileLook(tile("light.a"), s("light.a", "on")).detail)
    }

    @Test fun `off is plainly off, gone says so`() {
        val off = tileLook(tile("light.a"), s("light.a", "off"))
        assertTrue(!off.on)
        assertNull(off.color)
        assertEquals("éteinte", off.detail)
        val gone = tileLook(tile("light.a"), s("light.a", "unavailable"))
        assertTrue(gone.gone)
        assertEquals("indisponible", gone.detail)
        assertEquals("introuvable", tileLook(tile("light.a"), null).detail)
    }

    @Test fun `a fan, a cover, a thermostat`() {
        assertEquals("vitesse 50 % · oscille", tileLook(tile("fan.a"), s("fan.a", "on", """{"percentage":50,"oscillating":true}""")).detail)
        assertEquals("ouvert à 40 %", tileLook(tile("cover.a"), s("cover.a", "open", """{"current_position":40}""")).detail)
        val heat = tileLook(tile("climate.a"), s("climate.a", "heat", """{"hvac_action":"heating","temperature":20.5}"""))
        assertEquals("chauffe · 20,5 °", heat.detail)
        assertEquals(0xFFE88040, heat.color)
    }

    @Test fun `a tile with a service is lit in its state`() {
        val open = tile("cover.a", "service" to "cover.open_cover", "lit" to "open")
        assertTrue(tileLook(open, s("cover.a", "open")).on)
        assertTrue(!tileLook(open, s("cover.a", "closed")).on)
        assertEquals("s'ouvre…", tileLook(open, s("cover.a", "opening")).detail)
    }

    @Test fun `the tile's own words win`() {
        val t = TileSpec("input_boolean.a", null, null, text = mapOf("on" to "oui"))
        assertEquals("oui", tileLook(t, s("input_boolean.a", "on")).detail)
    }
}

class TapTest {
    @Test fun `a touch switches with the service of its kind, never homeassistant toggle`() {
        val c = (tapOf(tile("light.a"), s("light.a", "off")) as Tap.Call).call
        assertEquals("light.toggle", c.service)
        assertEquals("on", c.aim!!.state)
        assertEquals("input_boolean.toggle", (tapOf(tile("input_boolean.a"), s("input_boolean.a", "on")) as Tap.Call).call.service)
        assertEquals("off", (tapOf(tile("switch.a"), s("switch.a", "on")) as Tap.Call).call.aim!!.state)
    }

    @Test fun `a scene, a cover, a vacuum, a media player`() {
        assertEquals("scene.turn_on", (tapOf(tile("scene.a"), s("scene.a", "x")) as Tap.Call).call.service)
        assertEquals("cover.close_cover", (tapOf(tile("cover.a"), s("cover.a", "open")) as Tap.Call).call.service)
        assertEquals("vacuum.pause", (tapOf(tile("vacuum.a"), s("vacuum.a", "cleaning")) as Tap.Call).call.service)
        assertEquals("vacuum.start", (tapOf(tile("vacuum.a"), s("vacuum.a", "docked")) as Tap.Call).call.service)
        assertEquals("media_player.media_play_pause", (tapOf(tile("media_player.a"), s("media_player.a", "playing")) as Tap.Call).call.service)
    }

    @Test fun `a tile's own service, the vacuum's start_pause made start or pause`() {
        assertEquals("cover.stop_cover", (tapOf(tile("cover.a", "service" to "cover.stop_cover"), s("cover.a", "opening")) as Tap.Call).call.service)
        assertEquals("vacuum.start", (tapOf(tile("vacuum.a", "service" to "vacuum.start_pause"), s("vacuum.a", "docked")) as Tap.Call).call.service)
    }

    @Test fun `more-info, a sensor, a gone entity, the alarm clock`() {
        assertEquals(Tap.Options, tapOf(tile("media_player.a", "tap" to "more-info"), s("media_player.a", "on")))
        assertEquals(Tap.Options, tapOf(tile("sensor.a"), s("sensor.a", "21")))
        assertEquals(Tap.Nothing, tapOf(tile("light.a"), s("light.a", "unavailable")))
        assertEquals(Tap.Nothing, tapOf(tile("light.a"), null))
        assertEquals(Tap.Site, tapOf(TileSpec(null, "Réveil", null, alarm = true), null))
    }

    @Test fun `the lock and the alarm are never switched by a touch`() {
        assertEquals(Tap.Options, tapOf(tile("lock.a"), s("lock.a", "locked")))
        assertEquals(Tap.Options, tapOf(tile("alarm_control_panel.a"), s("alarm_control_panel.a", "armed_away")))
    }
}

class OptionsTest {
    private inline fun <reified T : Option> List<Option>.one(label: String) = filterIsInstance<T>().single { it.label == label }

    @Test fun `an RGB lamp, brightness, white, colour, effect`() {
        val o = optionsFor(s("light.a", "on", """{"supported_color_modes":["color_temp","hs"],"brightness":255,"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500,"effect_list":["Arc-en-ciel","Feu"]}"""))
        val b = o.one<Option.Slider>("Luminosité")
        assertEquals(100f, b.value)
        val c = b.call(30f)
        assertEquals("light.turn_on", c.service)
        assertEquals(JsonPrimitive(30), c.data["brightness_pct"])
        assertEquals(JsonPrimitive(77), c.aim!!.attributes["brightness"])
        val white = o.one<Option.White>("Blanc")
        assertEquals(2200, white.min); assertEquals(6500, white.max)
        assertEquals(JsonPrimitive(2700), white.call(2700).data["color_temp_kelvin"])
        assertEquals(JsonPrimitive(6500), white.call(9000).data["color_temp_kelvin"])
        val hue = o.one<Option.Hue>("Couleur")
        val red = hue.call(0.4, 100.0)
        assertEquals("light.turn_on", red.service)
        assertEquals(JsonArray(listOf(JsonPrimitive(0), JsonPrimitive(100))), red.data["hs_color"])
        assertEquals(listOf("Arc-en-ciel", "Feu"), o.one<Option.Choices>("Ambiances").choices.map { it.label })
        assertEquals("light.turn_on", o.one<Option.Choices>("Ambiances").choices[1].call.service)
        assertEquals(Layout.Page, o.one<Option.Choices>("Ambiances").layout)
        // In this order on the sheet, as in croquis 53: white, colour, effect.
        assertEquals(listOf("Allumée", "Luminosité", "Blanc", "Couleur", "Ambiances"), o.map { it.label })
    }

    @Test fun `a white-only lamp has a white, no colour`() {
        val o = optionsFor(s("light.a", "on", """{"supported_color_modes":["color_temp"],"brightness":10}"""))
        assertTrue(o.any { it.label == "Blanc" })
        assertTrue(o.none { it.label == "Couleur" })
    }

    @Test fun `an on-off lamp only switches`() {
        val o = optionsFor(s("light.a", "off", """{"supported_color_modes":["onoff"]}"""))
        assertEquals(listOf("Allumée"), o.map { it.label })
        assertEquals("light.turn_on", (o[0] as Option.Toggle).call.service)
    }

    @Test fun `a fan with four speeds, presets and oscillation`() {
        val o = optionsFor(s("fan.a", "on", """{"percentage":50,"percentage_step":25,"preset_modes":["auto","nuit"],"preset_mode":"auto","oscillating":false}"""))
        val speeds = o.one<Option.Choices>("Vitesse")
        assertEquals(listOf("1", "2", "3", "4"), speeds.choices.map { it.label })
        assertEquals(listOf(false, true, false, false), speeds.choices.map { it.selected })
        assertEquals(Layout.Inline, speeds.layout)
        assertEquals(JsonPrimitive(75), speeds.choices[2].call.data["percentage"])
        assertEquals("fan.set_percentage", speeds.choices[2].call.service)
        assertEquals("fan.set_preset_mode", o.one<Option.Choices>("Mode").choices[1].call.service)
        val osc = o.one<Option.Toggle>("Oscillation")
        assertEquals(JsonPrimitive(true), osc.call.data["oscillating"])
    }

    @Test fun `a cover without position has its three buttons, no slider`() {
        val o = optionsFor(s("cover.a", "closed"))
        assertTrue(o.none { it is Option.Slider })
        assertEquals(listOf("cover.open_cover", "cover.stop_cover", "cover.close_cover"), (o[0] as Option.Actions).actions.map { it.call.service })
        val p = optionsFor(s("cover.a", "open", """{"current_position":40}""")).one<Option.Slider>("Position")
        assertEquals("cover.set_cover_position", p.call(60f).service)
        assertEquals(JsonPrimitive(60), p.call(60f).data["position"])
    }

    @Test fun `a thermostat, set point by its step and bounds, modes`() {
        val o = optionsFor(s("climate.a", "heat", """{"temperature":20,"min_temp":7,"max_temp":30,"target_temp_step":0.5,"hvac_modes":["off","heat","auto"]}"""))
        val t = o.one<Option.Slider>("Consigne")
        assertEquals(7f, t.min); assertEquals(30f, t.max); assertEquals(0.5f, t.step)
        assertEquals(JsonPrimitive(21.5), t.call(21.5f).data["temperature"])
        val m = o.one<Option.Choices>("Mode")
        assertEquals(listOf("Arrêt", "Chauffe", "Auto"), m.choices.map { it.label })
        assertEquals(true, m.choices[1].selected)
    }

    @Test fun `a speaker and a vacuum`() {
        val sp = optionsFor(s("media_player.a", "playing", """{"volume_level":0.3,"source_list":["TV","Radio"],"source":"TV"}"""))
        assertEquals(30f, sp.one<Option.Slider>("Volume").value)
        assertEquals(JsonPrimitive(0.5), sp.one<Option.Slider>("Volume").call(50f).data["volume_level"])
        assertEquals("media_player.select_source", sp.one<Option.Choices>("Source").choices[1].call.service)
        val v = optionsFor(s("vacuum.a", "docked"))
        assertEquals(listOf("vacuum.start", "vacuum.pause", "vacuum.return_to_base", "vacuum.locate"), (v[0] as Option.Actions).actions.map { it.call.service })
    }

    @Test fun `a vacuum offers its cleaning mode, from its select of the same name`() {
        val mode = s("select.robot_cleaning_mode", "sweeping", """{"options":["sweeping","mopping","sweeping_and_mopping","custom_x"]}""")
        val v = optionsFor(s("vacuum.robot", "docked"), others = mapOf(mode.entityId to mode)::get)
        val m = v.one<Option.Choices>("Nettoyage")
        assertEquals(Layout.Inline, m.layout)
        assertEquals(listOf("Balayage", "Serpillère", "Les deux", "custom_x"), m.choices.map { it.label })
        assertEquals(listOf(true, false, false, false), m.choices.map { it.selected })
        val both = m.choices[2].call
        assertEquals("select.select_option", both.service)
        assertEquals("select.robot_cleaning_mode", both.entityId)
        assertEquals(JsonPrimitive("sweeping_and_mopping"), both.data["option"])
        assertEquals("sweeping_and_mopping", both.aim?.state)
    }

    @Test fun `no cleaning mode without its select, or when it is gone`() {
        assertTrue(optionsFor(s("vacuum.robot", "docked")).none { it.label == "Nettoyage" })
        val gone = s("select.robot_cleaning_mode", "unavailable", """{"options":["sweeping"]}""")
        assertTrue(optionsFor(s("vacuum.robot", "docked"), others = mapOf(gone.entityId to gone)::get).none { it.label == "Nettoyage" })
        val other = s("select.autre_cleaning_mode", "sweeping", """{"options":["sweeping"]}""")
        assertTrue(optionsFor(s("vacuum.robot", "docked"), others = mapOf(other.entityId to other)::get).none { it.label == "Nettoyage" })
    }

    @Test fun `the lock and the alarm offer nothing here`() {
        assertTrue(optionsFor(s("lock.a", "locked")).isEmpty())
        assertTrue(optionsFor(s("alarm_control_panel.a", "armed_away")).isEmpty())
        assertTrue(optionsFor(s("light.a", "unavailable")).isEmpty())
    }

    @Test fun `a list too long is cut, a value out of bounds is held in`() {
        val effects = (1..200).joinToString(",") { "\"e$it\"" }
        assertEquals(40, optionsFor(s("light.a", "on", """{"supported_color_modes":["hs"],"effect_list":[$effects]}""")).one<Option.Choices>("Ambiances").choices.size)
        val b = optionsFor(s("light.a", "on", """{"supported_color_modes":["hs"],"brightness":255}""")).one<Option.Slider>("Luminosité")
        assertEquals(JsonPrimitive(100), b.call(400f).data["brightness_pct"])
    }
}

class FillTest {
    @Test fun `the tablet and the car radio fill their screen, the phone keeps its reading width`() {
        assertTrue(DeviceRules.fillsScreen("tablette"))
        assertTrue(DeviceRules.fillsScreen("autoradio"))
        assertTrue(!DeviceRules.fillsScreen("telephone") && !DeviceRules.fillsScreen(null))
    }

    @Test fun `the tiles share the whole screen in near-square boxes`() {
        assertEquals(5, fillColumns(20, 1280f, 800f))   // la tablette : 5 × 4
        assertEquals(5, fillColumns(20, 1024f, 600f))   // l'autoradio
        assertEquals(3, fillColumns(6, 1024f, 600f))    // 3 × 2
        assertEquals(1, fillColumns(1, 1024f, 600f))
        assertEquals(3, fillColumns(20, 600f, 1000f))   // debout : 3 × 7
    }
}
