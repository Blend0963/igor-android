// Igor Connect (AGPL-3.0, voir LICENSE) : la météo en messages FIT pour la montre (GFDI 5011 puis 5012).
// Réécrit en Kotlin depuis Gadgetbridge (commit 87c7c32) : GarminSupport.encodeWeather (le même découpage : l'actuel,
// 12 heures, aujourd'hui puis 4 jours), les aides du Builder manuel de fit/messages/FitWeatherConditions.java (bornes
// et unités) et FieldDefinitionWeatherStatus.openWeatherCodeToFitWeatherStatus (codes OpenWeatherMap → condition
// FIT). Le module connect-fit n'a que la classe générée FitWeatherConditions : ces aides sont donc ici.
package work.igor.connect.montre

import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitLocalMessageBuilder
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.WeatherReport
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.WeatherStatus
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitWeatherConditions
import java.time.Instant
import java.time.ZoneId

object MeteoFit {
    private const val HEURES = 12
    private const val JOURS_SUIVANTS = 4

    fun encoder(meteo: WeatherSpec, zone: ZoneId = ZoneId.systemDefault()): FitLocalMessageBuilder {
        val message = FitLocalMessageBuilder()

        val actuel = FitWeatherConditions.Builder()
        actuel.setWeatherReport(WeatherReport.current)
        actuel.setTimestamp(meteo.timestamp.toLong())
        actuel.setObservedAtTime(meteo.timestamp.toLong())
        actuel.setTemperature(celsius(meteo.currentTemp))
        actuel.setLowTemperature(celsius(meteo.todayMinTemp))
        actuel.setHighTemperature(celsius(meteo.todayMaxTemp))
        actuel.setCondition(condition(meteo.currentConditionCode))
        actuel.setWindDirection(direction(meteo.windDirection))
        actuel.setPrecipitationProbability(pourcent(meteo.precipProbability))
        actuel.setWindSpeed(vitesse(meteo.windSpeed))
        actuel.setTemperatureFeelsLike(meteo.feelsLikeTemp?.let { celsius(it) })
        actuel.setRelativeHumidity(pourcent(meteo.currentHumidity))
        actuel.setLocation(meteo.location)
        message.addRecordData(actuel.build(message.nextAvailableLocalMessageType))

        val typeHoraire = message.nextAvailableLocalMessageType
        for (h in meteo.hourly.take(HEURES)) {
            val b = FitWeatherConditions.Builder()
            b.setWeatherReport(WeatherReport.hourly_forecast)
            b.setTimestamp(h.timestamp.toLong())
            b.setTemperature(celsius(h.temp))
            b.setCondition(condition(h.conditionCode))
            b.setWindDirection(direction(h.windDirection))
            b.setWindSpeed(vitesse(h.windSpeed))
            b.setPrecipitationProbability(pourcent(h.precipProbability))
            b.setTemperatureFeelsLike(celsius(h.temp)) // comme Gadgetbridge : pas de ressentie heure par heure
            b.setRelativeHumidity(pourcent(h.humidity))
            message.addRecordData(b.build(typeHoraire))
        }

        // Comme Gadgetbridge : aujourd'hui et les jours suivants partagent un type, donc les mêmes champs.
        val typeQuotidien = message.nextAvailableLocalMessageType
        val jours = listOf(meteo.todayAsDaily()) + meteo.forecasts.take(JOURS_SUIVANTS)
        jours.forEachIndexed { i, d ->
            val b = FitWeatherConditions.Builder()
            b.setWeatherReport(WeatherReport.daily_forecast)
            b.setTimestamp(meteo.timestamp.toLong())
            b.setLowTemperature(celsius(d.minTemp))
            b.setHighTemperature(celsius(d.maxTemp))
            b.setCondition(condition(d.conditionCode))
            b.setPrecipitationProbability(pourcent(d.precipProbability))
            b.setDayOfWeek(Instant.ofEpochSecond(meteo.timestamp.toLong() + i * 86_400L).atZone(zone).dayOfWeek)
            b.setRelativeHumidity(pourcent(d.humidity))
            b.setWindSpeed(vitesse(d.windSpeed))
            b.setWindDirection(direction(d.windDirection))
            message.addRecordData(b.build(typeQuotidien))
        }
        return message
    }

    /** #4313 de Gadgetbridge : la conversion « fausse » voulue (kelvins entiers − 273). */
    private fun celsius(kelvins: Int): Int? = if (kelvins > 0) kelvins - 273 else null

    private fun direction(degres: Int?): Int? = degres?.takeIf { it >= 0 }?.rem(360)

    private fun pourcent(p: Int?): Int? = p?.takeIf { it >= 0 }?.coerceAtMost(100)

    /** km/h → m/s, borné comme Gadgetbridge (le champ FIT s'arrête à 65,53 m/s). */
    private fun vitesse(kmh: Float?): Float? = kmh?.takeIf { it >= 0f }?.let { minOf(it / 3.6f, 65.53f) }

    /** FieldDefinitionWeatherStatus.openWeatherCodeToFitWeatherStatus, par codes au lieu de l'énumération OwmCondition. */
    fun condition(owm: Int): WeatherStatus? = when (owm) {
        200, 201, 202, 210, 211, 212, 230, 231, 232 -> WeatherStatus.THUNDERSTORMS
        221 -> WeatherStatus.SCATTERED_THUNDERSTORMS
        300, 310, 313 -> WeatherStatus.LIGHT_RAIN
        301 -> WeatherStatus.LIGHT_RAIN
        302, 312, 314 -> WeatherStatus.HEAVY_RAIN
        311 -> WeatherStatus.RAIN
        321 -> WeatherStatus.SCATTERED_SHOWERS
        500, 520, 521 -> WeatherStatus.LIGHT_RAIN
        501, 531 -> WeatherStatus.RAIN
        502, 503, 504, 522 -> WeatherStatus.HEAVY_RAIN
        511 -> WeatherStatus.UNKNOWN_PRECIPITATION
        600 -> WeatherStatus.LIGHT_SNOW
        601, 620, 621 -> WeatherStatus.SNOW
        602, 622 -> WeatherStatus.HEAVY_SNOW
        611, 612, 613 -> WeatherStatus.WINTRY_MIX
        615 -> WeatherStatus.LIGHT_RAIN_SNOW
        616 -> WeatherStatus.HEAVY_RAIN_SNOW
        701, 711, 721, 731, 751, 761, 762 -> WeatherStatus.HAZY
        741 -> WeatherStatus.FOG
        771, 781, 905 -> WeatherStatus.WINDY
        800 -> WeatherStatus.CLEAR
        801, 802 -> WeatherStatus.PARTLY_CLOUDY
        803 -> WeatherStatus.MOSTLY_CLOUDY
        804 -> WeatherStatus.CLOUDY
        900, 901, 902, 962 -> WeatherStatus.THUNDERSTORMS
        906 -> WeatherStatus.HAIL
        else -> null
    }
}
