package work.igor.commun

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How a long request is opened (HttpURLConnection on the phone, a script in tests). */
interface StreamTransport {
    /** Opens a GET; its lines are read until the site closes it or the collector stops (which must close it). */
    suspend fun open(url: String, headers: Map<String, String>): StreamAnswer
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
}

/**
 * Server-sent events, line by line (/site/app/evenements): `event: etat` with
 * the state as JSON, `event: relire`, comments (`: …`) to keep the line open.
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
            else -> null
        }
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
