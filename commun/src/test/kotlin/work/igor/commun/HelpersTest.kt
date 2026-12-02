package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The helpers the sound service uses (volume of the TV, Bluetooth buttons, the connected device). */
class HelpersTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val volume = s("input_number.volume_tele", "40.0", """{"min":0,"max":100,"step":1,"unit_of_measurement":"%","friendly_name":"Volume télé"}""")

    @Test fun `a number says its value, and its options are a slider within its bounds`() {
        assertEquals("40 %", tileLook(TileSpec(volume.entityId, null, null), volume).detail)
        assertEquals(Tap.Options, tapOf(TileSpec(volume.entityId, null, null), volume))
        val slider = optionsFor(volume).single() as Option.Slider
        assertEquals(40f, slider.value); assertEquals(0f, slider.min); assertEquals(100f, slider.max); assertEquals(1f, slider.step)
        val call = slider.call(150f)
        assertEquals("input_number.set_value", call.service)
        assertEquals(JsonPrimitive(100.0), call.data["value"])
        assertEquals("100.0", call.aim!!.state)
    }

    @Test fun `a helper button is pressed by a touch`() {
        val b = s("input_button.bluetooth_appairer", "2026-12-02T20:00:00+00:00")
        val call = (tapOf(TileSpec(b.entityId, "Appairer", null), b) as Tap.Call).call
        assertEquals("input_button.press", call.service)
        assertEquals("", tileLook(TileSpec(b.entityId, null, null), b).detail)
    }

    @Test fun `a text shows what it says`() {
        val t = s("input_text.bluetooth_appareil", "Casque Bose")
        assertEquals("Casque Bose", tileLook(TileSpec(t.entityId, null, null), t).detail)
        assertTrue(optionsFor(t).isEmpty())
    }
}
