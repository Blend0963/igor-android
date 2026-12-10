// Igor Connect (AGPL-3.0, voir LICENSE) : la météo d'Igor (contrat, codes WMO d'Open-Meteo) traduite dans la langue
// du code repris de Gadgetbridge (WeatherSpec, codes OpenWeatherMap, températures en kelvins entiers).
package work.igor.connect.montre

import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import nodomain.freeyourgadget.gadgetbridge.model.weather.WeatherMapper
import work.igor.connect.contrat.Meteo
import kotlin.math.roundToInt

object MeteoGarmin {
    /**
     * Code météo de l'OMM (WMO 4677, celui d'Open-Meteo) → code OpenWeatherMap, que Gadgetbridge traduit ensuite en
     * icône Garmin (WeatherInterceptor.mapToGarminCondition) et en condition FIT (MeteoFit). Un code inconnu devient
     * « peu nuageux » : ni pluie ni orage inventés.
     */
    fun owm(wmo: Int): Int = when (wmo) {
        0 -> 800 // ciel dégagé
        1 -> 801 // peu nuageux
        2 -> 802 // partiellement nuageux
        3 -> 804 // couvert
        45, 48 -> 741 // brouillard (givrant)
        51 -> 300 // bruine légère
        53 -> 301
        55 -> 302
        56, 57 -> 511 // bruine verglaçante
        61 -> 500 // pluie faible
        63 -> 501
        65 -> 502
        66, 67 -> 511 // pluie verglaçante
        71 -> 600 // neige faible
        73 -> 601
        75 -> 602
        77 -> 600 // grains de neige
        80 -> 520 // averses
        81 -> 521
        82 -> 522
        85 -> 620 // averses de neige
        86 -> 622
        95 -> 211 // orage
        96 -> 201 // orage avec grêle (faible)
        99 -> 202
        else -> 802
    }

    /** °C → les kelvins entiers de Gadgetbridge : °C arrondi + 273 (WeatherInterceptor et l'encodage FIT font −273). */
    fun kelvins(celsius: Double): Int = celsius.roundToInt() + 273

    /** La Meteo d'Igor → WeatherSpec. Aujourd'hui : le premier jour ; les suivants vont dans [WeatherSpec.forecasts]. */
    fun spec(m: Meteo): WeatherSpec {
        val s = WeatherSpec()
        val ici = m.maintenant
        val aujourdhui = m.jours.firstOrNull()
        s.timestamp = (ici.t / 1000).toInt()
        s.location = m.lieu
        s.currentTemp = kelvins(ici.temp)
        s.currentConditionCode = owm(ici.code)
        s.currentCondition = WeatherMapper.getConditionString(s.currentConditionCode)
        s.currentHumidity = ici.humidite?.coerceIn(0, 100)
        s.todayMinTemp = kelvins(aujourdhui?.min ?: ici.temp)
        s.todayMaxTemp = kelvins(aujourdhui?.max ?: ici.temp)
        s.windSpeed = ici.ventKmh?.toFloat()?.coerceAtLeast(0f)
        s.windDirection = ici.ventDir
        s.precipProbability = (ici.pluieProba ?: aujourdhui?.pluieProba)?.coerceIn(0, 100)
        s.feelsLikeTemp = ici.ressentie?.let { kelvins(it) }
        s.hourly = m.heures.take(Meteo.HEURES_MAX).map { h ->
            WeatherSpec.Hourly().apply {
                timestamp = (h.t / 1000).toInt()
                temp = kelvins(h.temp)
                conditionCode = owm(h.code)
                humidity = h.humidite?.coerceIn(0, 100)
                windSpeed = h.ventKmh?.toFloat()?.coerceAtLeast(0f)
                windDirection = h.ventDir
                precipProbability = h.pluieProba?.coerceIn(0, 100)
            }
        }
        s.forecasts = m.jours.drop(1).take(Meteo.JOURS_MAX).map { j ->
            WeatherSpec.Daily().apply {
                minTemp = kelvins(j.min)
                maxTemp = kelvins(j.max)
                conditionCode = owm(j.code)
                precipProbability = j.pluieProba?.coerceIn(0, 100)
            }
        }
        return s
    }
}
