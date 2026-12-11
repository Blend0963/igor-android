package work.igor.commun

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** How a long request is opened (HttpURLConnection on the phone, a script in tests). */
interface StreamTransport {
    /** Opens a GET; its lines are read until the site closes it or the collector stops (which must close it). */
    suspend fun open(url: String, headers: Map<String, String>): StreamAnswer
    /** Envoie un corps (POST, JSON) et lit la réponse en flux (la réponse d'Igor dans un fil) ; sans lui, pas de flux. */
    suspend fun post(url: String, headers: Map<String, String>, body: ByteArray): StreamAnswer =
        throw SiteException(0, "Pas de flux sur cet appareil.")
}

/** The status, the body when refused, the lines when open, and how to let the connection go (at once, any time, more than once). */
class StreamAnswer(val status: Int, val body: String, val lines: Flow<String>, val close: () -> Unit = {})

/** What the stream of changes says. */
sealed interface Event {
    /** The stream is open: what is read from now on is live. */
    data object Opened : Event
    data class State(val state: EntityState) : Event
    /** Home Assistant came back: what changed meanwhile is lost, read everything again. */
    data object Reload : Event
    /** A notification for this device (permanent connection, plan 5). */
    data class Message(val message: DeviceMessage) : Event
    /** An order for this device, with the site's time it was given. */
    data class Order(val id: String, val at: Long, val order: DeviceOrder) : Event
    /** A message or an order this device cannot follow (unknown, malformed): only acknowledged. */
    data class Ignored(val id: String) : Event
    /** Another device's position, relayed by the site (`from`: its name). */
    data class Position(val from: String, val fix: Fix) : Event
    /** Igor asks this phone something, and waits for its answer (contrat téléphone-IA § 2). */
    data class Action(val request: ActionRequest) : Event
    /** The owner's phone, as the car radio follows it (contrat § 4). */
    data class Phone(val state: PhoneState) : Event
    /** Le guidage du téléphone, comme l'autoradio le suit (une trame entière, lue strictement). */
    data class Guidage(val trame: work.igor.commun.guidage.TrameGuidage) : Event
    /**
     * Un message d'Igor pour l'autoradio (`event: igor`, `{id, a, sorte, titre, texte, urgence, expire}`) : l'objet
     * brut, que l'autoradio lit strictement (`MessagesSite`).
     */
    data class Igor(val message: JsonObject) : Event
    /** La voiture du même propriétaire tourne ou non, depuis [a] (ms, l'heure du site) : `event: voiture`. */
    data class Voiture(val marche: Boolean, val a: Long) : Event
    /**
     * L'autoradio du même propriétaire est en ligne (son flux ouvert) ou non, depuis [a] (ms, l'heure du site) :
     * `event: autoradio`. Un site ancien ne l'envoie pas : seul `voiture` compte alors.
     */
    data class Autoradio(val enLigne: Boolean, val a: Long) : Event
    /**
     * La clé Mistral du mode dégradé a changé sur le site (`event: cle_degradee`, `{version}` : 8 caractères
     * hexadécimaux, ou null sans clé) ; jamais la clé : l'appareil relit la porte si la version diffère.
     */
    data class CleDegradee(val version: String?) : Event
    /** Les « moments » du widget vivant (`event: moment`, conception météo et widgets § 4.3), lus strictement. */
    data class Moment(val liste: work.igor.commun.meteo.MomentListe) : Event
    /**
     * Un morceau vient d'entrer dans les musiques reconnues de la personne (`event: reconnues`, `{a}` et rien d'autre,
     * conception du 11 décembre 2026) : le téléphone relit sa carte « Reconnues ». Ni titre ni artiste dans le flux.
     */
    data class Reconnues(val a: Long) : Event
}

/**
 * Server-sent events, line by line (/site/app/evenements): `event: etat` with
 * the state as JSON, `event: relire`, comments (`: …`) to keep the line open;
 * for the permanent connection, `event: message`, `event: ordre`, `event: position`,
 * `event: action`, `event: telephone`, `event: guidage`, `event: voiture`, `event: autoradio`, `event: igor`, `event: moment` and `event: reconnues`.
 * Anything malformed is skipped.
 */
class SseParser {
    private var event = ""
    private val data = StringBuilder()
    private val json = Json { ignoreUnknownKeys = true }

