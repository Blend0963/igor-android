package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * A dashboard of the site, read for the application: views, columns, cards.
 * Read tolerantly: a card unknown or malformed becomes [Card.Unknown] (« à
 * venir »), never a crash. Every text stays text: nothing here is ever run.
 */
data class Board(val title: String, val views: List<View>, val icons: Map<String, String>) {
    /** The views shown as tabs (a subview is reached from a card, not from the tabs). */
    val tabs: List<View> get() = views.filter { !it.subview }

    fun view(path: String): View? = views.firstOrNull { it.path == path }

    companion object {
        fun of(raw: RawBoard): Board = Board(raw.title, raw.views.mapNotNull(::view), raw.icons)

        private fun view(e: JsonElement): View? {
            val o = e as? JsonObject ?: return null
            val path = o.str("path")?.takeIf { PATH.matches(it) } ?: return null
            val cards = o.list("cards")
            val wall = cards.singleOrNull()?.let { it as? JsonObject }?.takeIf { it.str("type") == "custom:igor-wall" }
            val columns: List<List<Card>> = when {
                wall != null -> wall.list("columns").map { col -> (col as? JsonObject)?.list("cards").orEmpty().mapNotNull(::item) }
                o.str("type") == "sections" -> o.list("sections").map { s -> (s as? JsonObject)?.list("cards").orEmpty().mapNotNull(::item) }
                else -> listOf(cards.mapNotNull(::item))
            }.filter { it.isNotEmpty() }.ifEmpty { listOf(emptyList()) }
            return View(
                path = path,
                title = o.str("title")?.takeIf { it.isNotBlank() } ?: path,
                icon = o.str("icon")?.takeIf(ICON::matches),
                columns = columns,
                subview = o.bool("subview"),
            )
        }

        /** An entry of a column: a card, or `{grow, card}` (the wall's way to let a card fill its column). */
        private fun item(e: JsonElement): Card? {
            val o = e as? JsonObject ?: return null
            val inner = o["card"] as? JsonObject
            return Card.of(if (o["type"] == null && inner != null) inner else o)
        }
    }
}

data class View(val path: String, val title: String, val icon: String?, val columns: List<List<Card>>, val subview: Boolean = false)

enum class TileSize { Small, Big, Giant }

/** A tile: an entity to switch, or a service to call on it, or the alarm clock. */
data class TileSpec(
    val entity: String?,
    val name: String?,
    val icon: String?,
    val iconOff: String? = null,
    /** Called instead of the ordinary switch (« cover.open_cover »). */
    val service: String? = null,
    /** With a service: the state that lights the tile (« open »). */
    val lit: String? = null,
    /** « more-info »: a touch opens the options instead of switching. */
    val tap: String? = null,
    /** The alarm clock's tile (its entities are found by the site). */
    val alarm: Boolean = false,
    /** What to write for a state (« on » → « en marche »). */
    val text: Map<String, String> = emptyMap(),
    /**
     * A player's sources kept on its tile (croquis 53): real name → name shown
     * (« HDMI 1 » → « Shield »), in order. When given, its sheet offers only these.
     */
    val sources: Map<String, String> = emptyMap(),
)

data class FactRow(
    val name: String,
    val entity: String? = null,
    /** Counted: how many of these are on. */
    val count: List<String> = emptyList(),
    val attribute: String? = null,
    val text: Map<String, String> = emptyMap(),
    /** The states that are fine; any other is a warning. */
    val ok: List<String>? = null,
)

sealed interface ButtonAction {
    data class Service(val service: String, val entities: List<String>, val data: JsonObject?) : ButtonAction
    /** Igor's journal of what he heard and did. */
    data object Journal : ButtonAction
    /**
     * Opened elsewhere (« ↗ »): Home Assistant's updates (the « Mises à jour » screen), a page that is not
     * Home Assistant's, or a lock or the alarm (never called from a button). Home Assistant's own pages and
     * its dashboard editor are left out: the application talks to the site, never to Home Assistant.
     */
    data object Elsewhere : ButtonAction
}

