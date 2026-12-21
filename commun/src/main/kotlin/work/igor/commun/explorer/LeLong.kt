package work.igor.commun.explorer

// Croquis 157 (conception `architecture/2026-12-21-le-long-du-trajet.md`) : « Sur le trajet », les lieux devant soi,
// le long de la route suivie. Un seul service d'igor-geo, `route_le_long` (POST /geo/call/route_le_long, niveau
// « carte »), qui cherche d'abord dans l'Overpass de la maison, puis les serveurs publics, puis TomTom en dernier
// recours, et dit pour chaque lieu le détour, l'aire d'autoroute, l'ouverture à l'heure de passage et les prix.
// Rien d'Android ici.

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import work.igor.commun.guidage.Simplification
import work.igor.commun.guidage.TrameGuidageWire
import kotlin.math.abs
import kotlin.math.roundToLong

/** Les genres d'igor-geo (liste fermée, `le_long.GENRES`), avec leur nom pour l'écran. */
enum class GenreLeLong(val cle: String, val libelle: String, val un: String) {
    CARBURANT("carburant", "Carburant", "Station"),
    BORNES("bornes", "Bornes", "Borne de recharge"),
    AIRES("aires", "Aires", "Aire"),
    BOULANGERIES("boulangeries", "Boulangeries", "Boulangerie"),
    TOILETTES("toilettes", "Toilettes", "Toilettes"),
    RESTOS("restos", "Restaurants", "Restaurant"),
    CAFES("cafes", "Cafés", "Café"),
    PHARMACIES("pharmacies", "Pharmacies", "Pharmacie"),
    HOPITAUX("hopitaux", "Hôpitaux", "Hôpital"),
    DISTRIBUTEURS("distributeurs", "Distributeurs", "Distributeur"),
    SUPERMARCHES("supermarches", "Supermarchés", "Supermarché"),
    PARKINGS("parkings", "Parkings", "Parking"),
    LAVAGE("lavage", "Lavage", "Lavage"),
    GARAGES("garages", "Garages", "Garage");

    companion object {
        fun de(cle: String?): GenreLeLong? = entries.firstOrNull { it.cle == cle }
        /** Les puces du téléphone, dans l'ordre du croquis 157. */
        val PUCES: List<GenreLeLong> = listOf(CARBURANT, BORNES, RESTOS, CAFES, BOULANGERIES, TOILETTES, AIRES, PHARMACIES, SUPERMARCHES)
        /** Les quatre de l'autoradio (croquis 157, écran de l'autoradio). */
        val AUTORADIO: List<GenreLeLong> = listOf(CARBURANT, RESTOS, CAFES, TOILETTES)
    }
}

/** Les carburants que le ministère donne (le filtre « carburant »). */
object Carburants {
    val TOUS: List<Pair<String, String>> = listOf("gazole" to "Gazole", "sp95" to "SP95", "sp98" to "SP98", "e10" to "E10", "e85" to "E85", "gplc" to "GPL")
    fun valide(c: String?): Boolean = TOUS.any { it.first == c }
}

data class DemandeLeLong(
    /** La route suivie, du départ à l'arrivée (elle est réduite à 400 points avant de partir). */
    val route: List<PointGeo>,
    val position: PointGeo?,
    /** En m/s. */
    val vitesseMs: Double,
    val departMs: Long,
    val genres: List<GenreLeLong>,
    val q: String? = null,
    val carburant: String? = null,
    val ouvertAuPassage: Boolean = false,
    val sansDetour: Boolean = false,
    val max: Int = 60,
)

data class LieuLeLong(
    val id: String,
    val genre: GenreLeLong,
    val nom: String,
    val marque: String,
    val position: PointGeo,
    /** Kilomètres de route jusqu'au lieu, depuis la position. */
    val km: Double,
    val horsRouteM: Double,
    val detourMin: Double,
    val autoroute: Boolean,
    val aire: String?,
    val passageMs: Long?,
    /** Ouvert à l'heure de passage : vrai, faux, ou null (horaires inconnus). */
    val ouvert: Boolean?,
    val fermeA: String?,
    val ouvreA: String?,
    /** Carburant → €/L. */
    val prix: Map<String, Double>,
) {
    /** Sans détour (une minute au plus). */
    val surLaRoute: Boolean get() = detourMin <= 1.0

    /** Ce que l'on dit de l'ouverture : on ne dit jamais « fermé » d'après OpenStreetMap, seulement « peut-être ». */
    val passage: String get() = when (ouvert) {
        true -> "ouvert à votre passage"
        false -> ouvreA?.let { "ouvre à $it" } ?: "peut-être fermé"
        null -> ""
    }
}

data class ReponseLeLong(
    val a: Long,
    val lieux: List<LieuLeLong>,
    val sources: List<String>,
    /** Une partie de la route n'a pas été lue chez la maison. */
    val degrade: Boolean,
    /** Plus de lieux que la liste, ou plus de 150 km de route. */
    val tronque: Boolean,
) {
    /** L'Overpass de la maison a répondu. */
    val maison: Boolean get() = "maison" in sources
}

