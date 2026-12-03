package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * What the cards read besides the states (contract § 7). Null when it could
 * not be read: a card then keeps what it showed. The last answers are kept
 * by key, so a card shown again is never blank while it reads.
 */
interface CardSource {
    suspend fun read(service: String, data: JsonObject = JsonObject(emptyMap())): JsonElement?
    suspend fun history(entities: List<String>, hours: Int): Map<String, List<Point>>?
    suspend fun statistics(entities: List<String>, period: String, hours: Int): Map<String, List<Stat>>?
    suspend fun image(entity: String): ByteArray?
    suspend fun registry(): Registry?
    fun kept(key: String): Any? = null
    fun keep(key: String, value: Any) {}

    companion object {
        /** Nothing to read (the captures without data, a phone not paired). */
        val NONE: CardSource = object : CardSource {
            override suspend fun read(service: String, data: JsonObject): JsonElement? = null
            override suspend fun history(entities: List<String>, hours: Int): Map<String, List<Point>>? = null
            override suspend fun statistics(entities: List<String>, period: String, hours: Int): Map<String, List<Stat>>? = null
            override suspend fun image(entity: String): ByteArray? = null
            override suspend fun registry(): Registry? = null
        }
    }
}

/** The site's client behind the cards: a failure reads as nothing, 64 answers kept at most. */
class SiteCardSource(private val client: () -> SiteClient?) : CardSource {
    private val cache = object : LinkedHashMap<String, Any>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?) = size > 64
    }

    private suspend fun <T> safely(block: suspend (SiteClient) -> T): T? {
        val c = client() ?: return null
        return try { block(c) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    override suspend fun read(service: String, data: JsonObject): JsonElement? = safely { it.lire(service, data) }?.takeIf { it !is JsonNull }
    override suspend fun history(entities: List<String>, hours: Int) = safely { it.historique(entities, hours) }
    override suspend fun statistics(entities: List<String>, period: String, hours: Int) = safely { it.statistiques(entities, period, hours) }
    override suspend fun image(entity: String) = safely { it.image(entity) }
    override suspend fun registry() = safely { it.registre() }
    override fun kept(key: String): Any? = synchronized(cache) { cache[key] }
    override fun keep(key: String, value: Any) { synchronized(cache) { cache[key] = value } }
}