data class ButtonSpec(val name: String, val icon: String?, val action: ButtonAction)

sealed interface Card {
    data class Tiles(val tiles: List<TileSpec>, val size: TileSize, val columns: Int, val states: Boolean, val title: String? = null) : Card
    data class Facts(val title: String?, val rows: List<FactRow>) : Card
    data class Mini(val entity: String, val name: String?, val color: String?) : Card
    data class Weather(val entity: String) : Card
    data class Alerts(val title: String?) : Card
    data class Buttons(val buttons: List<ButtonSpec>, val big: Boolean = false) : Card
    data class Assist(val big: Boolean) : Card
    data class Grid(val columns: Int, val cards: List<Card>) : Card
    /** Drawn on the site only, for now: « à venir », with a way to the site. */
    data class Unknown(val type: String, val title: String? = null) : Card

    companion object {
        fun of(o: JsonObject): Card {
            val type = o.str("type") ?: return Unknown("?")
            return runCatching { read(type, o) }.getOrNull() ?: Unknown(type.take(80), o.str("title"))
        }

        /** Null when malformed. */
        private fun read(type: String, o: JsonObject): Card? = when (type) {
            "custom:igor-tiles-card" -> {
                val tiles = (o["tiles"] as? JsonArray)?.mapNotNull { tile(it) } ?: return null
                val size = when (o.str("size")) { "giant" -> TileSize.Giant; "small" -> TileSize.Small; else -> TileSize.Big }
                Tiles(tiles, size, (o.int("columns") ?: if (size == TileSize.Small) 1 else 2).coerceIn(1, 6), o.bool("states"), o.str("title"))
            }
            "custom:igor-facts-card" -> Facts(o.str("title"), (o["rows"] as? JsonArray ?: return null).mapNotNull(::row))
            "custom:igor-mini-card" -> Mini(o.entity("entity") ?: return null, o.str("name"), o.str("color")?.take(40))
            "custom:igor-weather-card" -> Weather(o.entity("entity") ?: return null)
            "custom:igor-alerts-card" -> Alerts(o.str("title"))
            "custom:igor-assist-card" -> Assist(o.str("size") == "big")
            "custom:igor-buttons-card" -> Buttons((o["buttons"] as? JsonArray ?: return null).mapNotNull(::button), o.str("size") == "big")
            "grid" -> Grid((o.int("columns") ?: 2).coerceIn(1, 6), o.list("cards").mapNotNull { (it as? JsonObject)?.let(::of) })
            // Energy, bank, music, security, history, sound: MoreCards.kt.
            else -> readMore(type, o)
        }

        private fun tile(e: JsonElement): TileSpec? {
            val o = e as? JsonObject ?: return null
            val alarm = o["alarm"] != null && o["alarm"] !is kotlinx.serialization.json.JsonNull
            val entity = o.entity("entity")
            if (entity == null && !alarm) return null
            return TileSpec(
                entity = entity,
                name = o.str("name"),
                icon = o.str("icon")?.takeIf(ICON::matches),
                iconOff = o.str("icon_off")?.takeIf(ICON::matches),
                service = o.str("service")?.takeIf(SERVICE::matches),
                lit = o.str("lit"),
                tap = o.str("tap"),
                alarm = alarm,
                text = o.texts("text"),
                sources = o.sources("sources"),
            )
        }

        private fun row(e: JsonElement): FactRow? {
            val o = e as? JsonObject ?: return null
            val count = o.list("count").mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(ENTITY::matches) }
            val entity = o.entity("entity")
            if (entity == null && count.isEmpty()) return null
            return FactRow(
                name = o.str("name") ?: entity ?: "",
                entity = entity,
                count = count,
                attribute = o.str("attribute"),
                text = o.texts("text"),
                ok = (o["ok"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            )
        }

        private fun button(e: JsonElement): ButtonSpec? {
            val o = e as? JsonObject ?: return null
            val service = o.str("service")?.takeIf(SERVICE::matches)
            val icon = o.str("icon")?.takeIf(ICON::matches)
            val action = when {
                // Home Assistant's editor and side menu: nothing of it here.
                o.bool("edit") || o.bool("menu") -> return null
                o.bool("journal") -> ButtonAction.Journal
                // Never from a button: a lock, the alarm, or Home Assistant's own services (which reach anything).
                service != null && NEVER_TOUCHED.any(service::startsWith) -> ButtonAction.Elsewhere
                service != null -> {
                    val target = o["target"] as? JsonObject
                    val ids = when (val t = target?.get("entity_id")) {
                        is JsonPrimitive -> listOfNotNull(t.contentOrNull)
                        is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        else -> emptyList()
                    }
                    if (!ids.all(ENTITY::matches)) return null
                    ButtonAction.Service(service, ids, o["data"] as? JsonObject)
                }
                // A page of Home Assistant: left out, but its updates (the application's own screen).
                o.str("navigate")?.let(::homeAssistantPage) == true && icon != UPDATE_ICON -> return null
                else -> ButtonAction.Elsewhere
            }
            return ButtonSpec(o.str("name") ?: "", icon, action)
        }
    }
}

/** The icon of Home Assistant's updates: the one page of it the application still opens (its « Mises à jour » screen). */
internal const val UPDATE_ICON = "mdi:update"

/** Home Assistant's own pages (as the site filters them): settings, add-ons, tools, history, logbook, energy, profile, media, an editor. */
private val HA_PAGES = listOf("/config", "/hassio", "/developer-tools", "/history", "/logbook", "/energy", "/profile", "/media-browser")

internal fun homeAssistantPage(path: String): Boolean {
    val p = path.trim()
    val bare = p.substringBefore('?').trimEnd('/')
    if (HA_PAGES.any { bare == it || bare.startsWith("$it/") }) return true
    if (bare.endsWith("/edit") || Regex("[?&]edit=1(&|$)").containsMatchIn(p)) return true
    return false
}

/** Services a touch never calls, whatever a card says: a lock, the alarm, Home Assistant's own (which reach any entity). */
internal val NEVER_TOUCHED = listOf("lock.", "alarm_control_panel.", "homeassistant.")

private val PATH = Regex("^[a-z0-9-]{1,60}$")
private val ICON = Regex("^mdi:[a-z0-9-]{1,64}$")
internal val ENTITY = Regex("^[a-z_]+\\.[a-z0-9_]+$")
private val SERVICE = Regex("^[a-z_]+\\.[a-z0-9_]+$")

private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(200)
private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
private fun JsonObject.list(k: String): List<JsonElement> = (this[k] as? JsonArray)?.toList() ?: emptyList()
private fun JsonObject.entity(k: String): String? = str(k)?.takeIf(ENTITY::matches)
/** A dictionary of names, text to text, each held to 60 letters, 20 at most; anything else is left out. */
private fun JsonObject.sources(k: String): Map<String, String> {
    val o = this[k] as? JsonObject ?: return emptyMap()
    val out = LinkedHashMap<String, String>()
    for ((key, v) in o) {
        if (out.size >= MAX_SOURCES) break
        val real = key.take(MAX_NAME).takeIf { it.isNotBlank() } ?: continue
        val shown = (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(MAX_NAME)?.takeIf { it.isNotBlank() } ?: continue
        out.putIfAbsent(real, shown)
    }
    return out
}
private const val MAX_SOURCES = 20
private const val MAX_NAME = 60

private fun JsonObject.texts(k: String): Map<String, String> =
    (this[k] as? JsonObject)?.mapNotNull { (key, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { key to it.take(80) } }?.toMap() ?: emptyMap()
