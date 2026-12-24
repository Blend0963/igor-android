package work.igor.commun.explorer.guidage

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.explorer.PointGeo
import kotlin.math.roundToInt

/** Un radar (car_cameras, route_along) ; [sansVitesse] : feu rouge ou passage à niveau, pas de vitesse à tenir. */
data class Radar(val id: String, val position: PointGeo, val quoi: String, val sansVitesse: Boolean)

/** Une station au bord du trajet avec son prix du gazole (route_along). */
data class StationTrajet(val position: PointGeo, val marque: String, val gazole: Double, val aLongM: Double?)

data class LeLong(val radars: List<Radar>, val stations: List<StationTrajet>)

/** La météo d'un point du trajet (route_weather) : [danger] « rain », « snow »… et ses mots. */
data class MeteoPoint(
    val position: PointGeo, val eta: Long?, val temperature: Double?, val texte: String,
    val danger: String?, val dangerNom: String, val conseil: String, val pluieMm: Double?, val visibiliteKm: Double?, val rafalesKmh: Double?,
)

/** Une station-service, telle que l'une des trois sources la donne (car_nearby, car_fuel, car_pois). */
data class StationService(
    val id: String,
    val position: PointGeo,
    val nom: String,
    val marque: String,
    val adresse: String = "",
    val ville: String = "",
    val aireDeService: String = "",
    val detourMin: Int? = null,
    val minutes: Int? = null,
    /** Les prix au litre par carburant (« gazole », « e10 »…). */
    val prix: Map<String, Double> = emptyMap(),
    /** Les ruptures par carburant (« temporaire », « definitive »). */
    val ruptures: Map<String, String> = emptyMap(),
)

data class Parking(val nom: String, val position: PointGeo)

/** La lecture des services du guidage (route_along, route_weather, car_cameras, car_limit, car_*, here_parking). */
object LectureGuidage {
    fun leLong(e: JsonObject): LeLong? {
        if (!e.bool("ok")) return null
        return LeLong(
            e.arr("cameras").mapIndexedNotNull { i, c ->
                val o = c as? JsonObject ?: return@mapIndexedNotNull null
                val p = point(o.n("lat"), o.n("lon")) ?: return@mapIndexedNotNull null
                // Le trajet ne dit pas la sorte, mais ses mots oui : un feu rouge n'a pas de vitesse à tenir.
                val quoi = o.s("what") ?: "Radar"
                Radar("t$i", p, quoi, Regex("feu|passage", RegexOption.IGNORE_CASE).containsMatchIn(quoi))
            },
            e.arr("fuel").mapNotNull { f ->
                val o = f as? JsonObject ?: return@mapNotNull null
                val p = point(o.n("lat"), o.n("lon")) ?: return@mapNotNull null
                StationTrajet(p, o.s("brand").orEmpty(), o.n("gazole") ?: return@mapNotNull null, o.n("along_m"))
            },
        )
    }

    fun meteo(e: JsonObject): List<MeteoPoint>? {
        if (!e.bool("enabled")) return null
        return e.arr("points").mapNotNull { x ->
            val o = x as? JsonObject ?: return@mapNotNull null
            val p = point(o.n("lat"), o.n("lon")) ?: return@mapNotNull null
            val w = o["weather"] as? JsonObject ?: JsonObject(emptyMap())
            val h = o["hazard"] as? JsonObject
            MeteoPoint(p, o.n("eta")?.toLong(), w.n("temp"), w.s("text").orEmpty(), h?.s("kind"), h?.s("label").orEmpty(), h?.s("advice").orEmpty(),
                w.n("rain_mm"), w.n("visibility_km"), w.n("gust_kmh") ?: w.n("wind_kmh"))
        }
    }

    /** car_cameras : feux et passages à niveau n'ont pas de vitesse. */
    fun radars(e: JsonObject): List<Radar> = e.arr("cameras").mapIndexedNotNull { i, c ->
        val o = c as? JsonObject ?: return@mapIndexedNotNull null
        val p = point(o.n("lat"), o.n("lon")) ?: return@mapIndexedNotNull null
        val sorte = o.s("kind").orEmpty()
        Radar(o.s("id") ?: "r$i", p, o.s("what") ?: "Radar", sorte == "feux" || sorte == "niveaux")
    }

    /** car_limit a répondu (la limite peut y être inconnue) ; faux : pas de clé, TomTom occupé. */
    fun limiteRepondue(e: JsonObject): Boolean = e.bool("ok")

