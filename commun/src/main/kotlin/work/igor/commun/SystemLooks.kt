package work.igor.commun

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * What the system cards say, from the services' answers and the states:
 * pure, tried on the JVM. The wording is the wall's.
 */

/** How a figure looks: plain, fine, to watch, wrong, gone. */
enum class Level { None, Ok, Warn, Bad, Off }

/** A number as the wall writes it: a comma, thousands spaced; one decimal under 10 unless told. */
fun fr(v: Double?, digits: Int? = null): String {
    if (v == null || !v.isFinite()) return "—"
    val d = digits ?: if (abs(v) >= 10) 0 else 1
    val t = BigDecimal(v).setScale(d, RoundingMode.HALF_UP).toPlainString()
    val neg = t.startsWith("-")
    val body = t.removePrefix("-")
    val whole = body.substringBefore('.')
    val dec = body.substringAfter('.', "")
    val spaced = whole.reversed().chunked(3).joinToString(" ").reversed()
    val out = spaced + if (dec.isNotEmpty()) ",$dec" else ""
    return if (neg && out.any { it in '1'..'9' }) "-$out" else out
}

/** « 4 Mo », « 1,2 ko ». */
fun human(bytes: Double): String {
    if (bytes <= 0.0 || !bytes.isFinite()) return "0 o"
    val units = listOf("o", "ko", "Mo", "Go", "To")
    var b = bytes; var i = 0
    while (b >= 1000 && i < units.size - 1) { b /= 1000; i++ }
    return fr(b, if (b < 10 && i > 0) 1 else 0) + " " + units[i]
}

private fun two(n: Int) = n.toString().padStart(2, '0')
fun hhmm(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).let { "${two(it.hour)}:${two(it.minute)}" }

/** « 5 min », « 3 h », « 2 j ». */
fun duration(seconds: Double?): String {
    val s = seconds ?: return ""
    return when {
        s < 3600 -> "${(s / 60).roundToInt().coerceAtLeast(1)} min"
        s < 86400 -> "${(s / 3600).roundToInt()} h"
        else -> "${(s / 86400).roundToInt()} j"
    }
}

/** Since an ISO time (« 3 h »), as the wall says it; empty when unreadable. */
fun since(iso: String?, now: Long): String {
    val t = instantOf(iso?.let(::JsonPrimitive)) ?: return ""
    return duration(((now - t) / 1000.0).coerceAtLeast(60.0))
}

private val GONE_WORDS = setOf("unavailable", "unknown")
private fun Map<String, EntityState>.num(id: String?): Double? = id?.let(::get)?.state?.takeIf { it !in GONE_WORDS }?.toDoubleOrNull()?.takeIf { it.isFinite() }

// ----- Wi-Fi -----

sealed interface WifiLine {
    data class Ap(val name: String) : WifiLine
    data class Network(val ssid: String, val info: String) : WifiLine
    data class Device(val name: String, val ip: String, val bars: Int, val rates: String, val since: String) : WifiLine
    data class Note(val text: String) : WifiLine
}
data class WifiLook(val total: Int, val lines: List<WifiLine>, val empty: String?)

/** Signal bars, 0 to 4, as the wall draws them. */
fun bars(signal: Double?, weak: Int = -72): Int = when {
    signal == null -> 0
    signal >= -55 -> 4
    signal >= -65 -> 3
    signal >= weak -> 2
    else -> 1
}

