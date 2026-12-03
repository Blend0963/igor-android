package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/*
 * What the cards read from the site besides the states (contract § 7): the
 * reading services' answers, the history, the statistics, the registry.
 * Decoded tolerantly: a field missing or of the wrong kind is empty, never a
 * crash; every text stays text.
 */

/** An answer in bytes (a camera's picture). */
data class BinaryAnswer(val status: Int, val type: String?, val bytes: ByteArray) {
    override fun equals(other: Any?) = other is BinaryAnswer && other.status == status && other.type == type && other.bytes.contentEquals(bytes)
    override fun hashCode() = status * 31 + bytes.contentHashCode()
}

/** One point of a history: its time, its value when it is a number, its state as written. */
data class Point(val at: Long, val value: Double?, val state: String)

/** One period of the statistics. */
data class Stat(val at: Long, val mean: Double?, val min: Double?, val max: Double?, val sum: Double?)

data class RegEntry(val room: String?, val name: String?, val icon: String?, val device: String?, val deviceName: String?)

/** The entities by device and room, as the role may read them. */
data class Registry(val rooms: Map<String, String>, val entities: Map<String, RegEntry>) {
    /** Each device and its entities. */
    fun devices(): Map<String, List<String>> = entities.entries.filter { it.value.device != null }
        .groupBy({ it.value.device!! }, { it.key }).mapValues { it.value.sorted() }
    fun deviceName(device: String): String? = entities.values.firstOrNull { it.device == device && it.deviceName != null }?.deviceName
    companion object { val EMPTY = Registry(emptyMap(), emptyMap()) }
}

/** The reading services the site answers (contract § 7): nothing else is asked. */
val READ_SERVICES = setOf(
    "nives.journal", "nives.news", "nives.notifications", "nives.dns_log", "nives.dns_map",
    "nives.net_map", "nives.wifi_clients", "nives.wifi_scan",
)

internal object CardWire {
    fun series(o: JsonObject): Map<String, List<Point>> = seriesOf(o) { id, row ->
        val at = (row.getOrNull(0) as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return@seriesOf null
        val v = row.getOrNull(1) as? JsonPrimitive ?: return@seriesOf null
        if (v is JsonNull) return@seriesOf Point(at, null, "unknown")
        val text = v.content.take(255)
        Point(at, text.toDoubleOrNull()?.takeIf { it.isFinite() }, text)
    }

    fun stats(o: JsonObject): Map<String, List<Stat>> = seriesOf(o) { _, row ->
        val at = (row.getOrNull(0) as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return@seriesOf null
        if (row.size < 2) return@seriesOf null
        fun n(i: Int) = (row.getOrNull(i) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
        Stat(at, n(1), n(2), n(3), n(4))
    }

    private fun <T> seriesOf(o: JsonObject, point: (String, List<JsonElement>) -> T?): Map<String, List<T>> {
        val s = o["series"] as? JsonObject ?: return emptyMap()
        return s.entries.filter { ENTITY.matches(it.key) }.associate { (id, v) ->
            id to ((v as? JsonArray)?.mapNotNull { r -> (r as? JsonArray)?.let { point(id, it) } } ?: emptyList())
        }
    }

    fun registry(o: JsonObject): Registry {
        val rooms = (o["pieces"] as? JsonArray)?.mapNotNull { e ->
            val p = e as? JsonObject ?: return@mapNotNull null
            val id = p.text("id") ?: return@mapNotNull null
            id to (p.text("nom") ?: id)
        }?.toMap() ?: emptyMap()
        val entities = (o["entites"] as? JsonObject)?.entries?.mapNotNull { (id, v) ->
            if (!ENTITY.matches(id)) return@mapNotNull null
            val e = v as? JsonObject ?: return@mapNotNull null
            id to RegEntry(e.text("piece"), e.text("nom"), e.text("icone"), e.text("appareil"), e.text("appareil_nom"))
        }?.toMap() ?: emptyMap()
        return Registry(rooms, entities)
    }
}

// ----- Small readers, shared by the cards' decoders. -----

internal fun JsonObject.text(k: String, max: Int = 500): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(max)
internal fun JsonObject.textOr(k: String, max: Int = 500): String = text(k, max) ?: ""
internal fun JsonObject.number(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
internal fun JsonObject.flag(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
internal fun JsonObject.objects(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
internal fun JsonObject.strings(k: String, max: Int = 200): List<String> =
    (this[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(max) } ?: emptyList()
internal fun JsonElement?.asObject(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())

/** A time as the services write it: ISO (with or without its zone: then the house's), or milliseconds. Null when unreadable. */
fun instantOf(e: JsonElement?, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val p = e as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    if (!p.isString) return p.longOrNull ?: p.doubleOrNull?.toLong()
    val s = p.content.trim()
    if (s.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
}
