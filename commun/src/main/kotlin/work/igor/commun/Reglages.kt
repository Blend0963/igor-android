package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/*
 * « Réglages d'Igor », rubrique « Clés des services » (plan 2026-12-03-reglages-cles,
 * /site/app/reglages/cles), pour un appareil administrateur. Les clés sont écrites
 * seulement : le site ne rend que « réglée » ou non, jamais la valeur. La valeur
 * envoyée ne figure dans aucun message, aucune exception, aucun toString.
 */

/** Une clé telle que le site la montre : son nom (liste fermée), son libellé, son groupe, réglée ou non. */
data class ServiceKey(val name: String, val label: String, val group: String, val set: Boolean)

/** La réponse à un envoi : la clé et son nouvel état (jamais la valeur). */
data class KeyState(val name: String, val set: Boolean)

object ReglagesWire {
    /** La liste fermée (celle de cles-geo.sh). Tavily retirée (6 décembre 2026) : la recherche web passe par Mistral. */
    val NAMES = listOf(
        "mapbox_public_token", "mapbox_token", "traffic_key", "here_key", "foursquare_key",
        "prim_key", "sncf_key", "nextcloud_url", "nextcloud_user", "nextcloud_password", "nextcloud_photos",
    )

    /** Ce que le site accepte au plus. */
    const val MAX_LENGTH = 512

    private val json = Json { ignoreUnknownKeys = true }

    private fun unreadable(): Nothing = throw SiteException(200, "Réponse du site illisible.")

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

    /** La liste, lue strictement : une réponse qui n'en est pas une est refusée entière ; une entrée hors de la liste fermée est laissée de côté. */
    fun keys(body: String): List<ServiceKey> {
        val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: unreadable()
        if (o.bool("ok") != true) unreadable()
        val keys = o["keys"] as? JsonArray ?: unreadable()
        return keys.mapNotNull { e ->
            val k = e as? JsonObject ?: return@mapNotNull null
            val name = k.str("name")?.takeIf { it in NAMES } ?: return@mapNotNull null
            val set = k.bool("set") ?: return@mapNotNull null
            ServiceKey(
                name = name,
                label = AppareilsWire.cleanName(k.str("label") ?: "").ifEmpty { name },
                group = AppareilsWire.cleanName(k.str("group") ?: "").ifEmpty { "Autres" },
                set = set,
            )
        }.distinctBy { it.name }
    }

    /** Les clés par groupe, dans l'ordre où le site les donne. */
    fun groups(keys: List<ServiceKey>): List<Pair<String, List<ServiceKey>>> =
        keys.groupBy { it.group }.map { (g, l) -> g to l }

    /**
     * Ce qui ne va pas dans une valeur avant tout envoi (les règles du site), ou null.
     * Le message ne cite jamais la valeur.
     */
    fun problem(name: String, value: String): String? = when {
        name !in NAMES -> "Clé inconnue."
        value.isEmpty() -> "Saisissez la nouvelle valeur (ou « Effacer » pour la retirer)."
        value.length > MAX_LENGTH -> "Trop longue : $MAX_LENGTH caractères au plus."
        value.any { it.isISOControl() } -> "Une seule ligne, sans caractère spécial."
        name == "mapbox_public_token" && !value.startsWith("pk.") -> "Le jeton public de Mapbox commence par « pk. »."
        name == "nextcloud_url" && !value.startsWith("https://") -> "L'adresse de Nextcloud commence par « https:// »."
        else -> null
    }

    /** Le corps de l'envoi : `value` null efface. */
    fun body(name: String, value: String?): ByteArray =
        JsonObject(mapOf("name" to JsonPrimitive(name), "value" to (value?.let(::JsonPrimitive) ?: JsonNull))).toString().toByteArray()

    /** La réponse à un envoi : la même clé, et son état. */
    fun state(name: String, body: String): KeyState {
        val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: unreadable()
        if (o.bool("ok") != true || o.str("name") != name) unreadable()
        return KeyState(name, o.bool("set") ?: unreadable())
    }

    /** Un refus, en mots (jamais la valeur, jamais le texte du site tel quel). */
    fun refusal(status: Int): String = when (status) {
        403 -> "Cet appareil n'est pas administrateur."
        404 -> "Le site n'a pas encore les réglages : mettez Igor à jour."
        400 -> "Valeur refusée par le site."
        401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
        429 -> "Trop de demandes : réessayez dans une minute."
        502, 503 -> "Le service des clés (igor-geo) ne répond pas."
        else -> "Le site a répondu $status."
    }

    /** Le mot du site gardé seulement s'il est l'un des siens (un texte qui répéterait la valeur ne passe pas). */
    fun word(error: String?): String? = error?.takeIf { it in WORDS }

    private val WORDS = setOf("not allowed", "refused", "replayed", "clock", "invalid", "unknown key")
}