fun wifiLook(card: WifiCard, result: JsonElement?): WifiLook {
    val d = result.asObject()
    val aps = d.objects("aps")
    if (aps.isEmpty()) return WifiLook(0, emptyList(), d.text("error", 200)?.let { "Indisponible : $it" } ?: "Lecture…")
    val out = mutableListOf<WifiLine>()
    var total = 0
    for (ap in aps) {
        if (aps.size > 1) out += WifiLine.Ap(ap.textOr("name", 60))
        ap.text("error", 200)?.let { out += WifiLine.Note("Injoignable : $it"); continue }
        for (radio in ap.objects("radios")) {
            val ssid = radio.textOr("ssid", 64)
            if (card.ssids != null && ssid !in card.ssids) continue
            val clients = radio.objects("clients")
            total += clients.size
            val channel = radio.number("channel")?.toInt()
            out += WifiLine.Network(ssid, listOfNotNull(radio.text("band", 20)?.takeIf { it.isNotBlank() }, channel?.let { "canal $it" },
                "${clients.size} appareil${if (clients.size > 1) "s" else ""}").joinToString(" · "))
            if (clients.isEmpty()) { out += WifiLine.Note("Personne."); continue }
            for (c in clients) {
                val mac = c.textOr("mac", 17).uppercase()
                val rx = c.number("rx"); val tx = c.number("tx")
                out += WifiLine.Device(
                    card.names[mac] ?: c.text("name", 60)?.takeIf { it.isNotBlank() } ?: mac,
                    c.textOr("ip", 45), bars(c.number("signal")),
                    if (rx != null || tx != null) "↓${fr(rx, 0)} ↑${fr(tx, 0)} Mb/s" else "",
                    duration(c.number("connected")),
                )
            }
        }
    }
    return WifiLook(total, out, null)
}

data class ScanRow(val ssid: String, val bssid: String, val where: String, val bars: Int, val security: String, val open: Boolean)
data class BandUse(val name: String, val channels: List<Pair<Int, Int>>)
data class ScanLook(val count: Int, val errors: List<String>, val bands: List<BandUse>, val rows: List<ScanRow>)

fun scanLook(result: JsonElement?): ScanLook {
    val d = result.asObject()
    val nets = mutableListOf<kotlinx.serialization.json.JsonObject>()
    val errors = mutableListOf<String>()
    for (ap in d.objects("aps")) {
        nets += ap.objects("networks").take(300)
        ap.text("error", 200)?.let { errors += "${ap.textOr("name", 60)} : $it" }
    }
    d.text("error", 200)?.let { errors += it }
    val bands = listOf("2,4 GHz" to (1..13).toList(), "5 GHz" to null).mapNotNull { (band, fixed) ->
        val here = nets.filter { it.text("band") == band && it.number("channel") != null }.map { it.number("channel")!!.toInt() }
        if (here.isEmpty()) return@mapNotNull null
        val chans = fixed ?: here.distinct().sorted()
        BandUse(band, chans.map { c -> c to here.count { it == c } })
    }
    val rows = nets.map { n ->
        val sec = n.textOr("security", 40)
        ScanRow(n.text("ssid", 64)?.takeIf { it.isNotBlank() } ?: "‹ caché ›", n.textOr("bssid", 17),
            listOfNotNull(n.text("band", 20)?.takeIf { it.isNotBlank() }, n.number("channel")?.let { "canal ${it.toInt()}" }).joinToString(" · "),
            bars(n.number("signal"), -75), sec, sec == "ouvert")
    }
    return ScanLook(nets.size, errors, bands, rows)
}

// ----- Who talks the most (the network map) -----

data class TalkerRow(val name: String, val value: String, val share: Float, val colour: Int)
data class TalkersLook(val rows: List<TalkerRow>, val empty: String?)

