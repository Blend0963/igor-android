package work.igor.commun

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * What the wall's other cards say (journal, news, notifications, alarm
 * clock, clock, standby, the curves): pure, tried on the JVM.
 */

private fun two(n: Int) = n.toString().padStart(2, '0')
private fun sameDay(a: Long, b: Long, zone: ZoneId) = Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
private fun dayMonth(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).let { "${two(it.dayOfMonth)}/${two(it.monthValue)}" }

// ----- The journal -----

data class JournalRow(val time: String, val words: String, val answer: String?, val badge: String, val level: Level, val chips: List<String>, val failures: List<String>)
data class JournalLook(val rows: List<JournalRow>, val today: Triple<String, String, String>, val empty: String?)

/** Entity ids written as their names, Home Assistant's words in Igor's. */
private fun nice(t: String, states: Map<String, EntityState>): String = t
    .replace(Regex("\\b([a-z_]+\\.[a-z0-9_]+)\\b")) { m -> states[m.value]?.let { s -> s.name.takeIf { it != s.entityId } } ?: m.value }
    .replace(Regex("\\d{4}-\\d\\d-\\d\\dT[\\d:.]+(Z|[+-]\\d\\d:\\d\\d)?"), "activée")
    .replace(Regex("\\bturn[ _]on\\b"), "allumé").replace(Regex("\\bturn[ _]off\\b"), "éteint")

fun journalLook(result: JsonElement?, states: Map<String, EntityState>, now: Long, zone: ZoneId): JournalLook {
    val entries = result.asObject().objects("entries").takeLast(200)
    val rows = entries.reversed().map { e ->
        val trace = e.objects("trace")
        val failed = trace.filter { (it.text("detail") ?: "").contains("échec") }
        val online = trace.any { it.text("where") == "online" && it.text("step") != "destinataire" && it.number("ms") != null }
        val total = trace.sumOf { it.number("ms") ?: 0.0 }
        val level = if (failed.isNotEmpty()) Level.Bad else if (online) Level.Warn else Level.Ok
        JournalRow(
            time = instantOf(e["at"], zone)?.let { hhmm(it, zone) } ?: "",
            words = e.textOr("words", 500),
            answer = e.text("answer", 2000)?.takeIf { it.isNotBlank() && !e.flag("silent") },
            badge = (if (failed.isNotEmpty()) "échec" else if (online) "en ligne" else "local") + if (total > 0) " · ${fr(total / 1000, 1)} s" else "",
            level = level,
            chips = e.strings("done", 200).map { nice(it, states) },
            failures = failed.map { nice((it.text("detail") ?: "").replace(Regex(" · échec$"), ""), states) + " · échec" },
        )
    }
    var n = 0; var localOnly = 0; var sum = 0.0; var count = 0
    for (e in entries) {
        val at = instantOf(e["at"], zone) ?: continue
        if (!sameDay(at, now, zone)) continue
        n++
        var online = false
        for (s in e.objects("trace")) {
            if (s.text("where") == "online") online = true
            if (s.text("step") == "local") s.number("ms")?.let { sum += it; count++ }
        }
        if (!online) localOnly++
    }
    return JournalLook(rows, Triple("$n", "$localOnly", if (count > 0) "${fr(sum / count / 1000, 1)} s" else "—"),
        if (rows.isEmpty()) "Aucun échange pour l'instant." else null)
}

// ----- The news -----

data class NewsRow(val time: String, val title: String, val link: String?, val old: Boolean)
data class NewsLook(val source: String, val rows: List<NewsRow>, val empty: String?)

fun newsLook(result: JsonElement?, now: Long, zone: ZoneId): NewsLook {
    val d = result.asObject()
    val rows = d.objects("items").take(50).map { it ->
        val at = instantOf(it["at"], zone)
        val today = at != null && sameDay(at, now, zone)
        NewsRow(if (at == null) "" else if (today) hhmm(at, zone) else dayMonth(at, zone), it.textOr("title", 300),
            it.text("link", 500)?.takeIf { l -> l.startsWith("https://") }, !today)
    }
    val empty = if (rows.isNotEmpty()) null else d.text("error", 100)?.let { "Flux indisponible ($it)" } ?: "Aucune dépêche."
    return NewsLook(d.textOr("source", 120), rows, empty)
}

