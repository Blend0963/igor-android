package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Base64

/** How a request reaches the site (HttpURLConnection on the phone, a script in tests). */
interface Transport {
    suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer
}

data class Answer(val status: Int, val body: String)

sealed interface Paired {
    /** Claimed: the owner now compares this print with the site's, and confirms. */
    data class Waiting(val deviceId: String, val fingerprint: String) : Paired
    data class Refused(val reason: String) : Paired
}

data class Me(val id: String, val name: String, val role: String, val disarm: Boolean, val talk: Boolean, val locked: Boolean)

data class EntityState(val entityId: String, val state: String, val attributes: JsonObject) {
    val name: String get() = (attributes["friendly_name"] as? JsonPrimitive)?.contentOrNull ?: entityId
    val unit: String? get() = (attributes["unit_of_measurement"] as? JsonPrimitive)?.contentOrNull
    val domain: String get() = entityId.substringBefore('.')
}

sealed interface Outcome {
    data object Done : Outcome
    data class Failed(val reason: String) : Outcome
}

sealed interface Disarm {
    data object Done : Disarm
    data class Wrong(val left: Int) : Disarm
    /** Three wrong codes: only the owner gives it back, on the site. */
    data object Locked : Disarm
    /** Not a code (4 to 12 digits): nothing was sent. */
    data object Invalid : Disarm
    data class Failed(val reason: String) : Disarm
}

/** Igor's answer, and what he did, as short labels. */
data class Reply(val text: String, val done: List<String>)

class SiteException(val status: Int, message: String) : Exception(message)

/**
 * The phone's side of the site's door for applications (/site/app). Every
 * request but pairing is signed; the clock is taken from the site when the
 * phone's is wrong.
 */
class SiteClient(
    private val site: SiteAddress,
    private val signer: Signer,
    private val transport: Transport,
    deviceId: String?,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Site time minus phone time, as last learnt (kept by the app between runs). */
    clockOffset: Long = 0,
) {
    var deviceId: String? = deviceId
        private set
    var clockOffset: Long = clockOffset
        private set

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun pair(code: String): Paired {
        val body = JsonObject(mapOf(
            "code" to JsonPrimitive(Protocol.normalizeCode(code)),
            "publicKey" to JsonPrimitive(Base64.getEncoder().encodeToString(signer.publicKey)),
        )).toString().toByteArray()
        val a = transport.send("POST", "${site.base}/site/app/pair", mapOf("Content-Type" to "application/json"), body)
        return when (a.status) {
            200 -> {
                val id = obj(a.body)["deviceId"]?.jsonPrimitive?.contentOrNull ?: return Paired.Refused("Réponse du site illisible.")
                require(Regex("^[0-9a-f]{24}$").matches(id)) { "Identifiant d'appareil illisible." }
                deviceId = id
                // The print shown is computed here, from this phone's own key: never the one the site says.
                Paired.Waiting(id, Protocol.fingerprint(signer.publicKey))
            }
            429 -> Paired.Refused("Trop d'essais : réessayez dans dix minutes.")
            403 -> Paired.Refused("Code faux ou périmé.")
            404 -> Paired.Refused("Ce site n'ouvre pas encore sa porte aux applications.")
            else -> Paired.Refused("Le site a répondu ${a.status}.")
        }
    }

    /** The device as the site knows it, or null while the owner has not confirmed it. */
    suspend fun me(): Me? {
        val a = signed("GET", "/site/app/me", null)
        if (a.status == 401) return null
        val o = obj(ok(a).body)
        return Me(
            id = o.str("id"), name = o.str("name"), role = o.str("role"),
            disarm = o.bool("disarm"), talk = o.bool("talk"), locked = o.bool("locked"),
        )
    }

    suspend fun states(): List<EntityState> =
        json.parseToJsonElement(ok(signed("GET", "/site/app/states", null)).body).jsonArray.map {
            val o = it.jsonObject
            EntityState(o.str("entity_id"), o.str("state"), (o["attributes"] as? JsonObject) ?: JsonObject(emptyMap()))
        }

    suspend fun service(service: String, entityIds: List<String>, data: Map<String, Any?> = emptyMap()): Outcome {
        val body = JsonObject(mapOf(
            "service" to JsonPrimitive(service),
            "entity_id" to JsonArray(entityIds.map(::JsonPrimitive)),
            "data" to toJson(data),
        ))
        val a = signed("POST", "/site/app/service", body.toString().toByteArray())
        return when (a.status) {
            200 -> Outcome.Done
            403 -> Outcome.Failed("Ce téléphone n'a pas le droit de le faire.")
            502 -> Outcome.Failed("Home Assistant ne répond pas.")
            else -> Outcome.Failed("Le site a répondu ${a.status}.")
        }
    }

    suspend fun disarm(code: String): Disarm {
        if (!Regex("^\\d{4,12}$").matches(code)) return Disarm.Invalid
        val a = signed("POST", "/site/app/alarme/desarmer", JsonObject(mapOf("code" to JsonPrimitive(code))).toString().toByteArray())
        return when (a.status) {
            200 -> Disarm.Done
            403 -> obj(a.body)["left"]?.jsonPrimitive?.intOrNull?.let { Disarm.Wrong(it) } ?: Disarm.Failed("Ce téléphone ne peut pas désarmer.")
            423 -> Disarm.Locked
            429 -> Disarm.Failed("Trop d'essais à la maison : réessayez dans quelques minutes.")
            503 -> Disarm.Failed("Aucun code n'est réglé dans Home Assistant.")
            502 -> Disarm.Failed("Home Assistant ne répond pas : l'essai est compté.")
            else -> Disarm.Failed("Le site a répondu ${a.status}.")
        }
    }

    suspend fun ask(text: String): Reply {
        val a = ok(signed("POST", "/site/app/igor/ask", JsonObject(mapOf("text" to JsonPrimitive(text))).toString().toByteArray()))
        val o = obj(a.body)
        val done = (o["actions"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull } ?: emptyList()
        return Reply(o.str("answer"), done)
    }

    private suspend fun signed(method: String, path: String, body: ByteArray?): Answer {
        val id = deviceId ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        repeat(2) { attempt ->
            val headers = Protocol.headers(signer, id, method, site.host, path, body ?: ByteArray(0), clock() + clockOffset) +
                (if (body != null) mapOf("Content-Type" to "application/json") else emptyMap())
            val a = transport.send(method, site.base + path, headers, body)
            val serverTime = if (a.status == 401 && attempt == 0) clockRefusal(a.body) else null
            if (serverTime == null) return a
            clockOffset = serverTime - clock()
        }
        throw SiteException(401, "L'horloge du téléphone et celle du site ne s'accordent pas.")
    }

    private fun clockRefusal(body: String): Long? = runCatching {
        val o = obj(body)
        if (o["error"]?.jsonPrimitive?.contentOrNull == "clock") o["serverTime"]?.jsonPrimitive?.longOrNull else null
    }.getOrNull()

    private fun ok(a: Answer): Answer {
        if (a.status == 200) return a
        val why = when (a.status) {
            401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
            403 -> "Ce téléphone n'a pas le droit de le faire."
            429 -> "Trop de demandes : réessayez dans une minute."
            502 -> "Home Assistant ne répond pas."
            else -> "Le site a répondu ${a.status}."
        }
        throw SiteException(a.status, why)
    }

    private fun obj(text: String): JsonObject = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { JsonObject(emptyMap()) }
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull ?: ""
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false

    private fun toJson(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is JsonElement -> v
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
        is List<*> -> JsonArray(v.map(::toJson))
        else -> JsonPrimitive(v.toString())
    }
}