fun talkersLook(card: TalkersCard, result: JsonElement?): TalkersLook {
    val d = result.asObject()
    val nodes = d.objects("nodes")
    d.text("error", 200)?.takeIf { it.isNotBlank() }?.let { return TalkersLook(emptyList(), "Indisponible : $it") }
    if (nodes.isEmpty()) return TalkersLook(emptyList(), "Lecture…")
    val byId = nodes.associateBy { it.textOr("id", 100) }
    val vl = mutableListOf<String>()
    nodes.filter { it.text("kind") == "device" }.forEach { val v = it.text("vlan")?.ifBlank { null } ?: "autre"; if (v !in vl) vl += v }
    d.objects("vlans").forEach { v -> v.text("name")?.let { if (it !in vl) vl += it } }
    vl.sort()
    val edges = d.objects("edges").mapNotNull { e -> Triple(e.text("a") ?: return@mapNotNull null, e.text("b") ?: return@mapNotNull null, e.number("bytes") ?: 0.0) }
    if (card.byVlan) {
        fun vOf(id: String): String { val n = byId[id] ?: return ""; return when (n.text("kind")) { "device" -> n.text("vlan")?.ifBlank { null } ?: "autre"; "remote" -> "internet"; else -> "OPNsense" } }
        val out = mutableMapOf<String, Double>(); val inn = mutableMapOf<String, Double>()
        val count = nodes.filter { it.text("kind") == "device" }.groupingBy { it.text("vlan")?.ifBlank { null } ?: "autre" }.eachCount()
        for ((a, b, bytes) in edges) {
            val va = vOf(a); val vb = vOf(b)
            if (va == vb) continue
            out[va] = (out[va] ?: 0.0) + bytes; inn[vb] = (inn[vb] ?: 0.0) + bytes
        }
        val gw = d.objects("vlans").associate { it.textOr("name") to it.textOr("gateway", 45) }
        val max = vl.maxOfOrNull { (out[it] ?: 0.0) + (inn[it] ?: 0.0) }?.coerceAtLeast(1.0) ?: 1.0
        return TalkersLook(vl.mapIndexed { i, v ->
            val o = out[v] ?: 0.0; val n = inn[v] ?: 0.0
            TalkerRow(v + (gw[v]?.takeIf { it.isNotBlank() }?.let { "  $it" } ?: "") + " · ${count[v] ?: 0}", "↑${human(o)} ↓${human(n)}", ((o + n) / max).toFloat(), i)
        }, null)
    }
    val total = mutableMapOf<String, Double>()
    for ((a, b, bytes) in edges) for (id in listOf(a, b)) if (byId[id]?.text("kind") == "device") total[id] = (total[id] ?: 0.0) + bytes
    val ids = total.keys.sortedByDescending { total[it] }.take(card.limit)
    val max = ids.firstOrNull()?.let { total[it] }?.coerceAtLeast(1.0) ?: 1.0
    return TalkersLook(ids.map { id ->
        val n = byId.getValue(id)
        val ip = n.textOr("ip", 45)
        TalkerRow(card.names[ip] ?: n.text("name", 60)?.ifBlank { null } ?: ip, human(total.getValue(id)), (total.getValue(id) / max).toFloat(),
            vl.indexOf(n.text("vlan")?.ifBlank { null } ?: "autre").coerceAtLeast(0))
    }, if (ids.isEmpty()) "Personne ne parle." else null)
}

// ----- DNS -----

data class DnsEntry(val time: Long?, val timeText: String, val client: String, val name: String, val domain: String, val type: String,
    val status: String, val why: String, val rule: String, val ms: Double?, val cached: Boolean) {
    val key get() = "$timeText|$client|$domain|$type"
}
data class DnsRead(val entries: List<DnsEntry>, val error: String?)
data class DnsRow(val time: String, val who: String, val domain: String, val ms: String, val why: String?, val blocked: Boolean)
data class DnsLook(val summary: String, val chips: List<Pair<String, Int>>, val rows: List<DnsRow>, val empty: String?)

fun dnsEntries(result: JsonElement?): DnsRead {
    val d = result.asObject()
    val entries = d.objects("entries").take(500).mapNotNull { e ->
        val domain = e.text("domain", 255)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        DnsEntry(instantOf(e["time"]), e.textOr("time", 40), e.textOr("client", 45), e.textOr("name", 60), domain, e.textOr("type", 10),
            e.text("status", 20) ?: "ok", e.textOr("why", 80), e.textOr("rule", 120), e.number("ms"), e.flag("cached"))
    }
    return DnsRead(entries, d.text("error", 200)?.takeIf { it.isNotBlank() })
}

/** The newest lines first, each once, `keep` at most. */
fun dnsMerge(old: List<DnsEntry>, fresh: List<DnsEntry>, keep: Int): List<DnsEntry> =
    (fresh + old).distinctBy { it.key }.sortedByDescending { it.time ?: 0L }.take(keep)

