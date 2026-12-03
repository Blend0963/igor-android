package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * The wall's cards drawn natively since croquis 53: energy, bank (its
 * overview), music, security, history. Read as tolerantly as the others: a
 * card without what it needs stays « à venir » (Card.Unknown).
 */

/** Where a card leads: another board of the site, or a page of the board one is on. */
sealed interface Go {
    data class Board(val name: String, val view: String?) : Go
    data class View(val path: String) : Go
}

/** custom:igor-energy-card: the power now. */
data class EnergyCard(val entity: String, val title: String?) : Card

data class BankAccount(val name: String, val balance: String)
data class BankLink(val name: String, val icon: String?, val go: Go)

/** custom:igor-bank-card, show: overview (the other modes are not drawn here yet). */
data class BankCard(
    val title: String?,
    val total: String?,
    val accounts: List<BankAccount>,
    val spent: String?,
    val income: String?,
    val budgets: String?,
    val links: List<BankLink>,
) : Card

/** A favourite of the music card: played as is, the site accepting only a favourite its views list. */
data class Favorite(val name: String, val mediaId: String, val mediaType: String, val icon: String?)

/** custom:igor-music-card: the first player first; its favourites, played on the chosen player. */
data class MusicCard(val title: String?, val players: List<String>, val favorites: List<Favorite> = emptyList()) : Card

/** custom:igor-security-card: the alarm read only (disarming has its own screen), the camera's privacy. */
data class SecurityCard(val title: String?, val alarm: String, val active: String?, val privacy: String?) : Card

data class HistorySeries(val entity: String, val name: String?, val color: Long?)

/** custom:igor-history-card (and Home Assistant's history-graph): its lines over the last `hours`. */
data class HistoryCard(val title: String?, val series: List<HistorySeries>, val hours: Int = 24) : Card

