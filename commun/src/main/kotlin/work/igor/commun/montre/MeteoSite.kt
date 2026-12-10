package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.VERSION
import work.igor.connect.contrat.Wire
import java.util.Locale
import kotlin.math.round

/**
 * La météo pour la montre (M2) : `GET /site/app/montre/meteo?lat=..&lon=..` (igor-geo, par le site). La position du
 * téléphone, si elle est connue et permise, part arrondie à 0,01° (environ 1 km) ; sans elle, le site donne celle de la
 * maison. La réponse a la forme exacte de [Meteo] (sans `v` ni `type`) ; elle est lue par le contrat, donc bornée
 * pareil (24 heures, 7 jours). Pur.
 */
object MeteoSite {
    const val CHEMIN = "${ClientMontre.BASE}/meteo"
    /** Au-delà, la réponse n'est pas lue (24 heures et 7 jours tiennent en quelques Ko). */
    const val MAX_OCTETS = 256 * 1024

    /** Arrondi à 0,01°, point décimal, toujours deux chiffres (« 45.12 », jamais « -0.00 »). */
    fun arrondi(v: Double): String {
        val r = round(v * 100) / 100
        return String.format(Locale.ROOT, "%.2f", if (r == 0.0) 0.0 else r)
    }

    /** Le chemin, avec la position seulement si elle est entière et plausible. */
    fun chemin(lat: Double?, lon: Double?): String =
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) CHEMIN
        else "$CHEMIN?lat=${arrondi(lat)}&lon=${arrondi(lon)}"

    /** La réponse du site → la [Meteo] du contrat ; null si elle est illisible ou incomplète (jamais d'exception). */
    fun lis(s: String): Meteo? {
        if (s.length > MAX_OCTETS) return null
        val o = try { Json.parseToJsonElement(s) as? JsonObject } catch (_: Exception) { null } ?: return null
        val avec = JsonObject(o + mapOf("v" to JsonPrimitive(VERSION), "type" to JsonPrimitive("meteo")))
        return Wire.decodeVersConnect(avec.toString()) as? Meteo
    }
}