fun dnsLook(card: DnsCard, lines: List<DnsEntry>, client: String?, now: Long, zone: ZoneId, paused: Boolean = false, error: String? = null): DnsLook {
    fun label(e: DnsEntry) = card.names[e.client] ?: e.name.ifBlank { e.client }
    val all = lines.filter { e -> val d = e.domain.lowercase(); card.hide.none { d == it || d.endsWith(".$it") } }
    val minute = all.filter { it.time != null && now - it.time < 60_000 }
    val blocked = minute.count { it.status == "blocked" }
    val summary = if (minute.isEmpty()) "" else "${minute.size} req/min · ${(100.0 * blocked / minute.size).roundToInt()} % bloquées"
    val count = all.groupingBy(::label).eachCount()
    val chips = count.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }.toMutableList()
    if (client != null && chips.none { it.first == client }) chips += client to (count[client] ?: 0)
    val rows = all.filter { client == null || label(it) == client }.take(card.rows).map { e ->
        DnsRow(
            e.time?.let { Instant.ofEpochMilli(it).atZone(zone).let { t -> "${two(t.hour)}:${two(t.minute)}:${two(t.second)}" } } ?: "",
            label(e), e.domain,
            if (e.cached) "cache" else e.ms?.let { "${fr(it, if (it < 10) 1 else 0)} ms" } ?: "",
            if (e.status in setOf("blocked", "rewritten", "allowed")) e.why.ifBlank { e.status } + (if (e.rule.isNotBlank()) " · ${e.rule}" else "") else null,
            e.status == "blocked",
        )
    }
    val empty = if (rows.isNotEmpty()) null else if (error != null) "AdGuard : $error" else if (paused) "En pause." else "Aucune requête."
    return DnsLook(summary, chips, rows, empty)
}

// ----- The router -----

data class Gateway(val text: String, val on: Boolean, val bad: Boolean)
data class Interface(val name: String, val down: String, val up: String, val share: Float)
data class NetLook(val down: String, val up: String?, val status: Pair<String, Level>?, val extras: List<Pair<String, Level>>, val gateways: List<Gateway>, val interfaces: List<Interface>)

private val GW_WORDS = mapOf("online" to "en ligne", "offline" to "hors ligne", "down" to "hors ligne", "none" to "en attente", "pending" to "en attente", "unknown" to "—", "unavailable" to "—")

/** A figure of the status line (« dhcp 34 baux », « passerelle online »), as the wall's status bar reads it. */
fun itemValue(states: Map<String, EntityState>, entity: String, good: List<String>? = null): Pair<String, Level> {
    val st = states[entity]
    if (st == null || st.state in GONE_WORDS) return "—" to Level.Off
    val v = st.state.toDoubleOrNull()
    if (v == null || !good.isNullOrEmpty()) {
        val ok = (good ?: listOf("on", "online", "up", "running", "ok", "healthy", "true")).map { it.lowercase() }
        return st.state to if (st.state.lowercase() in ok) Level.Ok else Level.Warn
    }
    val unit = st.unit ?: ""
    return when (unit) {
        "%" -> "${fr(v, if (v < 10 && v % 1 != 0.0) 1 else 0)} %" to (if (v >= 95) Level.Bad else if (v >= 80) Level.Warn else Level.None)
        "°C" -> "${v.roundToInt()}°" to Level.None
        else -> fr(v) + (if (unit.isNotEmpty()) " $unit" else "") to Level.None
    }
}

