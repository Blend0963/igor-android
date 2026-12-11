package work.igor.commun.sport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.positionValide

/** Les réponses du site pour la carte Sport (« Tous mes passages ») (conception du 11 décembre 2026, § 3), lues prudemment. */
object LecturesSport {
    /** Au-delà, une réponse n'est pas lue. */
    const val MAX_OCTETS = 8 * 1024 * 1024
    const val TRACES_MAX = 200
    const val POINTS_MAX = 300

    /** `{traces: [[[lat, lon], …], …]}` : 200 traces au plus, 300 points au plus, positions utilisables seules. */
    fun passages(corps: String): List<List<PointGeo>>? {
        val o = objet(corps) ?: return null
        val l = o["traces"] as? JsonArray ?: return null
        return l.asSequence().mapNotNull { t ->
            val pts = (t as? JsonArray)?.asSequence()?.mapNotNull { p ->
                val a = p as? JsonArray ?: return@mapNotNull null
                val lat = nombre(a.getOrNull(0)); val lon = nombre(a.getOrNull(1))
                if (positionValide(lat, lon)) PointGeo(lat!!, lon!!) else null
            }?.take(POINTS_MAX)?.toList()
            pts?.takeIf { it.size >= 2 }
        }.take(TRACES_MAX).toList()
    }

    private fun nombre(e: kotlinx.serialization.json.JsonElement?): Double? =
        (e as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.doubleOrNull

    private fun objet(corps: String): JsonObject? = if (corps.length > MAX_OCTETS) null
    else runCatching { Json.parseToJsonElement(corps) as? JsonObject }.getOrNull()
}

/** Les périodes de « Tous mes passages » (croquis 95, planche 2). */
enum class PeriodePassages(val titre: String, val jours: Int) {
    TroisMois("3 mois", 90), DouzeMois("12 mois", 365), Toujours("Toujours", 3650)
}
