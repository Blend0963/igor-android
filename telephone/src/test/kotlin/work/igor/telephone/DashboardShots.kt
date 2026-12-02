package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Dashboard
import work.igor.commun.EntityState
import java.time.LocalDateTime

class DashboardShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    private fun s(id: String, state: String, attrs: String) = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val house = listOf(
        s("light.a", "on", """{"friendly_name":"Salon","brightness":77}"""),
        s("light.b", "off", """{"friendly_name":"Cuisine"}"""),
        s("light.c", "off", """{"friendly_name":"Couloir"}"""),
        s("cover.r", "closed", """{"friendly_name":"Rideau"}"""),
        s("fan.v", "unavailable", """{"friendly_name":"Ventilateur"}"""),
        s("sensor.t", "21.4", """{"friendly_name":"Dedans","device_class":"temperature"}"""),
        s("weather.w", "cloudy", """{"temperature":6.2}"""),
    )

    @Test fun maison() = paparazzi.snapshot { DashboardView(Dashboard.of(house, LocalDateTime.of(2026, 12, 2, 19, 4)), null, {}, {}) }
    @Test fun sansReseau() = paparazzi.snapshot { DashboardView(Dashboard.of(house, LocalDateTime.of(2026, 12, 2, 19, 4)), "Le site ne répond pas.", {}, {}) }
}