fun netLook(card: NetCard, states: Map<String, EntityState>): NetLook {
    val dn = states.num(card.down)?.times(card.scale)
    val up = card.up?.let { states.num(it)?.times(card.scale) }
    val status = card.status?.let { s -> val (t, l) = itemValue(states, s.entity, s.good); "${s.label} $t" to l }
    val extras = card.extras.map { x -> val (t, l) = itemValue(states, x.entity); (if (x.label != null) "${x.label} " else "") + t to l }
    val m = Regex("^(sensor\\.[a-z0-9_]*?_)interface_[a-z0-9_]+?_inbytes").find(card.down)
    val gateways = mutableListOf<Gateway>(); val ifs = mutableListOf<Interface>()
    if (m != null) {
        val prefix = m.groupValues[1]
        val ids = states.keys.filter { it.startsWith(prefix) }
        if (card.gateways) for (id in ids) {
            val g = Regex("^gateway_(.+)_status$").find(id.removePrefix(prefix)) ?: continue
            val name = g.groupValues[1].replace(Regex("_(dhcp|dhcp6|pppoe|static|gw|gateway)$"), "")
            val v = states[id]?.state?.lowercase() ?: "unavailable"
            val on = v == "online"
            val bad = !on && (id == card.status?.entity || v == "offline" || v == "down")
            gateways += Gateway("${if (on) "●" else "○"} $name ${GW_WORDS[v] ?: v}", on, bad)
        }
        if (card.interfaces) {
            val rows = ids.mapNotNull { id ->
                val f = Regex("^interface_(.+)_inbytes_kilobytes_per_second$").find(id.removePrefix(prefix)) ?: return@mapNotNull null
                val name = f.groupValues[1]
                if (name.lowercase() in card.exclude) return@mapNotNull null
                Triple(name.replace('_', ' '), (states.num(id) ?: 0.0) * card.scale, (states.num("${prefix}interface_${name}_outbytes_kilobytes_per_second") ?: 0.0) * card.scale)
            }.sortedByDescending { it.second + it.third }
            val max = rows.maxOfOrNull { it.second + it.third }?.coerceAtLeast(0.001) ?: 0.001
            rows.forEach { (n, d, u) -> ifs += Interface(n, fr(d, 1), fr(u, 1), ((d + u) / max).toFloat()) }
        }
    }
    return NetLook("↓ ${fr(dn, 1)}", card.up?.let { "↑ ${fr(up, 1)} ${card.unit}" }, status, extras, gateways, ifs)
}

// ----- Docker (Portainer), found by device in the registry -----

data class DockerAction(val label: String, val icon: String, val button: String, val danger: Boolean)
data class ContainerRow(val name: String, val up: Boolean, val word: String, val cpu: String, val memory: String, val memShare: Float,
    val info: String, val update: Boolean, val actions: List<DockerAction>, val entity: String)
data class DockerLook(val summary: String, val totals: List<Pair<String, String>>, val tools: List<DockerAction>, val rows: List<ContainerRow>, val hidden: String?, val empty: String?)

private val DOCKER_KINDS = listOf(
    "cpu" to Regex("(cpu_usage_total|utilisation_totale_du_processeur)(_\\d+)?$"),
    "memp" to Regex("(memory_usage_percentage|pourcentage_d_utilisation_de_la_memoire)(_\\d+)?$"),
    "mem" to Regex("(memory_usage|utilisation_de_la_memoire)(_\\d+)?$"),
    "state" to Regex("(_state|_etat)(_\\d+)?$"),
    "image" to Regex("_image(_\\d+)?$"),
    "started" to Regex("_started(_\\d+)?$"),
    "health" to Regex("(_health|_sante)(_\\d+)?$"),
)
private val DOCKER_BUTTONS = listOf(
    "pause" to Regex("_(pause_container|mettre_le_conteneur_en_pause)(_\\d+)?$"),
    "resume" to Regex("_(resume_container|reprendre_le_conteneur)(_\\d+)?$"),
    "restart" to Regex("_(restart_container|redemarrer_le_conteneur)(_\\d+)?$"),
    "recreate" to Regex("_(recreate_container|recreer_le_conteneur)(_\\d+)?$"),
    "kill" to Regex("_(kill_container|forcer_l_arret_du_conteneur)(_\\d+)?$"),
    "start" to Regex("_(start_container|demarrer_le_conteneur)(_\\d+)?$"),
    "stop" to Regex("_(stop_container|arreter_le_conteneur)(_\\d+)?$"),
)
private val DOCKER_WORDS = mapOf("running" to "en marche", "exited" to "arrêté", "paused" to "en pause", "restarting" to "redémarre", "created" to "créé", "dead" to "mort")

private fun sizeText(st: EntityState?): String {
    val v = st?.state?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return "—"
    return fr(v, if (v < 10) 1 else 0) + " " + (st.unit ?: "").replace(Regex("iB$|B$"), "")
}

