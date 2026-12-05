package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/*
 * The cards the wall draws and the application drew as « à venir » until
 * now (plan of 3 December, cartes de l'APK, point 2): the system's, the
 * wall's others, the bank's other pages, and Home Assistant's own simple
 * cards. Read as tolerantly as the others: without what it needs, a card
 * stays unknown (its title only).
 */

/** One of these cards; its rough height shares a view in two columns. */
sealed interface SiteCard : Card { val weight: Double get() = 1.6 }

/** custom:igor-camera-card: its picture, read again every few seconds while it shows. */
data class CameraCard(val entity: String, val title: String?, val seconds: Int) : SiteCard { override val weight get() = 1.8 }
/** custom:igor-notifications-card: what Home Assistant sent (nives.notifications). */
data class NotificationsCard(val title: String?, val limit: Int) : SiteCard { override val weight get() = 3.0 }
/** custom:igor-journal-card: Igor's last exchanges (nives.journal). */
data class JournalCard(val title: String?, val limit: Int) : SiteCard { override val weight get() = 3.0 }
/** custom:igor-news-card: a feed's newest headlines (nives.news, the card's own address). */
data class NewsCard(val title: String?, val url: String, val limit: Int) : SiteCard { override val weight get() = 2.6 }
/** custom:igor-wifi-card: who is on which Wi-Fi (nives.wifi_clients). */
data class WifiCard(val title: String?, val names: Map<String, String>, val ssids: List<String>?, val more: Go?, val seconds: Int) : SiteCard { override val weight get() = 2.6 }
/** custom:igor-wifi-scan-card: the networks around, when asked (nives.wifi_scan). */
data class WifiScanCard(val title: String?) : SiteCard { override val weight get() = 2.4 }
/** custom:igor-talkers-card: the busiest devices (nives.net_map). */
data class TalkersCard(val title: String?, val limit: Int, val more: Go?, val byVlan: Boolean, val names: Map<String, String>) : SiteCard
/** custom:igor-dns-card: AdGuard's queries (nives.dns_log). */
data class DnsCard(val title: String?, val rows: Int, val more: Go?, val hide: List<String>, val names: Map<String, String>, val blocked: Boolean) : SiteCard { override val weight get() = 3.0 }

data class NetStatus(val entity: String, val label: String, val good: List<String>?)
data class NetExtra(val entity: String, val label: String?)
/** custom:igor-net-card: a router's traffic, its curve, its gateways and interfaces. */
data class NetCard(
    val title: String?, val down: String, val up: String?, val scale: Double, val unit: String, val hours: Int,
    val status: NetStatus?, val extras: List<NetExtra>, val gateways: Boolean, val interfaces: Boolean, val exclude: List<String>,
) : SiteCard { override val weight get() = 2.6 }

/** custom:igor-docker-card and -manage-card: Portainer's containers, found by their device; `manage`: with their buttons. */
data class DockerCard(val title: String?, val exclude: List<String>, val manage: Boolean, val showUnavailable: Boolean) : SiteCard { override val weight get() = 2.8 }
/** custom:igor-proxmox-card: the host, its machines, its storage, found by their device. */
data class ProxmoxCard(val title: String?) : SiteCard { override val weight get() = 2.6 }
/** custom:igor-alarm-card: an alarm clock (Alarm Clocks), found by its device. */
data class AlarmClockCard(val device: String, val title: String?) : SiteCard { override val weight get() = 0.9 }
/** custom:igor-clock-card: the time, large, and the date. */
data object ClockCard : SiteCard { override val weight get() = 1.2 }

data class Glance(val entity: String, val name: String?, val unit: String?, val digits: Int?)
data class Watch(val entity: String, val states: List<String>, val text: String?)
data class Phrase(val entity: String, val text: String)
data class Dot(val entity: String, val name: String?)
/** custom:igor-standby-card: the time, a sentence on the house, a few figures, the lights as dots. */
data class StandbyCard(val glance: List<Glance>, val lights: List<Dot>, val watch: List<Watch>, val phrases: List<Phrase>, val calm: String?) : SiteCard { override val weight get() = 2.6 }

/** A button of the control card: a service on the card's entity, or on the ones it names. */
data class ControlButton(val icon: String?, val service: String, val entities: List<String>, val data: JsonObject?)
/** custom:igor-control-card: one thing and its buttons (a shutter, a vacuum). */
data class ControlCard(val entity: String, val name: String?, val icon: String?, val buttons: List<ControlButton>) : SiteCard { override val weight get() = 0.9 }

