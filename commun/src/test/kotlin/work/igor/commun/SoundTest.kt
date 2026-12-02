package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTest {
    private fun card(json: String): Card = Card.of(Json.parseToJsonElement(json) as JsonObject)
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private fun states(vararg l: EntityState) = l.associateBy { it.entityId }
    private val default = SoundCard(
        "Son du salon", "input_number.volume_tele", "input_boolean.bluetooth",
        "input_button.bluetooth_appairer", "input_button.bluetooth_deconnecter", "input_text.bluetooth_appareil",
    )

    @Test fun `without anything, the defaults`() {
        assertEquals(default, card("""{"type":"custom:igor-sound-card"}"""))
    }

    @Test fun `its own entities, when of the right kind`() {
        val c = card("""{"type":"custom:igor-sound-card","title":"Son","volume":"input_number.v","bluetooth":"input_boolean.b",
            "pair":"input_button.p","disconnect":"input_button.d","device":"input_text.t"}""")
        assertEquals(SoundCard("Son", "input_number.v", "input_boolean.b", "input_button.p", "input_button.d", "input_text.t"), c)
    }

    @Test fun `a value of the wrong kind falls back to its default`() {
        val c = card("""{"type":"custom:igor-sound-card","title":"","volume":"switch.v","bluetooth":"input_boolean.B",
            "pair":"input_number.p","disconnect":3,"device":"input_text"}""")
        assertEquals(default, c)
        assertEquals(default, card("""{"type":"custom:igor-sound-card","volume":"../x","bluetooth":["input_boolean.b"],"pair":null,"device":"sensor.t"}"""))
    }

    @Test fun `its entities are watched`() {
        val o = Json.parseToJsonElement("""{"views":[{"path":"son","cards":[{"type":"custom:igor-sound-card"}]}]}""") as JsonObject
        val b = Board.of(RawBoard("T", (o["views"] as JsonArray).toList(), emptyMap()))
        assertTrue(b.entities().containsAll(listOf(default.volume, default.bluetooth, default.pair, default.disconnect, default.device)))
    }

    @Test fun `everything there, everything ready`() {
        val look = soundLook(default, states(
            s("input_number.volume_tele", "30", """{"min":0,"max":60,"step":2,"unit_of_measurement":"%"}"""),
            s("input_boolean.bluetooth", "on"),
            s("input_button.bluetooth_appairer", "unknown"),
            s("input_button.bluetooth_deconnecter", "2026-12-02T10:00:00"),
            s("input_text.bluetooth_appareil", "Casque"),
        ))
        val v = look.volume!!
        assertEquals(Presence.Ready, look.volumePresence)
        assertEquals(30f, v.value); assertEquals(0f, v.min); assertEquals(60f, v.max); assertEquals(2f, v.step)
        assertEquals("30 %", soundVolumeText(v, v.value))
        val call = v.call(41f)
        assertEquals("input_number.set_value", call.service)
        assertEquals("input_number.volume_tele", call.entityId)
        assertEquals(JsonObject(mapOf("value" to JsonPrimitive(42.0))), call.data)
        assertEquals(Presence.Ready, look.bluetoothPresence)
        assertTrue(look.bluetoothOn)
        assertEquals(ServiceCall("input_boolean.toggle", "input_boolean.bluetooth", aim = Aim("off")), look.bluetoothCall)
        // A button's state is when it was last pressed, « unknown » before: still pressable.
        assertEquals(ServiceCall("input_button.press", "input_button.bluetooth_appairer"), look.pairCall)
        assertEquals(ServiceCall("input_button.press", "input_button.bluetooth_deconnecter"), look.disconnectCall)
        assertEquals("Connecté : Casque", look.device)
    }

    @Test fun `the volume's bounds default to 0 to 100 by 1`() {
        val v = soundLook(default, states(s("input_number.volume_tele", "12.4"))).volume!!
        assertEquals(0f, v.min); assertEquals(100f, v.max); assertEquals(1f, v.step)
        assertEquals("12", soundVolumeText(v, 12.4f))
        assertEquals(JsonObject(mapOf("value" to JsonPrimitive(57.0))), v.call(56.6f).data)
    }

    @Test fun `no NaN, no infinity, no absurd bound goes out`() {
        val v = soundLook(default, states(s("input_number.volume_tele", "NaN", """{"min":-1e300,"max":1e300,"step":0}"""))).volume!!
        assertTrue(v.min >= -1e9f && v.max <= 1e9f)
        assertTrue(v.value.isFinite())
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { bad ->
            val d = (v.call(bad).data["value"] as JsonPrimitive).content.toDouble()
            assertTrue(d.isFinite())
        }
        val w = soundLook(default, states(s("input_number.volume_tele", "Infinity"))).volume!!
        assertTrue(w.value.isFinite())
    }

    @Test fun `bluetooth off is turned on`() {
        val look = soundLook(default, states(s("input_boolean.bluetooth", "off")))
        assertFalse(look.bluetoothOn)
        assertEquals(ServiceCall("input_boolean.toggle", "input_boolean.bluetooth", aim = Aim("on")), look.bluetoothCall)
    }

    @Test fun `nothing there, everything hidden, « Aucun appareil », no crash`() {
        val look = soundLook(default, emptyMap())
        assertNull(look.volume)
        assertEquals(Presence.Absent, look.volumePresence)
        assertEquals(Presence.Absent, look.bluetoothPresence)
        assertEquals(Presence.Absent, look.pairPresence)
        assertEquals(Presence.Absent, look.disconnectPresence)
        assertNull(look.bluetoothCall); assertNull(look.pairCall); assertNull(look.disconnectCall)
        assertEquals("Aucun appareil", look.device)
    }

    @Test fun `unavailable, shown greyed, no call`() {
        val look = soundLook(default, states(
            s("input_number.volume_tele", "unavailable"), s("input_boolean.bluetooth", "unavailable"),
            s("input_button.bluetooth_appairer", "unavailable"), s("input_button.bluetooth_deconnecter", "unavailable"),
            s("input_text.bluetooth_appareil", "unavailable"),
        ))
        assertNull(look.volume)
        assertEquals(Presence.Gone, look.volumePresence)
        assertEquals(Presence.Gone, look.bluetoothPresence)
        assertEquals(Presence.Gone, look.pairPresence)
        assertEquals(Presence.Gone, look.disconnectPresence)
        assertNull(look.bluetoothCall); assertNull(look.pairCall); assertNull(look.disconnectCall)
        assertEquals("Aucun appareil", look.device)
    }

    @Test fun `the device in words`() {
        assertEquals("Aucun appareil", soundDevice(null))
        assertEquals("Aucun appareil", soundDevice(s("input_text.t", "")))
        assertEquals("Aucun appareil", soundDevice(s("input_text.t", "   ")))
        assertEquals("Aucun appareil", soundDevice(s("input_text.t", "unknown")))
        assertEquals("Connecté : Enceinte JBL", soundDevice(s("input_text.t", "Enceinte JBL")))
        assertEquals("Connecté : " + "a".repeat(80), soundDevice(s("input_text.t", "a".repeat(200))))
    }
}