fun dockerLook(card: DockerCard, registry: Registry, states: Map<String, EntityState>, now: Long): DockerLook {
    val boxes = mutableListOf<Pair<String, Map<String, String>>>()
    var endpoint: Map<String, String>? = null
    for ((dev, ids) in registry.devices()) {
        val box = mutableMapOf<String, String>()
        for (id in ids) {
            when {
                id.startsWith("sensor.") -> {
                    if (Regex("_containers_running$").containsMatchIn(id)) box["running"] = id
                    else if (Regex("_containers_stopped$").containsMatchIn(id)) box["stopped"] = id
                    else if (Regex("_container_disk_usage_total_size$").containsMatchIn(id)) box["containers"] = id
                    else if (Regex("_image_disk_usage_total_size$").containsMatchIn(id)) box["images"] = id
                    else if (Regex("_volume_disk_usage_total_size$").containsMatchIn(id)) box["volumes"] = id
                    else DOCKER_KINDS.firstOrNull { it.second.containsMatchIn(id) }?.let { box.putIfAbsent(it.first, id) }
                }
                id.startsWith("update.") -> box.putIfAbsent("update", id)
                id.startsWith("button.") -> when {
                    id.endsWith("_prune_unused_images") -> box["prune_images"] = id
                    id.endsWith("_prune_unused_volumes") -> box["prune_volumes"] = id
                    else -> DOCKER_BUTTONS.firstOrNull { it.second.containsMatchIn(id) }?.let { box.putIfAbsent(it.first, id) }
                }
            }
        }
        if (box.containsKey("running")) endpoint = box
        else if (box.containsKey("cpu") && box.containsKey("state")) boxes += (registry.deviceName(dev) ?: box.getValue("cpu").removePrefix("sensor.")) to box
    }
    val found = boxes.filter { it.first !in card.exclude }.sortedBy { it.first.lowercase() }
    val shown = if (card.showUnavailable) found else found.filter { (_, b) -> states[b["state"]]?.state?.lowercase()?.let { it !in GONE_WORDS } == true }
    val hidden = (found.size - shown.size).takeIf { it > 0 }?.let { if (it > 1) "$it anciens conteneurs masqués" else "1 ancien conteneur masqué" }
    var running = 0; var cpuSum = 0.0
    val rows = shown.map { (name, b) ->
        val st = states[b["state"]]?.state?.lowercase() ?: ""
        val up = st == "running"; val paused = st == "paused"
        if (up) running++
        val cpu = states.num(b["cpu"]); if (cpu != null) cpuSum += cpu
        val info = listOfNotNull(
            states[b["image"]]?.state?.takeIf { it.isNotBlank() && it != "unknown" }?.substringAfterLast('/'),
            if (up) since(states[b["started"]]?.state, now).takeIf { it.isNotEmpty() }?.let { "depuis $it" } else null,
            states[b["health"]]?.state?.takeIf { it.lowercase() !in setOf("unknown", "unavailable", "none", "") },
        ).joinToString(" · ")
        val acts = mutableListOf<DockerAction>()
        if (card.manage) {
            if (paused && b["resume"] != null) acts += DockerAction("reprendre", "mdi:play", b.getValue("resume"), false)
            else if (!up && b["start"] != null) acts += DockerAction("démarrer", "mdi:play", b.getValue("start"), false)
            if (up && b["pause"] != null) acts += DockerAction("mettre en pause", "mdi:pause", b.getValue("pause"), false)
            if (b["restart"] != null) acts += DockerAction(if (up) "redémarrer" else "démarrer", "mdi:restart", b.getValue("restart"), false)
            if (b["recreate"] != null) acts += DockerAction("recréer", "mdi:autorenew", b.getValue("recreate"), true)
            if (up && (b["stop"] ?: b["kill"]) != null) acts += DockerAction(if (b["stop"] != null) "arrêter" else "forcer l'arrêt", "mdi:stop-circle-outline", (b["stop"] ?: b["kill"])!!, true)
        }
        ContainerRow(name, up, DOCKER_WORDS[st] ?: st.ifBlank { "—" }, if (up) "${fr(cpu, 1)} %" else "—", sizeText(states[b["mem"]]),
            ((states.num(b["memp"]) ?: 0.0) / 100).toFloat().coerceIn(0f, 1f), info, card.manage && states[b["update"]]?.state == "on", acts, b.getValue("state"))
    }
    val ep = endpoint ?: emptyMap()
    val totals = if (!card.manage) emptyList() else listOf("running" to "en marche", "stopped" to "arrêtés", "containers" to "conteneurs", "images" to "images", "volumes" to "volumes")
        .mapNotNull { (k, label) -> val id = ep[k] ?: return@mapNotNull null
            (if (k == "running" || k == "stopped") states.num(id)?.roundToInt()?.toString() ?: "—" else sizeText(states[id])) to label }
    val tools = if (!card.manage) emptyList() else listOfNotNull(
        ep["prune_images"]?.let { DockerAction("nettoyer les images", "mdi:broom", it, true) },
        ep["prune_volumes"]?.let { DockerAction("nettoyer les volumes", "mdi:broom", it, true) },
    )
    return DockerLook(if (shown.isEmpty()) "" else "$running/${shown.size} · cpu ${fr(cpuSum, 1)} %", totals, tools, rows, hidden,
        if (shown.isEmpty()) "Aucun conteneur Portainer trouvé." else null)
}