// ----- The notifications sent -----

/** [at] : son instant (null : le site ne le dit pas). */
data class SentRow(val time: String, val title: String, val message: String, val channel: String, val at: Long? = null)

fun notificationsLook(result: JsonElement?, now: Long, zone: ZoneId): List<SentRow> = result.asObject().objects("entries").take(200).map { e ->
    val at = instantOf(e["at"], zone)
    val service = e.textOr("service", 100); val target = e.textOr("target", 100)
    val channel = when {
        e.text("channel") == "telegram" || service.startsWith("telegram_bot.") -> "telegram"
        target.contains("mobile_app_") -> "téléphone"
        service == "notify.persistent_notification" -> "ha"
        else -> target.ifBlank { service }.removePrefix("notify.")
    }
    SentRow(if (at == null) "" else if (sameDay(at, now, zone)) hhmm(at, zone) else "${dayMonth(at, zone)} ${hhmm(at, zone)}",
        e.textOr("title", 300), e.textOr("message", 4000), channel, at)
}

// ----- The alarm clock (Alarm Clocks), found by its device -----

data class AlarmClockLook(val main: String, val sub: String, val on: Boolean, val ringing: Boolean, val enabled: String?, val snooze: String?, val dismiss: String?)

private val DAYS = listOf("monday" to "lun", "tuesday" to "mar", "wednesday" to "mer", "thursday" to "jeu", "friday" to "ven", "saturday" to "sam", "sunday" to "dim")

fun alarmClockLook(card: AlarmClockCard, registry: Registry, states: Map<String, EntityState>, now: Long): AlarmClockLook {
    val ids = registry.entities.filter { it.value.device == card.device }.keys.sorted()
    fun find(r: String) = ids.firstOrNull { Regex(r).matches(it) }
    val enabled = find("^switch\\..*_enabled$"); val next = find("^sensor\\..*_next_alarm$"); val stateId = find("^sensor\\..*_state$")
    val time = find("^time\\..*_alarm_time$")
    fun st(id: String?) = id?.let { states[it]?.state } ?: ""
    val on = st(enabled) == "on"; val state = st(stateId)
    val hm = st(time).take(5)
    val days = DAYS.filter { (d, _) -> ids.any { it.startsWith("switch.") && it.endsWith("_$d") && st(it) == "on" } }.map { it.second }
    var parts = listOf(if (days.isEmpty()) "une seule fois" else days.joinToString(" "))
    val nextAt = instantOf(JsonPrimitive(st(next)))
    if (on && nextAt != null && nextAt > now) {
        val m = ((nextAt - now) / 60_000.0).roundToInt()
        parts = parts + ("dans " + if (m >= 60) "${m / 60} h ${two(m % 60)}" else "$m min")
    }
    val ringing = state == "ringing" || state == "snoozed"
    if (ringing) parts = listOf(if (state == "ringing") "sonne" else "en répétition")
    return AlarmClockLook((card.title ?: "Réveil") + if (hm.isNotBlank()) " · $hm" else "", parts.joinToString(" · "), on, ringing,
        enabled, find("^button\\..*_snooze$"), find("^button\\..*_dismiss$"))
}

// ----- The clock and the standby -----

private val FR = Locale.FRENCH

fun clockLook(now: ZonedDateTime): Pair<String, String> =
    "${two(now.hour)}:${two(now.minute)}" to "${now.dayOfWeek.getDisplayName(TextStyle.FULL, FR)} ${now.dayOfMonth} ${now.month.getDisplayName(TextStyle.FULL, FR)}"

data class StandbyLook(val sentences: List<String>, val details: List<String>, val glance: List<Triple<String, String, String>>, val dots: List<Pair<String, Boolean>>)

