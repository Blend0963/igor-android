// Igor Connect (AGPL-3.0, voir LICENSE) : les essais de la traduction de la météo d'Igor vers Gadgetbridge.
package work.igor.connect.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.connect.contrat.JourMeteo
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Temps

class MeteoGarminTest {

    @Test
    fun `les codes WMO deviennent des codes OpenWeatherMap`() {
        val attendus = mapOf(
            0 to 800, 1 to 801, 2 to 802, 3 to 804, 45 to 741, 48 to 741,
            51 to 300, 53 to 301, 55 to 302, 56 to 511, 57 to 511,
            61 to 500, 63 to 501, 65 to 502, 66 to 511, 67 to 511,
            71 to 600, 73 to 601, 75 to 602, 77 to 600,
            80 to 520, 81 to 521, 82 to 522, 85 to 620, 86 to 622,
            95 to 211, 96 to 201, 99 to 202,
        )
        for ((wmo, owm) in attendus) assertEquals("WMO $wmo", owm, MeteoGarmin.owm(wmo))
        assertEquals(802, MeteoGarmin.owm(42)) // inconnu : « peu nuageux », sans inventer de pluie
    }

    @Test
    fun `la meteo d Igor devient un WeatherSpec`() {
        val m = Meteo(
            lieu = "Lieu-Essai",
            t = 1_796_500_000_000L,
            maintenant = Temps(1_796_500_000_000L, -2.6, 71, ventKmh = 7.2, ventDir = 45, humidite = 90),
            heures = listOf(Temps(1_796_503_600_000L, -3.0, 73)),
            jours = listOf(JourMeteo("2026-12-05", -5.0, 1.4, 71, 80), JourMeteo("2026-12-06", -1.0, 4.0, 3)),
        )
        val s = MeteoGarmin.spec(m)
        assertEquals(1_796_500_000, s.timestamp)
        assertEquals("Lieu-Essai", s.location)
        assertEquals(270, s.currentTemp) // -3 °C (arrondi), en kelvins « à la Gadgetbridge » (+273)
        assertEquals(600, s.currentConditionCode)
        assertEquals("Neige", s.currentCondition)
        assertEquals(90, s.currentHumidity)
        assertEquals(268, s.todayMinTemp)
        assertEquals(274, s.todayMaxTemp)
        assertEquals(80, s.precipProbability) // celle du jour quand l'heure n'en a pas
        assertEquals(7.2f, s.windSpeed!!, 0.001f)
        assertEquals(45, s.windDirection)
        assertNull(s.feelsLikeTemp)
        assertEquals(1, s.hourly.size)
        assertEquals(1_796_503_600, s.hourly[0].timestamp)
        assertEquals(601, s.hourly[0].conditionCode)
        assertEquals(1, s.forecasts.size) // les jours suivants (aujourd'hui est à part, comme Gadgetbridge)
        assertEquals(804, s.forecasts[0].conditionCode)
        assertNull(s.forecasts[0].precipProbability)
    }

    @Test
    fun `sans jours le minimum et le maximum viennent de la temperature actuelle`() {
        val m = Meteo("Lieu-Essai", 0L, Temps(0L, 10.0, 0))
        val s = MeteoGarmin.spec(m)
        assertEquals(283, s.todayMinTemp)
        assertEquals(283, s.todayMaxTemp)
        assertEquals("Ciel dégagé", s.currentCondition)
    }
}