data class PlanRoom(val name: String?, val light: String?, val points: List<Pair<Double, Double>>, val height: Double?, val label: Pair<Double, Double>?)
data class PlanCover(val entity: String, val from: Pair<Double, Double>, val to: Pair<Double, Double>)
/** custom:igor-plan-card: the home as volumes, a room lit with its light. */
data class PlanCard(val rooms: List<PlanRoom>, val cover: PlanCover?, val height: Double) : SiteCard { override val weight get() = 3.0 }

enum class BankShow { Categories, Operations, Selected, Budgets, Accounts }
data class BankCategory(val name: String, val entity: String, val icon: String?, val option: String?, val budget: String?)
data class BankAccountRef(val name: String, val balance: String?, val transactions: String?)
/** custom:igor-bank-card, every mode but the overview ([BankCard]). */
data class BankModeCard(
    val show: BankShow, val title: String?,
    val entity: String? = null, val attribute: String? = null, val limit: Int = 50, val byDay: Boolean = true, val more: Go? = null,
    val categories: List<BankCategory> = emptyList(), val accounts: List<BankAccountRef> = emptyList(),
    val filter: String? = null, val operations: Go? = null, val hideZero: Boolean = true,
) : SiteCard { override val weight get() = 1.0 + (categories.size + accounts.size * 3) * 0.35 + if (show == BankShow.Operations) limit.coerceAtMost(12) * 0.35 else 0.0 }

data class EntityRow(val entity: String, val name: String?, val icon: String?)
/** Home Assistant's « entities »: one line each, switched or set where it can be. */
data class EntitiesCard(val title: String?, val rows: List<EntityRow>) : SiteCard { override val weight get() = 0.5 + rows.size * 0.45 }
/** Home Assistant's « tile », with its options to choose (select-options). */
data class HaTileCard(val entity: String, val name: String?, val icon: String?, val selectOptions: Boolean) : SiteCard { override val weight get() = if (selectOptions) 1.4 else 0.8 }
/** Home Assistant's « markdown »: titles, bold, lists, links; never HTML. */
data class MarkdownCard(val title: String?, val text: String) : SiteCard { override val weight get() = 0.6 + text.lines().size * 0.2 }

