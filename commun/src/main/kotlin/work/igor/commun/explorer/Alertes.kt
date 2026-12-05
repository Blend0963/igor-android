package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Un incident de la route (call/traffic : TomTom, sinon HERE) ; [trace] : la portion touchée, un point au moins. */
data class Incident(
    val id: String, val sorte: String, val libelle: String, val ferme: Boolean, val texte: String,
    val depuis: String, val vers: String, val routes: List<String>, val retardS: Int, val trace: List<PointGeo>,
)

data class Trafic(val actif: Boolean, val incidents: List<Incident>, val erreur: String?)

/** Un point d'intérêt de la base hors ligne (call/car_map_pois) ou de TomTom (call/car_pois). */
data class PointInteret(val id: String, val sorte: String, val position: PointGeo, val nom: String, val marque: String)

/** Les avertissements d'Igor sur la carte : incidents et fermetures, points d'intérêt (gps-layers-igor-warnings.js). */
object Alertes {
    /** La couleur et le pictogramme d'un incident (GPS_INCIDENT), en palette d'Igor : rouge fermé, ambre le reste. */
    fun aspect(sorte: String): Pair<String, String> = when (sorte) {
        "closed" -> PaletteExplorer.ROUGE to "road-variant"
        "accident" -> PaletteExplorer.ROUGE to "car-emergency"
        "danger" -> PaletteExplorer.AMBRE to "alert"
        "lane" -> PaletteExplorer.AMBRE to "arrow-collapse-horizontal"
        "works" -> PaletteExplorer.AMBRE to "account-hard-hat"
        "jam" -> PaletteExplorer.AMBRE to "car-multiple"
        "weather" -> PaletteExplorer.CYAN to "weather-pouring"
        "breakdown" -> PaletteExplorer.AMBRE to "car-wrench"
        else -> PaletteExplorer.AMBRE to "alert-circle-outline"
    }

    /** Sous ce zoom (vue large), aucun incident n'est dessiné. */
    const val ZOOM_INCIDENTS = 10.0
    /** À partir de ce zoom, tous les incidents ; entre les deux, seulement ceux des grands axes. */
    const val ZOOM_TOUS_INCIDENTS = 13.0
    /** Jamais plus d'incidents dessinés à la fois. */
    const val MAX_INCIDENTS = 40
    private val GRAND_AXE = Regex("^[AN] ?\\d+.*", RegexOption.IGNORE_CASE)

    /**
     * Un incident qui compte en vue large : sur une autoroute ou une nationale (« A86 », « N 13 »), un accident, ou
     * un retard d'au moins cinq minutes. Une rue fermée pour travaux n'en est pas un.
     */
    fun important(i: Incident): Boolean = i.routes.any { GRAND_AXE.matches(it.trim()) } || i.sorte == "accident" || i.retardS >= 300

    /**
     * Les incidents à dessiner à ce zoom : aucun en vue large (sous 10), ceux des grands axes jusqu'à 13, tous
     * ensuite ; [MAX_INCIDENTS] au plus, les importants d'abord. Sans zoom connu : comme de près.
     */
    fun aDessiner(incidents: List<Incident>, zoom: Double?): List<Incident> {
        val z = zoom ?: ZOOM_TOUS_INCIDENTS
        if (z < ZOOM_INCIDENTS) return emptyList()
        val vus = if (z < ZOOM_TOUS_INCIDENTS) incidents.filter(::important) else incidents
        return vus.sortedBy { if (important(it)) 0 else 1 }.take(MAX_INCIDENTS)
    }