// ----- Proxmox, found by device in the registry -----

data class Gauge(val text: String, val share: Float, val level: Level)
data class PveRow(val name: String, val tag: String, val since: String, val up: Boolean, val known: Boolean, val cpu: Gauge, val ram: Gauge, val extra: String, val node: Boolean, val entity: String?)
data class ProxmoxLook(val summary: String, val warn: Boolean, val rows: List<PveRow>, val storages: List<Pair<String, Gauge>>, val foot: String)

private val PVE = listOf(
    "cpu" to Regex("^sensor\\..*_(cpu_used|cpu_utilise)$"), "memp" to Regex("^sensor\\..*_(memory_used_percentage|memoire_utilisee_en_pourcentage)$"),
    "mem" to Regex("^sensor\\..*_(memory_used|memoire_utilisee)$"), "free" to Regex("^sensor\\..*_(memory_free|memoire_libre)$"),
    "disk" to Regex("^sensor\\..*_(disk_used_percentage|disque_utilise_en_pourcentage)$"), "boot" to Regex("^sensor\\..*_(last_boot|dernier_demarrage)$"),
    "status" to Regex("^binary_sensor\\..*_(status|etat)$"), "io" to Regex("^sensor\\..*_io_delay$"),
    "used" to Regex("^sensor\\..*_used_percentage$"), "health" to Regex("^sensor\\..*_health$"),
    "temp" to Regex("^sensor\\..*_temperature(_\\d+)?$"), "wear" to Regex("^sensor\\..*_wearout(_\\d+)?$"),
    "vms" to Regex("^sensor\\..*_virtual_machines_running$"), "failed" to Regex("^sensor\\..*_(failed_tasks|taches_echouees)$"),
)

private fun percent(v: Double?, text: String? = null): Gauge {
    val shown = text ?: if (v == null) "—" else "${fr(if (v < 10) (v * 10).roundToInt() / 10.0 else Math.round(v).toDouble(), if (v < 10 && v % 1 != 0.0) 1 else 0)} %"
    val level = when { v == null -> Level.None; v >= 95 -> Level.Bad; v >= 80 -> Level.Warn; else -> Level.Ok }
    return Gauge(shown, ((v ?: 0.0).toFloat()).coerceIn(0f, 100f), level)
}