/** Null when malformed (then unknown), or when the type is not one of these. */
internal fun readSite(type: String, o: JsonObject): Card? = when (type) {
    "custom:igor-camera-card" -> CameraCard(o.ent("entity")?.takeIf { it.startsWith("camera.") || it.startsWith("image.") } ?: return null, o.text("title", 200), ((o.number("interval") ?: 10.0).toInt()).coerceIn(5, 60))
    "custom:igor-notifications-card" -> NotificationsCard(o.text("title", 200), ((o.number("limit") ?: 30.0).toInt()).coerceIn(1, 200))
    "custom:igor-journal-card" -> JournalCard(o.text("title", 200), ((o.number("limit") ?: 30.0).toInt()).coerceIn(1, 200))
    "custom:igor-news-card" -> NewsCard(o.text("title", 200), o.text("url", 2000)?.takeIf { it.isNotBlank() } ?: return null, ((o.number("limit") ?: 15.0).toInt()).coerceIn(1, 50))
    "custom:igor-wifi-card" -> WifiCard(o.text("title", 200), o.names("names"), (o["ssids"] as? JsonArray)?.let { o.strings("ssids", 64) }, o.go("more"), ((o.number("interval") ?: 15.0).toInt()).coerceIn(15, 300))
    "custom:igor-wifi-scan-card" -> WifiScanCard(o.text("title", 200))
    "custom:igor-talkers-card" -> TalkersCard(o.text("title", 200), ((o.number("limit") ?: 8.0).toInt()).coerceIn(3, 30), o.go("more"), o.text("by") == "vlan", o.names("names"))
    "custom:igor-dns-card" -> DnsCard(o.text("title", 200), ((o.number("rows") ?: 60.0).toInt()).coerceIn(5, 300), o.go("more"),
        o.strings("hide", 120).map { it.lowercase().trimStart('.') }.filter { it.isNotBlank() }, o.names("names"), o.flag("blocked"))
    "custom:igor-net-card" -> netCard(o)
    "custom:igor-docker-card" -> DockerCard(o.text("title", 200), o.strings("exclude", 100), false, o.flag("show_unavailable"))
    "custom:igor-docker-manage-card" -> DockerCard(o.text("title", 200), o.strings("exclude", 100), true, false)
    "custom:igor-proxmox-card" -> ProxmoxCard(o.text("title", 200))
    "custom:igor-alarm-card" -> AlarmClockCard(o.text("device_id", 64)?.takeIf { DEVICE_ID.matches(it) } ?: return null, o.text("title", 100))
    "custom:igor-clock-card" -> ClockCard
    "custom:igor-standby-card" -> StandbyCard(
        glance = o.objects("glance").mapNotNull { g -> g.ent("entity")?.let { Glance(it, g.text("name", 60), g.text("unit", 20), g.number("digits")?.toInt()?.coerceIn(0, 3)) } }.take(8),
        lights = o.objects("lights").mapNotNull { g -> g.ent("entity")?.let { Dot(it, g.text("name", 60)) } }.take(16),
        watch = o.objects("watch").mapNotNull { w ->
            val e = w.ent("entity") ?: return@mapNotNull null
            val states = when (val s = w["state"]) { is JsonArray -> s.mapNotNull { (it as? JsonPrimitive)?.content }; is JsonPrimitive -> listOf(s.content); else -> emptyList() }
            if (states.isEmpty()) null else Watch(e, states, w.text("text", 200))
        }.take(16),
        phrases = o.objects("phrases").mapNotNull { p -> p.ent("entity")?.let { Phrase(it, p.text("text", 200) ?: "{}") } }.take(8),
        calm = o.text("calm", 200),
    )
    "custom:igor-control-card" -> {
        val entity = o.ent("entity") ?: return null
        ControlCard(entity, o.text("name", 80), o.text("icon", 70)?.takeIf(ICON_ID::matches), o.objects("buttons").mapNotNull { controlButton(it, entity) }.take(6))
    }
    "custom:igor-plan-card" -> planCard(o)
    "entities" -> {
        val rows = (o["entities"] as? JsonArray ?: return null).mapNotNull { e ->
            when (e) {
                is JsonPrimitive -> e.content.takeIf(ENTITY::matches)?.let { EntityRow(it, null, null) }
                is JsonObject -> e.ent("entity")?.let { EntityRow(it, e.text("name", 80), e.text("icon", 70)?.takeIf(ICON_ID::matches)) }
                else -> null
            }
        }.take(30)
        if (rows.isEmpty()) null else EntitiesCard(o.text("title", 200), rows)
    }
    "tile" -> HaTileCard(o.ent("entity") ?: return null, o.text("name", 80), o.text("icon", 70)?.takeIf(ICON_ID::matches),
        o.objects("features").any { it.text("type") == "select-options" })
    "markdown" -> MarkdownCard(o.text("title", 200), o.text("content", 20_000) ?: return null)
    "history-graph" -> {
        val series = (o["entities"] as? JsonArray)?.mapNotNull { e ->
            when (e) {
                is JsonPrimitive -> e.content.takeIf(ENTITY::matches)?.let { HistorySeries(it, null, null) }
                is JsonObject -> e.ent("entity")?.let { HistorySeries(it, e.text("name", 80), null) }
                else -> null
            }
        } ?: return null
        if (series.isEmpty()) null else HistoryCard(o.text("title", 200), series.take(8), ((o.number("hours_to_show") ?: 24.0).toInt()).coerceIn(1, 2160))
    }
    // Le schéma du réseau et la carte du monde : CartesReseau.kt.
    else -> readNetworkMaps(type, o)
}

/** The bank card's other modes; null for the overview (read by [readMore]) or when malformed. */
internal fun readBankMode(o: JsonObject): Card? {
    val show = when (o.text("show")) {
        "categories" -> BankShow.Categories; "operations" -> BankShow.Operations; "selected" -> BankShow.Selected
        "budgets" -> BankShow.Budgets; "accounts" -> BankShow.Accounts; else -> return null
    }
    val categories = o.objects("categories").mapNotNull { k ->
        val e = k.ent("entity") ?: return@mapNotNull null
        BankCategory(k.text("name", 80) ?: e, e, k.text("icon", 70)?.takeIf(ICON_ID::matches), k.text("option", 100), k.ent("budget"))
    }.take(40)
    val accounts = o.objects("accounts").mapNotNull { a ->
        val b = a.ent("balance"); val t = a.ent("transactions")
        if (b == null && t == null) null else BankAccountRef(a.text("name", 80) ?: (b ?: t!!), b, t)
    }.take(12)
    val card = BankModeCard(
        show, o.text("title", 200), entity = o.ent("entity"), attribute = o.text("attribute", 60)?.takeIf { Regex("^[a-z0-9_]{1,60}$").matches(it) },
        limit = ((o.number("limit") ?: 50.0).toInt()).coerceIn(1, 200), byDay = (o["by_day"] as? JsonPrimitive)?.content != "false",
        more = o.go("more"), categories = categories, accounts = accounts, filter = o.ent("filter"), operations = o.go("operations"),
        hideZero = (o["hide_zero"] as? JsonPrimitive)?.content != "false",
    )
    val enough = when (show) {
        BankShow.Categories -> categories.isNotEmpty()
        BankShow.Operations, BankShow.Selected -> card.entity != null
        BankShow.Budgets -> card.entity != null || categories.isNotEmpty()
        BankShow.Accounts -> accounts.any { it.transactions != null }
    }
    return if (enough) card else null
}

