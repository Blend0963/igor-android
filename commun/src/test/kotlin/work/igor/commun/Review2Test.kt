package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Review2Test {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val card = SecurityCard(null, "input_boolean.alarme", "binary_sensor.intrusion", "switch.camera_privee")

    @Test fun `an alarm that does not answer is never shown disarmed`() {
        for (st in listOf("unavailable", "unknown")) {
            val look = securityLook(card, mapOf("input_boolean.alarme" to s("input_boolean.alarme", st)))
            assertEquals(AlarmLevel.Unknown, look.level)
            assertEquals("injoignable", look.word.lowercase())
        }
    }

    @Test fun `the entry delay is an alert, not a plain armed`() {
        val look = securityLook(card, mapOf("input_boolean.alarme" to s("alarm_control_panel.a", "pending")))
        assertEquals(AlarmLevel.Alert, look.level)
    }

    @Test fun `turning the camera private asks first, turning it back on does not`() {
        val on = securityLook(card, mapOf("input_boolean.alarme" to s("input_boolean.alarme", "on"), "switch.camera_privee" to s("switch.camera_privee", "off")))
        assertTrue(on.cameraConfirm)
        val back = securityLook(card, mapOf("input_boolean.alarme" to s("input_boolean.alarme", "on"), "switch.camera_privee" to s("switch.camera_privee", "on")))
        assertTrue(!back.cameraConfirm)
    }

    @Test fun `a button of Home Assistant is never pressed by a mere touch, a helper button is`() {
        assertEquals(Tap.Options, tapOf(TileSpec("button.redemarrer", null, null), s("button.redemarrer", "2026-12-02")))
        val press = optionsFor(s("button.redemarrer", "2026-12-02")).single() as Option.Actions
        assertEquals("button.press", press.actions.single().call.service)
        assertTrue(tapOf(TileSpec("input_button.x", null, null), s("input_button.x", "x")) is Tap.Call)
    }

    @Test fun `tamper is a danger again, and the security card's alarm is watched`() {
        val st = listOf(s("binary_sensor.sabotage", "on", """{"device_class":"tamper","friendly_name":"Sabotage détecteur"}""")).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Sabotage détecteur"), alertsOf(st, emptySet()))
        val b = Board("T", listOf(View("a", "A", null, listOf(listOf(card)))), emptyMap())
        assertTrue("input_boolean.alarme" in b.controlled())
    }

    @Test fun `absurd bounds on a number never crash`() {
        val n = s("input_number.x", "5", """{"min":-1e39,"max":1e39,"step":1}""")
        val slider = optionsFor(n).single() as Option.Slider
        assertTrue(slider.min.isFinite() && slider.max.isFinite())
        slider.call(Float.NaN); slider.call(Float.POSITIVE_INFINITY)
        assertNull(null)
    }
}
