package work.igor.commun.sorties

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import work.igor.commun.explorer.PointGeo

/*
 * « Créer un parcours » (croquis 212) : des boucles qui partent d'ici, dessinées par igor-geo à la maison (BRouter) :
 *
 *   GET boucles?lat&lon&km&montee=&terrain=&sport=&allure=&tour=
 *     → {ok, boucles: [{id, nom, distance_km, montee_m, temps_min, terrain: {goudron, chemin, sentier}, hors_route, connu,
 *        points: [[lat, lon]…], sols: "ggcs…" (une lettre par point), profil}] ≤ 3, credits}
 */

/** Le terrain voulu (clés d'igor-geo) et son nom. */
enum class TerrainVoulu(val cle: String, val nom: String) {
    TOUS("tous", "Tous"), GOUDRON("goudron", "Goudron"), CHEMINS("chemins", "Chemins"), SENTIERS("sentiers", "Sentiers");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } }
}

/** Ce que l'on demande ; [monteeM] null : peu importe. */
data class ReglagesParcours(val sport: SportSortie = SportSortie.TRAIL, val km: Int = 20, val monteeM: Int? = null, val terrain: TerrainVoulu = TerrainVoulu.CHEMINS) {
    fun avecKm(v: Int) = copy(km = v.coerceIn(KM_MIN, KM_MAX))
    fun avecMontee(v: Int?) = copy(monteeM = v?.coerceIn(0, MONTEE_MAX))
    companion object {
        const val KM_MIN = 3; const val KM_MAX = 50
        const val MONTEE_MAX = 2000; const val MONTEE_PAS = 50; const val MONTEE_DEPART = 600
        val SPORTS = listOf(SportSortie.COURSE, SportSortie.TRAIL, SportSortie.RANDONNEE)
    }
}

/** Une boucle dessinée ; [goudron], [chemin], [sentier] : ses parts en % ; [connu] : la part où OpenStreetMap dit vraiment le sol. */
data class Boucle(
    val id: String, val nom: String, val distanceKm: Double, val monteeM: Int?, val tempsMin: Int?,
    val goudron: Int, val chemin: Int, val sentier: Int, val connu: Int,
    val points: List<PointGeo>, val sols: String, val profil: List<Double?>, val voulu: ReglagesParcours,
) {
    val horsRoute: Int get() = chemin + sentier
    /** Le terrain de chaque point, sur l'échelle des couleurs de la montagne : bleu goudron, ambre chemin, orange sentier. */
    val couleurs: List<Double?> by lazy { points.indices.map { when (sols.getOrNull(it)) { 'g' -> .02; 'c' -> .62; 's' -> .98; else -> null } } }
}

object LecturesParcours {
    const val MAX = 3
    const val GARDES_MAX = 20
    private const val POINTS_MAX = 1500
    private val ID = Regex("^bo-[0-9a-f]{12}$")

    /** Les boucles de la réponse ; une boucle illisible est sautée ; null : réponse illisible ou refusée. */
    fun boucles(s: String, voulu: ReglagesParcours): List<Boucle>? {
        val o = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull() ?: return null
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        return (o["boucles"] as? JsonArray ?: return null).mapNotNull { (it as? JsonObject)?.let { b -> boucle(b, voulu) } }.take(MAX)
    }

    fun ecris(l: List<Boucle>): String = buildJsonArray {
        for (b in l) add(buildJsonObject {
            put("id", b.id); put("nom", b.nom); put("distance_km", b.distanceKm); put("montee_m", b.monteeM); put("temps_min", b.tempsMin); put("connu", b.connu); put("sols", b.sols)
            put("terrain", buildJsonObject { put("goudron", b.goudron); put("chemin", b.chemin); put("sentier", b.sentier) })
            putJsonArray("points") { for (p in b.points) add(buildJsonArray { add(JsonPrimitive(p.lat)); add(JsonPrimitive(p.lon)) }) }
            putJsonArray("profil") { for (a in b.profil) add(a?.let(::JsonPrimitive) ?: JsonNull) }
            put("voulu", buildJsonObject { put("sport", b.voulu.sport.cle); put("km", b.voulu.km); put("montee", b.voulu.monteeM); put("terrain", b.voulu.terrain.cle) })
        })
    }.toString()

    fun lis(s: String?): List<Boucle> = runCatching { Json.parseToJsonElement(s ?: "") as? JsonArray }.getOrNull().orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null; val v = o["voulu"] as? JsonObject
        val voulu = ReglagesParcours(sport = SportSortie.de(v?.texte("sport"))?.takeIf { it in ReglagesParcours.SPORTS } ?: SportSortie.TRAIL, terrain = TerrainVoulu.de(v?.texte("terrain")) ?: TerrainVoulu.TOUS)
            .avecKm(v?.reel("km")?.toInt() ?: 20).avecMontee(v?.reel("montee")?.toInt())
        boucle(o, voulu)
    }.take(GARDES_MAX)

    private fun boucle(o: JsonObject, voulu: ReglagesParcours): Boucle? {
        val id = o.texte("id")?.takeIf(ID::matches) ?: return null
        val points = (o["points"] as? JsonArray).orEmpty().take(POINTS_MAX).map { point(it) ?: return null }
        val t = o["terrain"] as? JsonObject
        fun part(k: String) = t?.reel(k)?.toInt()?.coerceIn(0, 100) ?: 0
        if (points.size < 3) return null
        return Boucle(id, o.texte("nom")?.take(40)?.ifBlank { null } ?: "Boucle", o.reel("distance_km")?.takeIf { it > 0 } ?: return null,
            o.reel("montee_m")?.toInt()?.takeIf { it >= 0 }, o.reel("temps_min")?.toInt()?.takeIf { it >= 0 }, part("goudron"), part("chemin"), part("sentier"),
            o.reel("connu")?.toInt()?.coerceIn(0, 100) ?: 0, points, o.texte("sols").orEmpty().take(points.size),
            (o["profil"] as? JsonArray).orEmpty().take(150).map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull?.takeIf { v -> v.isFinite() && v in -500.0..9000.0 } }, voulu)
    }

    private fun point(e: JsonElement): PointGeo? {
        val a = e as? JsonArray ?: return null
        fun n(i: Int) = (a.getOrNull(i) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        return PointGeo(n(0)?.takeIf { it in -90.0..90.0 } ?: return null, n(1)?.takeIf { it in -180.0..180.0 } ?: return null)
    }
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
}