    fun feed(line: String): Event? {
        when {
            line.isEmpty() -> return dispatch()
            line.startsWith(":") -> {}
            line.startsWith("event:") -> event = line.removePrefix("event:").trim()
            line.startsWith("data:") -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(line.removePrefix("data:").removePrefix(" "))
                // A stream fed by someone else never fills the memory.
                if (data.length > MAX) { data.setLength(0); event = "" }
            }
        }
        return null
    }

    private fun dispatch(): Event? {
        val e = event
        val d = data.toString()
        event = ""
        data.setLength(0)
        return when (e) {
            "relire" -> Event.Reload
            "etat" -> state(d)?.let(Event::State)
            "message" -> obj(d)?.let(Inbox::message)
            "ordre" -> obj(d)?.let(Inbox::order)
            "position" -> obj(d)?.let(Inbox::position)
            "action" -> obj(d)?.let(Actions::request)?.let(Event::Action)
            "telephone" -> obj(d)?.let(PhoneStateWire::read)?.let(Event::Phone)
            // Une trame illisible (clé inconnue, borne passée, plus de 8 Ko) est ignorée : le flux continue.
            "guidage" -> work.igor.commun.guidage.TrameGuidageWire.lire(d)?.let(Event::Guidage)
            "voiture" -> obj(d)?.let(::voiture)
            "autoradio" -> obj(d)?.let(::autoradio)
            "igor" -> obj(d)?.let(Event::Igor)
            "moment" -> obj(d)?.let(work.igor.commun.meteo.Moments::lis)?.let(Event::Moment)
            "reconnues" -> obj(d)?.let(::reconnues)
            "cle_degradee" -> obj(d)?.let(::cleDegradee)
            else -> null
        }
    }

    private fun obj(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /** `{"version": "<8 hex>"|null}`, strictement : aucune autre clé. */
    private fun cleDegradee(o: JsonObject): Event.CleDegradee? {
        if (o.keys != setOf("version")) return null
        val v = o["version"]
        if (v is kotlinx.serialization.json.JsonNull) return Event.CleDegradee(null)
        val p = v as? JsonPrimitive ?: return null
        if (!p.isString || !Regex("^[0-9a-f]{8}$").matches(p.content)) return null
        return Event.CleDegradee(p.content)
    }

    /** `{"marche": true|false, "a": <ms>}`, strictement : un vrai booléen, un instant entier positif, aucune autre clé. */
    private fun voiture(o: JsonObject): Event.Voiture? = drapeau(o, "marche")?.let { (v, a) -> Event.Voiture(v, a) }

    /** `{"enLigne": true|false, "a": <ms>}`, aussi strictement. */
    private fun autoradio(o: JsonObject): Event.Autoradio? = drapeau(o, "enLigne")?.let { (v, a) -> Event.Autoradio(v, a) }

    /** `{"a": <ms>}`, strictement : un instant entier positif, aucune autre clé. */
    private fun reconnues(o: JsonObject): Event.Reconnues? {
        if (o.keys != setOf("a")) return null
        val a = o["a"] as? JsonPrimitive ?: return null
        if (a.isString) return null
        return a.content.toLongOrNull()?.takeIf { it >= 0 }?.let(Event::Reconnues)
    }

    private fun drapeau(o: JsonObject, cle: String): Pair<Boolean, Long>? {
        if (o.keys != setOf(cle, "a")) return null
        val m = o[cle] as? JsonPrimitive ?: return null
        val a = o["a"] as? JsonPrimitive ?: return null
        if (m.isString || a.isString) return null
        val v = m.booleanOrNull ?: return null
        val instant = a.content.toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return v to instant
    }

    private fun state(text: String): EntityState? {
        val o = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        val id = (o["entity_id"] as? JsonPrimitive)?.contentOrNull?.takeIf { ENTITY.matches(it) } ?: return null
        val state = (o["state"] as? JsonPrimitive)?.contentOrNull ?: return null
        return EntityState(id, state, (o["attributes"] as? JsonObject) ?: JsonObject(emptyMap()))
    }

    private companion object {
        const val MAX = 256 * 1024
        val ENTITY = Regex("^[a-z_]+\\.[a-z0-9_]+$")
    }
}
