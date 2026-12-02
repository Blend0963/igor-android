package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class DashboardTest {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val evening = LocalDateTime.of(2026, 12, 2, 19, 4)

    private val house = listOf(
        s("light.10_45_30_3", "on", """{"friendly_name":"Salon","brightness":77}"""),
        s("light.10_45_30_4", "off", """{"friendly_name":"Cuisine"}"""),
        s("light.10_45_30_2", "unavailable", """{"friendly_name":"Couloir"}"""),
        s("cover.volet_salon", "open", """{"friendly_name":"Rideau","current_position":100}"""),
        s("fan.circulateur", "off", """{"friendly_name":"Ventilateur"}"""),
        s("light.browser_mod_x", "on", """{"friendly_name":"Navigateur"}"""),
        s("sensor.thermometre_temperature", "21.4", """{"friendly_name":"Dedans","device_class":"temperature","unit_of_measurement":"°C"}"""),
        s("weather.maison", "cloudy", """{"friendly_name":"Ville","temperature":6.2}"""),
        s("sensor.puissance", "450", """{"device_class":"power","unit_of_measurement":"W"}"""),
        s("media_player.salon", "playing", """{"friendly_name":"Enceinte"}"""),
    )

    @Test fun `the tiles are what can be switched, by name, without the browser's own lights`() {
        val d = Dashboard.of(house, evening)
        assertEquals(listOf("Couloir", "Cuisine", "Rideau", "Salon", "Ventilateur"), d.tiles.map { it.name })
        assertEquals(listOf(false, false, true, true, false), d.tiles.map { it.on })
        assertEquals("allumé · 30 %", d.tiles.first { it.name == "Salon" }.detail)
        assertEquals("ouvert", d.tiles.first { it.name == "Rideau" }.detail)
        assertEquals("injoignable", d.tiles.first { it.name == "Couloir" }.detail)
        assertEquals(false, d.tiles.first { it.name == "Couloir" }.enabled)
    }

    @Test fun `each tile knows its own action`() {
        val d = Dashboard.of(house, evening)
        assertEquals("light.toggle", d.tiles.first { it.name == "Salon" }.service)
        assertEquals("cover.close_cover", d.tiles.first { it.name == "Rideau" }.service)
        assertEquals("cover.open_cover", Dashboard.of(listOf(s("cover.r", "closed")), evening).tiles[0].service)
        assertEquals("fan.toggle", d.tiles.first { it.name == "Ventilateur" }.service)
    }

    @Test fun `the greeting follows the hour, the summary says only what is measured`() {
        val d = Dashboard.of(house, evening)
        assertEquals("Bonsoir.", d.greeting)
        assertEquals("Bonjour.", Dashboard.of(house, evening.withHour(9)).greeting)
        assertEquals("Bonne nuit.", Dashboard.of(house, evening.withHour(1)).greeting)
        assertEquals("1 lampe allumée.", d.status)
        assertEquals("Tout est éteint.", Dashboard.of(listOf(s("light.a", "off")), evening).status)
        assertEquals("21,4°", d.inside)
        assertEquals("Dedans · 6° dehors", d.insideDetail)
        assertEquals("mercredi 2 décembre · 19:04", d.date)
    }

    @Test fun `an empty or unknown house still draws`() {
        val d = Dashboard.of(emptyList(), evening)
        assertEquals(emptyList<Tile>(), d.tiles)
        assertEquals(null, d.inside)
        assertEquals("Tout est éteint.", d.status)
    }
}