    /** car_limit : la limite de TomTom (km/h), ou null (sans clé, inconnue, hors bornes). */
    fun limite(e: JsonObject): Int? = e.n("limit")?.toInt()?.takeIf { it in 5..200 }

    fun stationsProches(e: JsonObject): List<StationService>? {
        if (!e.bool("ok")) return null
        return e.arr("places").mapIndexedNotNull { i, x ->
            val o = x as? JsonObject ?: return@mapIndexedNotNull null
            val p = point(o.n("lat"), o.n("lon")) ?: return@mapIndexedNotNull null
            StationService("p$i", p, o.s("name") ?: o.s("brand") ?: "Station-service", o.s("brand").orEmpty(), o.s("address").orEmpty(), o.s("city").orEmpty(),
                o.s("service_area").orEmpty(), o.n("detour_min")?.toInt(), o.n("minutes")?.toInt())
        }
    }

    fun stationsPrix(e: JsonObject): List<StationService>? {
        if (!e.bool("ok")) return null
        return e.arr("stations").mapIndexedNotNull { i, x ->
            val o = x as? JsonObject ?: return@mapIndexedNotNull null
            val p = point(o.n("lat"), o.n("lon")) ?: return@mapIndexedNotNull null
            val prix = (o["prices"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it > 0 }?.let { k to it } }?.toMap().orEmpty()
            val ruptures = (o["rupture"] as? JsonObject)?.mapNotNull { (k, v) -> texte(v)?.let { k to it } }?.toMap().orEmpty()
            StationService(o.s("id") ?: "f$i", p, o.s("brand")?.takeIf { it.isNotBlank() } ?: "Station-service", o.s("brand").orEmpty(),
                o.s("address").orEmpty(), o.s("city").orEmpty(), prix = prix, ruptures = ruptures)
        }
    }

    fun stationsTomTom(e: JsonObject): List<StationService>? {
        if (!e.bool("ok")) return null
        return e.arr("pois").mapIndexedNotNull { i, x ->
            val o = x as? JsonObject ?: return@mapIndexedNotNull null
            val p = point(o.n("lat"), o.n("lon")) ?: return@mapIndexedNotNull null
            StationService(o.s("id") ?: "t$i", p, o.s("label")?.takeIf { it.isNotBlank() } ?: "Station-service", o.s("brand").orEmpty())
        }
    }

    fun parkings(e: JsonObject): List<Parking> {
        if (!e.bool("ok")) return emptyList()
        return e.arr("parkings").mapNotNull { x ->
            val o = x as? JsonObject ?: return@mapNotNull null
            Parking(o.s("name")?.takeIf { it.isNotBlank() } ?: "Parking", point(o.n("lat"), o.n("lon")) ?: return@mapNotNull null)
        }
    }

    /** sensor.igor_prochain_depart : son état est l'heure du départ ; ses attributs, le lieu et le rendez-vous. */
    fun prochainDepart(etat: String?, attributs: JsonObject?): ProchainDepart? {
        val a = attributs ?: return null
        val partir = instant(etat) ?: return null
        val p = point(a.n("latitude"), a.n("longitude")) ?: return null
        return ProchainDepart(partir, p, a.s("summary").orEmpty(), a.s("location").orEmpty(), instant(a.s("start")), a.n("travel_min")?.roundToInt(), a.s("mode") == "pedestrian")
    }

    private fun instant(t: String?): kotlin.Long? = t?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

    fun erreur(e: JsonObject): String? = e.s("error")?.takeIf { it.isNotBlank() }

    /** Ce qu'igor-geo répond quand il n'a aucune clé d'itinéraire : {"enabled": false}, sans un mot. */
    val SANS_CLE = "Itinéraires indisponibles : " + work.igor.commun.explorer.RaisonGeo.sansCle("route")

    /**
     * Pourquoi le service route n'a pas donné d'itinéraire : son mot (« clé TomTom refusée », « TomTom injoignable »…),
     * sinon, s'il n'est pas actif, l'absence de clé ; null s'il n'y a rien à dire de plus.
     */
    fun raisonItineraire(e: JsonObject): String? {
        erreur(e)?.let { return it }
        return if (e.containsKey("enabled") && !e.bool("enabled")) SANS_CLE else null
    }

    // --- outils (les mêmes règles que Lecture : tolérant, strict sur les positions) ---
    private fun point(lat: Double?, lon: Double?): PointGeo? =
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) null else PointGeo(lat, lon)

    private fun texte(v: JsonElement): String? = (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.n(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
}