private fun figure(g: Glance, s: EntityState?, zone: ZoneId): Pair<String, String>? {
    if (s == null || s.state in setOf("unavailable", "unknown", "")) return null
    if (s.domain == "weather") return "${fr((s.attributes["temperature"] as? JsonPrimitive)?.doubleOrNull, 0)}°" to ""
    if (Regex("^\\d{4}-\\d{2}-\\d{2}T").containsMatchIn(s.state)) instantOf(JsonPrimitive(s.state), zone)?.let { return hhmm(it, zone) to "" }
    val n = s.state.toDoubleOrNull() ?: return s.state.take(40) to ""
    val unit = g.unit ?: s.unit ?: ""
    return fr(n, g.digits ?: if (kotlin.math.abs(n) < 100 && n % 1 != 0.0) 1 else 0) to (if (unit == "°C") "°" else unit)
}

fun standbyLook(card: StandbyCard, states: Map<String, EntityState>, zone: ZoneId = ZoneId.systemDefault()): StandbyLook {
    // Une orpheline anodine de Home Assistant (restored, un lecteur, un script…) ne dit rien ; le reste est signalé.
    val wrong = card.watch.filter { w -> states[w.entity]?.takeIf { !it.orpheline }?.state?.let { it in w.states } == true }
    val sentences = when {
        wrong.size > 1 -> listOf("À regarder à la maison.")
        wrong.size == 1 -> listOf(wrong[0].text ?: wrong[0].entity)
        else -> listOf(card.calm ?: "Tout va bien à la maison.") + card.phrases.mapNotNull { p ->
            figure(Glance(p.entity, null, null, null), states[p.entity], zone)?.let { p.text.replace("{}", it.first) }
        }
    }
    return StandbyLook(
        sentences, if (wrong.size > 1) wrong.take(2).map { it.text ?: it.entity } else emptyList(),
        card.glance.map { g -> val f = figure(g, states[g.entity], zone); Triple(g.name ?: "", f?.first ?: "—", f?.second ?: "") },
        card.lights.map { d -> (d.name ?: d.entity) to (states[d.entity]?.state in setOf("on", "open", "playing")) },
    )
}

// ----- The curves -----

/** Points spread on `n` even steps between `hours` ago and now, the last value held (states that are no number left out). */
fun resample(points: List<Point>, hours: Int, n: Int, now: Long): List<Double> {
    val pts = points.filter { it.value != null }.sortedBy { it.at }
    if (pts.isEmpty() || n < 2) return emptyList()
    val start = now - hours * 3_600_000L
    val step = hours * 3_600_000.0 / (n - 1)
    var j = 0; var last = pts[0].value!!
    return (0 until n).map { i ->
        val t = start + i * step
        while (j < pts.size && pts[j].at <= t) { last = pts[j].value!!; j++ }
        last
    }
}

/** Each line's low and high on the chart: its own (from zero when it comes near), or one for all; percentages 0 to 100. */
fun historyScales(lines: List<List<Double>>, allPercent: Boolean, shared: Boolean): List<Pair<Double, Double>> {
    fun span(v: List<Double>): Pair<Double, Double> {
        if (v.isEmpty()) return 0.0 to 1.0
        var lo = v.min(); val hi = v.max()
        if (lo >= 0 && lo <= hi * 0.35) lo = 0.0
        val pad = ((hi - lo) * 0.08).takeIf { it != 0.0 } ?: max(kotlin.math.abs(hi) * 0.02, 0.5)
        return (if (lo == 0.0) 0.0 else lo - pad) to hi + pad
    }
    val common = if (allPercent) 0.0 to 100.0 else span(lines.flatten())
    return lines.map { if (allPercent || shared) common else span(it) }
}

data class EnergyDay(val hours: List<Double?>, val total: String, val current: Int)

/** Today's power, hour by hour (the statistics' means), and its energy. */
fun energyDay(stats: List<Stat>, unit: String, now: Long, zone: ZoneId): EnergyDay {
    val today = Instant.ofEpochMilli(now).atZone(zone)
    val midnight = today.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    val hours = MutableList<Double?>(24) { null }
    var wh = 0.0
    for (p in stats) {
        if (p.at < midnight || p.mean == null) continue
        val h = Instant.ofEpochMilli(p.at).atZone(zone)
        if (h.toLocalDate() != today.toLocalDate()) continue
        hours[h.hour] = p.mean; wh += p.mean
    }
    val kwh = if (unit == "kW") wh else wh / 1000
    return EnergyDay(hours, "aujourd'hui ${fr(kwh, 1)} kWh", max(0, min(23, today.hour - 1)))
}