private fun netCard(o: JsonObject): NetCard? {
    val status = when (val s = o["status"]) {
        is JsonPrimitive -> s.content.takeIf(ENTITY::matches)?.let { NetStatus(it, "passerelle", null) }
        is JsonObject -> s.ent("entity")?.let { NetStatus(it, s.text("label", 40) ?: "passerelle", (s["good"] as? JsonArray)?.let { _ -> s.strings("good", 40) }) }
        else -> null
    }
    val on = { k: String -> o[k] != null && (o[k] as? JsonPrimitive)?.content != "false" }
    return NetCard(
        title = o.text("title", 200), down = o.ent("down") ?: return null, up = o.ent("up"),
        scale = o.number("scale") ?: 0.008, unit = o.text("unit", 20) ?: "Mb/s", hours = ((o.number("hours") ?: 1.0).toInt()).coerceIn(1, 168),
        status = status, extras = o.objects("extras").mapNotNull { x -> x.ent("entity")?.let { NetExtra(it, x.text("label", 40)) } }.take(6),
        gateways = on("gateways"), interfaces = on("interfaces"),
        exclude = if (o["exclude"] is JsonArray) o.strings("exclude", 60).map { it.lowercase() } else listOf("loopback", "wan"),
    )
}

private fun planCard(o: JsonObject): PlanCard? {
    fun pt(e: JsonElement?): Pair<Double, Double>? {
        val a = e as? JsonArray ?: return null
        if (a.size != 2) return null
        val x = (a[0] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() } ?: return null
        val y = (a[1] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() } ?: return null
        return x to y
    }
    val rooms = o.objects("rooms").mapNotNull { r ->
        val pts = (r["points"] as? JsonArray)?.map { pt(it) ?: return@mapNotNull null } ?: return@mapNotNull null
        if (pts.size < 3) null else PlanRoom(r.text("name", 40), r.ent("light")?.takeIf { it.startsWith("light.") || it.startsWith("switch.") }, pts.take(64), r.number("height"), pt(r["label"]))
    }.take(30)
    if (rooms.isEmpty()) return null
    val cover = (o["cover"] as? JsonObject)?.let { c -> c.ent("entity")?.let { e -> val f = pt(c["from"]); val t = pt(c["to"]); if (f != null && t != null) PlanCover(e, f, t) else null } }
    return PlanCard(rooms, cover, (o.number("height") ?: 70.0).coerceIn(1.0, 10_000.0))
}

private fun controlButton(b: JsonObject, entity: String): ControlButton? {
    val service = b.text("service", 80)?.takeIf(SERVICE_ID::matches) ?: return null
    // Never from a button: a lock, the alarm, Home Assistant's own services.
    if (NEVER_TOUCHED.any(service::startsWith)) return null
    val target = when (val t = (b["target"] as? JsonObject)?.get("entity_id")) {
        is JsonPrimitive -> listOf(t.content)
        is JsonArray -> t.mapNotNull { (it as? JsonPrimitive)?.content }
        else -> listOf(entity)
    }
    if (target.isEmpty() || !target.all(ENTITY::matches)) return null
    return ControlButton(b.text("icon", 70)?.takeIf(ICON_ID::matches), service, target.take(10), b["data"] as? JsonObject)
}

private val ICON_ID = Regex("^mdi:[a-z0-9-]{1,64}$")
private val SERVICE_ID = Regex("^[a-z_]+\\.[a-z0-9_]+$")
private val DEVICE_ID = Regex("^[A-Za-z0-9_-]{1,64}$")

private fun JsonObject.ent(k: String): String? = text(k, 200)?.takeIf(ENTITY::matches)
private fun JsonObject.go(k: String): Go? = text(k, 200)?.let(::goTo)
/** A dictionary of names (MAC or address → name), 100 at most, MAC keys in capitals as the services write them. */
private fun JsonObject.names(k: String): Map<String, String> = (this[k] as? JsonObject)?.entries?.take(100)?.mapNotNull { (key, v) ->
    val name = (v as? JsonPrimitive)?.content?.take(60) ?: return@mapNotNull null
    (if (Regex("^[0-9a-fA-F:]{17}$").matches(key)) key.uppercase() else key.take(60)) to name
}?.toMap() ?: emptyMap()