fun proxmoxLook(registry: Registry, states: Map<String, EntityState>, now: Long): ProxmoxLook {
    class Box(val label: String, val kind: String, val vmid: Int, val ids: Map<String, String>)
    var node: Box? = null
    val guests = mutableListOf<Box>(); val storages = mutableListOf<Box>(); val pools = mutableListOf<Box>(); val disks = mutableListOf<Box>()
    for ((dev, ids) in registry.devices()) {
        val name = registry.deviceName(dev) ?: continue
        val box = mutableMapOf<String, String>()
        for (id in ids) PVE.firstOrNull { it.second.matches(id) }?.let { box.putIfAbsent(it.first, id) }
        if (box.isEmpty()) continue
        var m: MatchResult?
        when {
            Regex("^Node (.+)$").find(name).also { m = it } != null -> node = Box(m!!.groupValues[1], "node", 0, box)
            Regex("^(QEMU|LXC) (.+) \\((\\d+)\\)$").find(name).also { m = it } != null ->
                guests += Box(m!!.groupValues[2].lowercase(), if (m!!.groupValues[1] == "LXC") "ct" else "vm", m!!.groupValues[3].toInt(), box)
            Regex("^Storage (.+)$").find(name).also { m = it } != null -> storages += Box(m!!.groupValues[1].substringAfterLast('/'), "", 0, box)
            name.startsWith("ZFS") && Regex("^ZFS .*?(?:Pool )?(\\S+)$").find(name).also { m = it } != null -> pools += Box(m!!.groupValues[1], "", 0, box)
            Regex("^Disk [^:]+: (.+)$").find(name).also { m = it } != null -> disks += Box(m!!.groupValues[1], "", 0, box)
        }
    }
    guests.sortBy { it.vmid }
    val rows = (listOfNotNull(node) + guests).map { b ->
        val isNode = b === node
        val st = states[b.ids["status"]]
        val up = st == null || st.state in setOf("on", "running", "online")
        val u = states.num(b.ids["mem"]); val f = states.num(b.ids["free"])
        val memText = when { u == null -> null; f == null -> "${fr(u, 1)} G"; else -> "${fr(u, 1)}/${fr(u + f, if (u + f < 10) 1 else 0)} G" }
        val sn = since(states[b.ids["boot"]]?.state, now)
        PveRow(b.label, if (isNode) "hôte" else (if (b.kind == "ct") "ct " else "") + b.vmid,
            if (!up) "arrêtée" else if (sn.isNotEmpty()) (if (isNode) "démarré il y a " else "il y a ") + sn else "",
            up, st != null, percent(states.num(b.ids["cpu"])),
            percent(states.num(b.ids["memp"]) ?: if (u != null && f != null && u + f > 0) 100 * u / (u + f) else null, memText),
            if (isNode) b.ids["io"]?.let { "io ${fr(states.num(it), 1)} %" } ?: "" else b.ids["disk"]?.let { "disque ${(states.num(it) ?: 0.0).roundToInt()} %" } ?: "",
            isNode, b.ids["cpu"] ?: b.ids["status"])
    }
    var summary = ""; var warn = false
    node?.let { n ->
        val parts = mutableListOf<String>()
        if (n.ids["vms"] != null) parts += "${(states.num(n.ids["vms"]) ?: 0.0).roundToInt()} vm"
        val failed = states.num(n.ids["failed"])?.roundToInt() ?: 0
        if (failed > 0) { parts += "$failed tâche${if (failed > 1) "s" else ""} échouée${if (failed > 1) "s" else ""}"; warn = true }
        summary = parts.joinToString(" · ")
    }
    val foot = mutableListOf<String>()
    pools.forEach { b -> states[b.ids["health"]]?.let { h -> foot += "${b.label} ${if (h.state.uppercase() == "ONLINE") "en ligne" else h.state}" } }
    disks.forEach { b ->
        val t = states.num(b.ids["temp"]); val w = states.num(b.ids["wear"])
        if (t == null && w == null) return@forEach
        foot += b.label.replace(Regex("^Samsung SSD "), "").replace(Regex(" \\d+GB$"), "") +
            (t?.let { " ${it.roundToInt()}°" } ?: "") + (w?.let { " (usure ${it.roundToInt()} %)" } ?: "")
    }
    return ProxmoxLook(summary, warn, rows, storages.map { it.label to percent(states.num(it.ids["disk"] ?: it.ids["used"])) }, foot.joinToString(" · "))
}