/** Null when malformed (then « à venir »), or when the type is not one of these. */
internal fun readMore(type: String, o: JsonObject): Card? = when (type) {
    "custom:igor-energy-card" -> EnergyCard(o.ent("entity") ?: return null, o.s("title"))
    "custom:igor-bank-card" -> if ((o.s("show") ?: "overview") != "overview") readBankMode(o) else BankCard(
        title = o.s("title"),
        total = o.ent("total"),
        accounts = o.arr("accounts").mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            val b = a.ent("balance") ?: return@mapNotNull null
            BankAccount(a.s("name") ?: b, b)
        },
        spent = o.ent("spent"),
        income = o.ent("income"),
        budgets = o.ent("budgets"),
        links = o.arr("links").mapNotNull(::link),
    )
    "custom:igor-music-card" -> {
        val players = (o["players"] as? JsonArray ?: return null).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(ENTITY::matches) }
        if (players.isEmpty()) null else MusicCard(o.s("title"), players.take(8), o.arr("favorites").mapNotNull(::favorite).take(24))
    }
    "custom:igor-sound-card" -> readSound(o)
    "custom:igor-security-card" -> SecurityCard(o.s("title"), o.ent("alarm") ?: return null, o.ent("active"), o.ent("privacy"))
    "custom:igor-history-card" -> {
        val series = o.arr("entities").mapNotNull { e ->
            when (e) {
                is JsonPrimitive -> e.contentOrNull?.takeIf(ENTITY::matches)?.let { HistorySeries(it, null, null) }
                is JsonObject -> e.ent("entity")?.let { HistorySeries(it, e.s("name"), e.s("color")?.let(::hexColor)) }
                else -> null
            }
        }
        if (series.isEmpty()) null else HistoryCard(o.s("title"), series.take(8), ((o["hours"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 24).coerceIn(1, 2160))
    }
    else -> readSite(type, o)
}

private val VIEW_PATH = Regex("^[a-z0-9-]{1,60}$")
private val BOARD_NAME = Regex("^igor-[a-z0-9-]{1,40}$")
private val ICON_NAME = Regex("^mdi:[a-z0-9-]{1,64}$")

/** A link of the bank card: a dashboard of the site, or a page (« depenses », « /igor-x/vue »). Anything else is left out. */
private fun link(e: JsonElement): BankLink? {
    val o = e as? JsonObject ?: return null
    val name = o.s("name") ?: return null
    val icon = o.s("icon")?.takeIf(ICON_NAME::matches)
    val board = o.s("dashboard")
    val go = when {
        board != null -> if (BOARD_NAME.matches(board)) Go.Board(board, o.s("view")?.takeIf(VIEW_PATH::matches)) else return null
        else -> goTo(o.s("navigate") ?: return null) ?: return null
    }
    return BankLink(name, icon, go)
}

/** « depenses » (a page of this board) or « /igor-pc » / « /igor-pc/maison » (another board). */
fun goTo(path: String): Go? {
    if (VIEW_PATH.matches(path)) return Go.View(path)
    val parts = path.removePrefix("/").split('/')
    if (!path.startsWith("/") || parts.size > 2 || !BOARD_NAME.matches(parts[0])) return null
    val view = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
    if (view != null && !VIEW_PATH.matches(view)) return null
    return Go.Board(parts[0], view)
}

/**
 * A favourite, exactly as written (the site compares it to its own reading):
 * a name and an id (300 characters at most, never cut), a type (« music » by
 * default). Anything else, the favourite is left out, not the card.
 */
private fun favorite(e: JsonElement): Favorite? {
    val o = e as? JsonObject ?: return null
    val name = o.s("name")?.takeIf { it.isNotBlank() } ?: return null
    val id = (o["media_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() && it.length <= 300 } ?: return null
    val type = when (val t = o["media_type"]) {
        null, is JsonNull -> "music"
        is JsonPrimitive -> t.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() && it.length <= 100 } ?: return null
        else -> return null
    }
    return Favorite(name, id, type, o.s("icon")?.takeIf(ICON_NAME::matches))
}

private fun hexColor(c: String): Long? = if (Regex("^#[0-9a-fA-F]{6}$").matches(c)) 0xFF000000L or c.substring(1).toLong(16) else null

private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(200)
private fun JsonObject.ent(k: String): String? = s(k)?.takeIf(ENTITY::matches)
private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray)?.toList() ?: emptyList()

/** The entities the new cards name (to be watched and read). */
internal fun moreEntities(c: Card): List<String> = when (c) {
    is EnergyCard -> listOf(c.entity)
    is BankCard -> listOfNotNull(c.total, c.spent, c.income, c.budgets) + c.accounts.map { it.balance }
    is MusicCard -> c.players
    is SoundCard -> listOf(c.volume, c.bluetooth, c.pair, c.disconnect, c.device)
    is SecurityCard -> listOfNotNull(c.alarm, c.active, c.privacy)
    is HistoryCard -> c.series.map { it.entity }
    else -> emptyList()
}

// ----- What each card says, from the states: pure, tried on the JVM. -----

private val GONE_STATES = setOf("unavailable", "unknown")
private fun EntityState?.number(): Double? = this?.state?.takeIf { it !in GONE_STATES }?.toDoubleOrNull()?.takeIf { it.isFinite() }
private fun EntityState.attrNumber(k: String): Double? = (attributes[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
private fun EntityState.attrText(k: String): String? = (attributes[k] as? JsonPrimitive)?.takeIf { it.isString }?.content

object Money {
    /** Whole euros, spaced as French: « 2 431 € », « -120 € »; « — » when unknown. */
    fun euros(v: Double?): String {
        if (v == null || !v.isFinite()) return "—"
        val n = v.roundToLong()
        val spaced = abs(n).toString().reversed().chunked(3).joinToString(" ").reversed()
        return (if (n < 0) "-" else "") + spaced + " €"
    }
}

data class BankSummary(
    val total: String,
    val negative: Boolean,
    /** « ce mois · dépensé 1 120 € · reçu 2 300 € », or null when neither is known. */
    val month: String?,
    val accounts: List<Pair<String, String>>,
    /** « Il reste 120 € · 280 / 400 € », or null. */
    val budgets: String?,
)

fun bankSummary(c: BankCard, states: Map<String, EntityState>): BankSummary {
    val total = c.total?.let { states[it].number() }
    val spent = c.spent?.let { states[it].number() }
    val income = c.income?.let { states[it].number() }
    val month = listOfNotNull(spent?.let { "dépensé ${Money.euros(it)}" }, income?.let { "reçu ${Money.euros(it)}" })
        .takeIf { it.isNotEmpty() }?.let { (listOf("ce mois") + it).joinToString(" · ") }
    val budgets = c.budgets?.let(states::get)?.let { b ->
        val tb = b.attrNumber("total_budget") ?: 0.0
        val ts = b.attrNumber("total_spent_budgeted") ?: 0.0
        when {
            tb <= 0 -> "Aucun budget"
            tb - ts >= 0 -> "Il reste ${Money.euros(tb - ts)} · ${Words.number(ts.roundToLong().toDouble())} / ${Money.euros(tb)}"
            else -> "Budget dépassé de ${Money.euros(ts - tb)} · ${Words.number(ts.roundToLong().toDouble())} / ${Money.euros(tb)}"
        }
    }
    return BankSummary(
        total = Money.euros(total),
        negative = total != null && total < 0,
        month = month,
        accounts = c.accounts.map { it.name to Money.euros(states[it.balance].number()) },
        budgets = budgets,
    )
}

/** « 450 W » (whole watts; a kilowatt keeps one decimal); « — » when unknown. */
fun energyNow(c: EnergyCard, states: Map<String, EntityState>): String {
    val s = states[c.entity]
    val v = s.number() ?: return "—"
    val unit = s?.unit ?: "W"
    return if (unit == "W") "${Words.number(v.roundToLong().toDouble())} W" else "${Words.number(v)} $unit"
}

data class NowPlaying(val player: String, val who: String, val title: String, val detail: String, val playing: Boolean, val volume: Float?, val gone: Boolean)

fun nowPlaying(player: String, s: EntityState?): NowPlaying {
    if (s == null || s.state in GONE_STATES) return NowPlaying(player, s?.name ?: player, "injoignable", "", false, null, true)
    val playing = s.state == "playing"
    return NowPlaying(
        player = player,
        who = "${s.name} · ${STATE_WORDS[s.state] ?: s.state}",
        title = s.attrText("media_title") ?: if (playing) "lecture" else "rien en cours",
        detail = listOfNotNull(s.attrText("media_artist"), s.attrText("media_album_name")).joinToString(" · "),
        playing = playing,
        volume = s.attrNumber("volume_level")?.let { (it * 100).toFloat().coerceIn(0f, 100f) },
        gone = false,
    )
}

enum class MusicButton(val service: String) {
    Previous("media_player.media_previous_track"), PlayPause("media_player.media_play_pause"), Next("media_player.media_next_track"),
}

fun musicCall(player: String, b: MusicButton) = ServiceCall(b.service, player)

/** A favourite on the chosen player: the id and the type, nothing else (the site refuses what is not a favourite). */
fun favoriteCall(player: String, fav: Favorite) = ServiceCall(
    "media_player.play_media", player,
    JsonObject(mapOf("media_content_id" to JsonPrimitive(fav.mediaId), "media_content_type" to JsonPrimitive(fav.mediaType))),
)

/** The volume, 0 to 100 on the screen, 0 to 1 for the house; shown at once. */
fun volumeCall(player: String, percent: Float): ServiceCall {
    val level = percent.roundToInt().coerceIn(0, 100) / 100.0
    return ServiceCall("media_player.volume_set", player, JsonObject(mapOf("volume_level" to JsonPrimitive(level))),
        Aim(attributes = mapOf("volume_level" to JsonPrimitive(level))))
}

enum class AlarmLevel { Off, Armed, Alert, Unknown }

data class SecurityLook(
    val level: AlarmLevel,
    val word: String,
    val detail: String,
    /** « caméra privée » / « caméra active », or null without one. */
    val camera: String?,
    /** Turning the camera private stops the watching: asked first (turning it back on is not). */
    val cameraConfirm: Boolean = false,
    /** The camera's switch, the only call this card makes. */
    val cameraCall: ServiceCall?,
)

fun securityLook(c: SecurityCard, states: Map<String, EntityState>): SecurityLook {
    val a = states[c.alarm]
    val on = a != null && a.state !in setOf("off", "disarmed", "unavailable", "unknown")
    val alert = states[c.active ?: ""]?.state == "on" || a?.state == "triggered"
    val (level, word, detail) = when {
        a == null -> Triple(AlarmLevel.Unknown, "—", "alarme introuvable")
        // Never « disarmed » when it does not answer: a central offline is no safe house.
        a.state in GONE_STATES -> Triple(AlarmLevel.Unknown, "INJOIGNABLE", "l'alarme ne répond pas")
        // The entry delay: someone is in, the alarm is about to ring.
        a.state == "pending" -> Triple(AlarmLevel.Alert, "DÉLAI D'ENTRÉE", "désarmer avec le code")
        alert -> Triple(AlarmLevel.Alert, "INTRUSION", "désarmer avec le code")
        on -> Triple(AlarmLevel.Armed, "ARMÉE", "désarmer : avec le code, dans les réglages")
        else -> Triple(AlarmLevel.Off, "DÉSARMÉE", "prête à être armée")
    }
    val p = c.privacy?.let(states::get)
    val switchable = p != null && p.domain in setOf("switch", "input_boolean") && p.state !in GONE_STATES
    return SecurityLook(
        level, word, detail,
        camera = p?.let { if (it.state == "on") "caméra privée" else if (it.state in GONE_STATES) "caméra injoignable" else "caméra active" },
        cameraConfirm = switchable && p!!.state != "on",
        cameraCall = if (switchable) ServiceCall("${p!!.domain}.toggle", p.entityId, aim = Aim(if (p.state == "on") "off" else "on")) else null,
    )
}

/** Each line's name and its last value (« ↓ » → « 312,4 Mbit/s »). */
fun historyNow(c: HistoryCard, states: Map<String, EntityState>): List<Pair<String, String>> = c.series.map { sr ->
    val s = states[sr.entity]
    val name = sr.name ?: s?.name ?: sr.entity
    val v = s.number()
    name to if (v == null) "—" else Words.value(s!!.state, s.unit)
}
