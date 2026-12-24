package work.igor.commun.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.PointGeo

/**
 * L'itinéraire en voiture gardé tant que le trajet n'est pas fini (croquis 154, demande du 20 décembre 2026) : la
 * destination, ses étapes (3 au plus) et ses évitements, écrits dans les préférences d'Explorer au départ du guidage
 * et à chaque étape changée. De retour dans la voiture sans guidage, Explorer le recalcule d'où l'on est (avec le
 * compte à rebours habituel). Effacé à l'arrivée, à l'arrêt du guidage par la personne, à « Fin de trajet » ou
 * « Terminer » ; oublié après [GARDE_MS] (comme l'abandon d'un guidage en pause). Reste sur le téléphone.
 */
object ItineraireGarde {
    /** Les préférences d'Explorer (MemoireAndroid) et la clé ; le téléphone l'efface à « Fin de trajet ». */
    const val PREFS = "explorer_guidage"
    const val CLE = "itineraire_garde"
    /** Le dernier guidage parti (« Reprendre le dernier guidage ») : lui reste après l'arrivée ou un arrêt. */
    const val CLE_DERNIER = "dernier_guidage"
    const val GARDE_MS = HorsVoiture.ABANDON_MS
    private const val NOM_MAX = 80
    private const val AVANCE_MS = 5 * 60_000L

    fun ecris(d: Destination, t: Long): String = buildJsonObject {
        put("t", t)
        put("d", point(d))
        put("etapes", buildJsonArray { d.etapes.take(3).forEach { add(point(it)) } })
        put("eviter", buildJsonArray { d.eviter.take(5).forEach { add(JsonPrimitive(it.take(20))) } })
    }.toString()

    /** La destination gardée, si elle a moins de [gardeMs] à [maintenant] ; null sinon (vide, illisible, trop vieille). */
    fun lis(v: String?, maintenant: Long, gardeMs: Long = GARDE_MS): Destination? {
        if (v.isNullOrBlank()) return null
        val o = runCatching { Json.parseToJsonElement(v) as? JsonObject }.getOrNull() ?: return null
        val t = (o["t"] as? JsonPrimitive)?.longOrNull ?: return null
        if (maintenant - t > gardeMs || t - maintenant > AVANCE_MS) return null
        val d = lisPoint(o["d"]) ?: return null
        val etapes = (o["etapes"] as? JsonArray).orEmpty().take(3).mapNotNull(::lisPoint)
        val eviter = (o["eviter"] as? JsonArray).orEmpty().take(5).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(20) }
        return d.copy(etapes = etapes, eviter = eviter)
    }

    private fun point(d: Destination) = buildJsonObject {
        put("lat", d.position.lat); put("lon", d.position.lon); put("nom", d.nom.take(NOM_MAX))
    }

    private fun lisPoint(e: Any?): Destination? {
        val o = e as? JsonObject ?: return null
        val lat = (o["lat"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (o["lon"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!lat.isFinite() || !lon.isFinite() || kotlin.math.abs(lat) > 90 || kotlin.math.abs(lon) > 180) return null
        val nom = (o["nom"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(NOM_MAX)?.ifBlank { null } ?: "destination"
        return Destination(PointGeo(lat, lon), nom, emptyList(), emptyList())
    }
}