object LeLongWire {
    const val SERVICE = "route_le_long"
    const val MAX_POINTS = 400
    private fun cinq(v: Double): Double = (v * 100_000).roundToLong() / 100_000.0
    private fun valide(p: PointGeo) = p.lat.isFinite() && p.lon.isFinite() && abs(p.lat) <= 90 && abs(p.lon) <= 180
    private fun point(p: PointGeo) = JsonArray(listOf(JsonPrimitive(cinq(p.lon)), JsonPrimitive(cinq(p.lat))))

    /** Le corps de la demande, ou null (moins de deux points, aucun genre). */
    fun corps(d: DemandeLeLong): JsonObject? {
        val pts = Simplification.douglasPeucker(d.route.filter(::valide), MAX_POINTS)
        val genres = d.genres.distinct().take(6)
        if (pts.size < 2 || genres.isEmpty()) return null
        val m = linkedMapOf<String, JsonElement>(
            "v" to JsonPrimitive(1),
            "points" to JsonArray(pts.map(::point)),
            "depart_ms" to JsonPrimitive(d.departMs.coerceAtLeast(0)),
            "genres" to JsonArray(genres.map { JsonPrimitive(it.cle) }),
            "vitesse_kmh" to JsonPrimitive(((d.vitesseMs.takeIf { it.isFinite() } ?: 0.0) * 3.6).coerceIn(0.0, 250.0).let { (it * 10).roundToLong() / 10.0 }),
            "ouvert_au_passage" to JsonPrimitive(d.ouvertAuPassage),
            "sans_detour" to JsonPrimitive(d.sansDetour),
            "max" to JsonPrimitive(d.max.coerceIn(1, 60)),
        )
        d.position?.takeIf(::valide)?.let { m["position"] = point(it) }
        d.q?.let { TrameGuidageWire.propre(it, 80).trim() }?.takeIf { it.isNotEmpty() }?.let { m["q"] = JsonPrimitive(it) }
        d.carburant?.takeIf(Carburants::valide)?.let { m["carburant"] = JsonPrimitive(it) }
        return JsonObject(m)
    }

    private fun JsonObject.texte(k: String, max: Int): String? =
        (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let { TrameGuidageWire.propre(it, max).trim() }?.takeIf { it.isNotEmpty() }
    private fun JsonObject.nombre(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    private val HEURE = Regex("^\\d{1,2}:\\d{2}$")

    fun lieu(e: JsonElement): LieuLeLong? {
        val o = e as? JsonObject ?: return null
        val genre = GenreLeLong.de(o.texte("genre", 20)) ?: return null
        val lat = o.nombre("lat") ?: return null
        val lon = o.nombre("lon") ?: return null
        val p = PointGeo(lat, lon)
        if (!valide(p)) return null
        val along = o.nombre("along_m")?.takeIf { it >= 0 } ?: return null
        val prix = (o["prix"] as? JsonObject)?.mapNotNull { (k, v) ->
            if (!Carburants.valide(k)) null else (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in 0.1..10.0 }?.let { k to it }
        }?.toMap().orEmpty()
        return LieuLeLong(
            id = o.texte("id", 80) ?: return null,
            genre = genre,
            nom = o.texte("nom", 60) ?: o.texte("marque", 40) ?: genre.un,
            marque = o.texte("marque", 40).orEmpty(),
            position = p,
            km = along / 1000.0,
            horsRouteM = o.nombre("off_m")?.coerceAtLeast(0.0) ?: 0.0,
            detourMin = o.nombre("detour_min")?.coerceIn(0.0, 600.0) ?: 0.0,
            autoroute = o.bool("autoroute") == true,
            aire = o.texte("aire", 60),
            passageMs = (o["passage_ms"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it > 0 },
            ouvert = o.bool("ouvert"),
            fermeA = o.texte("ferme_a", 5)?.takeIf(HEURE::matches),
            ouvreA = o.texte("ouvre_a", 5)?.takeIf(HEURE::matches),
            prix = prix,
        )
    }

    /** La réponse, lue champ par champ ; sans `ok`, null. */
    fun lire(o: JsonObject): ReponseLeLong? {
        if (o.bool("ok") != true) return null
        val lieux = (o["lieux"] as? JsonArray).orEmpty().take(60).mapNotNull(::lieu)
        val sources = (o["sources"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.take(20) }.take(8)
        return ReponseLeLong(
            a = (o["a"] as? JsonPrimitive)?.longOrNull ?: 0, lieux = lieux, sources = sources,
            degrade = o.bool("degrade") == true, tronque = o.bool("tronque") == true,
        )
    }
}

/** Le client : une demande, une réponse ; une panne devient « Recherche indisponible. ». */
class ClientLeLong(private val geo: Geo) {
    suspend fun cherche(d: DemandeLeLong): ReponseLeLong {
        val corps = LeLongWire.corps(d) ?: throw GeoException(0, "Pas de trajet à suivre.")
        val r = try { geo.appel(LeLongWire.SERVICE, corps) }
        catch (x: kotlinx.coroutines.CancellationException) { throw x }
        catch (x: GeoException) { if (x.status == 429) throw GeoException(429, "Trop de recherches : réessayez dans un instant.") else throw GeoException(x.status, INDISPONIBLE) }
        return LeLongWire.lire(r) ?: throw GeoException(502, INDISPONIBLE)
    }

    companion object { const val INDISPONIBLE = "Recherche indisponible." }
}
