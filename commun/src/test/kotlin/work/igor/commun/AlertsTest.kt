package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertsTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

    @Test fun `danger first, then batteries, then what no longer answers`() {
        val states = listOf(
            s("light.a", "unavailable", """{"friendly_name":"Salon"}"""),
            s("light.b", "unavailable"),
            s("sensor.p", "9", """{"device_class":"battery","friendly_name":"Pile TH"}"""),
            s("sensor.q", "80", """{"device_class":"battery"}"""),
            s("binary_sensor.f", "on", """{"device_class":"smoke","friendly_name":"Fumée"}"""),
            s("binary_sensor.m", "on", """{"device_class":"motion"}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Fumée", "Pile faible · Pile TH · 9 %", "Salon ne répond plus"), alertsOf(states, setOf("light.a")))
    }

    @Test fun `all is well`() {
        assertEquals(emptyList<String>(), alertsOf(mapOf("light.a" to s("light.a", "on")), setOf("light.a")))
    }

    @Test fun `the entities a board shows`() {
        val b = Board(
            "T",
            listOf(View("a", "A", null, listOf(listOf(
                Card.Tiles(listOf(TileSpec("light.a", null, null), TileSpec(null, "Réveil", null, alarm = true)), TileSize.Big, 2, false),
                Card.Facts(null, listOf(FactRow("n", count = listOf("light.b", "light.c")))),
                Card.Grid(2, listOf(Card.Mini("sensor.t", null, null))),
            )))),
            emptyMap(),
        )
        assertEquals(setOf("light.a", "light.b", "light.c", "sensor.t"), b.entities())
        assertEquals(setOf("light.a"), b.controlled())
    }

    @Test fun `only the house, no « problem » probe of the homelab, no train line`() {
        val states = listOf(
            s("binary_sensor.ligne_j", "on", """{"device_class":"problem","friendly_name":"J - Sannois"}"""),
            s("binary_sensor.qemu_vm_home_sante", "on", """{"device_class":"problem"}"""),
            s("binary_sensor.eau", "on", """{"device_class":"moisture","friendly_name":"Fuite sous l'évier"}"""),
            s("sensor.gateway_4g", "unavailable", """{"friendly_name":"OPNsense Gateway"}"""),
        ).associateBy { it.entityId }
        assertEquals(listOf("Alerte · Fuite sous l'évier"), alertsOf(states, emptySet()))
    }
}