    /** Les points d'intérêt de la carte (GPS_POI), leur nom et leur genre pour la couleur et le pictogramme. */
    val SORTES_POI: Map<String, Pair<String, String>> = mapOf(
        "fuel" to ("Stations-service" to "fuel"), "charging" to ("Bornes de recharge" to "charging_station"), "parking" to ("Parkings" to "parking"),
        "rest" to ("Aires de repos" to "picnic_site"), "toilets" to ("Toilettes" to "toilets"), "hospital" to ("Hôpitaux" to "hospital"),
        "pharmacy" to ("Pharmacies" to "pharmacy"), "atm" to ("Distributeurs" to "atm"), "restaurant" to ("Restaurants" to "restaurant"),
        "cafe" to ("Cafés" to "cafe"), "supermarket" to ("Supermarchés" to "supermarket"), "car_wash" to ("Lavages" to "car_wash"),
        "car_repair" to ("Garages" to "car_repair"), "hotel" to ("Hôtels" to "hotel"), "camping" to ("Campings" to "campsite"),
        "bakery" to ("Boulangeries" to "bakery"), "bank" to ("Banques" to "bank"), "post" to ("Postes" to "post"), "police" to ("Police" to "police"),
        "attraction" to ("Attractions" to "attraction"), "museum" to ("Musées" to "museum"), "cinema" to ("Cinémas" to "cinema"),
        "theme_park" to ("Parcs d'attractions" to "theme_park"), "zoo" to ("Zoos" to "zoo"), "beach" to ("Plages" to "beach"),
        "station" to ("Gares" to "station"), "airport" to ("Aéroports" to "airport"), "car_rental" to ("Locations de voitures" to "car_rental"),
    )

    /** Les sortes demandées par défaut : toutes sauf les radars (le site : GPS_POI_DEFAULT). */
    val SORTES_PAR_DEFAUT: String = SORTES_POI.keys.joinToString(",")

    fun genrePoi(sorte: String): Genre {
        val g = Genres.de(SORTES_POI[sorte]?.second ?: sorte)
        return if (sorte == "fuel") g.copy(famille = Famille.VOITURE, picto = "gas-station", nom = "Station-service") else g
    }

    fun trafic(e: JsonElement): Trafic {
        val o = e as? JsonObject ?: return Trafic(false, emptyList(), null)
        return Trafic(o.b("enabled"), (o["incidents"] as? JsonArray).orEmpty().mapNotNull { x ->
            val i = x as? JsonObject ?: return@mapNotNull null
            val trace = (i["line"] as? JsonArray).orEmpty().mapNotNull(::lonLat)
            if (trace.isEmpty()) return@mapNotNull null
            Incident(i.s("id").orEmpty(), i.s("kind") ?: "other", i.s("label").orEmpty(), i.b("closed"), i.s("text").orEmpty().take(120),
                i.s("from").orEmpty(), i.s("to").orEmpty(), (i["roads"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.take(4),
                (i["delay"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0, trace)
        }, o.s("error")?.takeIf { it.isNotBlank() })
    }

    fun pointsInteret(e: JsonElement): List<PointInteret> {
        val o = e as? JsonObject ?: return emptyList()
        return (o["pois"] as? JsonArray).orEmpty().mapNotNull { x ->
            val p = x as? JsonObject ?: return@mapNotNull null
            val lat = (p["lat"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val lon = (p["lon"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val sorte = p.s("kind").orEmpty()
            PointInteret(p.s("id") ?: "$sorte@$lat,$lon", sorte, PointGeo(lat, lon), p.s("name").orEmpty(), p.s("brand").orEmpty())
        }
    }

    /** Ce que l'on dit d'un incident touché : « Route fermée · A86 · de Nanterre à Rueil · +6 min ». */
    fun texte(i: Incident): String = listOf(
        i.texte.ifBlank { i.libelle }, i.routes.joinToString(" "),
        if (i.depuis.isNotBlank() || i.vers.isNotBlank()) listOf(i.depuis, i.vers).filter { it.isNotBlank() }.joinToString(" → ") else "",
        Formats.retard(i.retardS.toDouble()),
    ).filter { it.isNotBlank() }.joinToString(" · ")

    private fun lonLat(e: JsonElement): PointGeo? {
        val a = e as? JsonArray ?: return null
        if (a.size < 2) return null
        val lon = (a[0] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lat = (a[1] as? JsonPrimitive)?.doubleOrNull ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) PointGeo(lat, lon) else null
    }

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
}
