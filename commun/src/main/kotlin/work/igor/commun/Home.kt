package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/*
 * The home (croquis 53 §6): the first view drawn as a welcome, not as a list.
 *
 * THE RULE: a board's home is its first tab, when that view shows the house's
 * state, that is a facts card titled « état de la maison » (any case, inside a
 * grid too). No other view is ever drawn as a home; without such a card, the
 * first tab stays as it is.
 */

private val FR = Locale.FRENCH
private const val STATE_TITLE = "état de la maison"
private val GONE = setOf("unavailable", "unknown")

private fun Card.deep(): List<Card> = if (this is Card.Grid) listOf(this) + cards.flatMap { it.deep() } else listOf(this)
private fun Card.isHouseState() = this is Card.Facts && title?.trim()?.lowercase(FR) == STATE_TITLE

fun Board.home(): View? = tabs.firstOrNull()?.takeIf { v -> v.columns.flatten().flatMap { it.deep() }.any { it.isHouseState() } }

/** A line of the house's state, as a chip: touched, its entity's command (as a tile); held, its options. */
data class Chip(val label: String, val value: String, val tile: TileSpec?, val on: Boolean, val gone: Boolean)

sealed interface HomeBlock {
    /** A card drawn as anywhere else (energy, bank…). */
    data class Of(val card: Card) : HomeBlock
    /** A facts card « à suivre », grouped: one line per thing, the batteries together. */
    data class Agenda(val title: String?, val lines: List<String>) : HomeBlock
}

data class Welcome(
    val date: String,
    val greeting: String,
    /** « 4 lumières allumées, le volet est fermé. 21,8° dedans, 8° dehors. » (empty when nothing is known). */
    val sentence: String,
    /** The weather card's entity, drawn small beside « dedans ». */
    val weather: String?,
    val inside: String?,
    val insideMore: String?,
    val chips: List<Chip>,
    /** « Ce qui ne va pas »: empty when all is well (then not shown). */
    val alerts: List<String>,
    val blocks: List<HomeBlock>,
)

fun dayLine(now: LocalDateTime): String =
    "${now.dayOfWeek.getDisplayName(TextStyle.FULL, FR)} ${now.dayOfMonth} ${now.month.getDisplayName(TextStyle.FULL, FR)} · %02d:%02d".format(now.hour, now.minute)

fun greetingAt(hour: Int): String = when (hour) { in 5..11 -> "Bonjour."; in 12..17 -> "Bon après-midi."; in 18..22 -> "Bonsoir."; else -> "Bonne nuit." }

fun capitalized(s: String): String = s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(FR) else it.toString() }

/** « volet » → « le volet », « auvent » → « l'auvent »; a name that has its article keeps it. */
fun withArticle(name: String): String {
    val n = name.trim()
    val low = n.lowercase(FR)
    if (listOf("le ", "la ", "les ", "l'", "l’").any(low::startsWith)) return n
    return if (low.firstOrNull()?.let { it in "aeiouyéèêàâîôûh" } == true) "l'$n" else "le $n"
}

private fun singular(name: String) = name.split(' ').joinToString(" ") { w -> if (w.length > 3 && w.endsWith("s")) w.dropLast(1) else w }

private fun countPhrase(n: Int, name: String) = when (n) {
    0 -> "pas de $name"
    1 -> "1 ${singular(name)}"
    else -> "$n $name"
}

private fun EntityState.attr(k: String) = (attributes[k] as? JsonPrimitive)?.content
private fun EntityState?.number(): Double? = this?.state?.takeIf { it !in GONE }?.toDoubleOrNull()?.takeIf { it.isFinite() }

private fun isTemperature(m: Card.Mini, s: EntityState?) =
    s?.attr("device_class") == "temperature" || s?.unit?.contains("°") == true || (m.name ?: "").lowercase(FR).contains("temp")
private fun isHumidity(m: Card.Mini, s: EntityState?) =
    s?.attr("device_class") == "humidity" || (m.name ?: "").lowercase(FR).contains("humid")

private fun isBattery(r: FactRow, states: Map<String, EntityState>) =
    r.name.lowercase(FR).startsWith("pile") || states[r.entity]?.attr("device_class") == "battery"

/** The home of a view (see [home] for when a view is one): pure, from the states. */
fun welcomeOf(view: View, states: Map<String, EntityState>, watched: Set<String>, now: LocalDateTime): Welcome {
    val top = view.columns.flatten()
    val all = top.flatMap { it.deep() }
    val house = all.firstOrNull { it.isHouseState() } as Card.Facts?
    val weather = all.filterIsInstance<Card.Weather>().firstOrNull()
    val minis = all.filterIsInstance<Card.Mini>()
    val temp = minis.firstOrNull { isTemperature(it, states[it.entity]) }
    val hum = minis.firstOrNull { it != temp && isHumidity(it, states[it.entity]) }
    val inside = temp?.let { states[it.entity].number() }
    val outside = weather?.let { (states[it.entity]?.attributes?.get("temperature") as? JsonPrimitive)?.doubleOrNull?.takeIf { d -> d.isFinite() } }

    val rows = house?.rows.orEmpty()
    val parts = rows.mapNotNull { r ->
        when {
            r.count.isNotEmpty() -> countPhrase(countOn(r, states), r.name)
            r.entity?.substringBefore('.') == "cover" && states[r.entity]?.state?.let { it !in GONE } == true ->
                "${withArticle(r.name)} est ${factText(r, states).first}"
            else -> null
        }
    }
    val temps = listOfNotNull(inside?.let { "${Words.number(it)}° dedans" }, outside?.let { "${it.roundToInt()}° dehors" })
    val sentence = listOfNotNull(
        parts.takeIf { it.isNotEmpty() }?.let { capitalized(it.joinToString(", ")) + "." },
        temps.takeIf { it.isNotEmpty() }?.let { capitalized(it.joinToString(", ")) + "." },
    ).joinToString(" ")

    val chips = rows.map { r ->
        if (r.count.isNotEmpty()) {
            val n = countOn(r, states)
            Chip(capitalized(r.name), n.toString(), null, n > 0, false)
        } else {
            val s = states[r.entity]
            val gone = s == null || s.state in GONE
            val value = when {
                // Une orpheline de Home Assistant (restored) n'est pas « injoignable » : elle n'existe plus.
                s != null && s.orpheline -> "—"
                s == null || s.state == "unavailable" -> "injoignable"
                else -> factText(r, states).first
            }
            Chip(capitalized(r.name), value, TileSpec(entity = r.entity, name = capitalized(r.name), icon = null), !gone && s!!.state in ON_STATES, gone)
        }
    }

    val used = setOfNotNull<Card>(house, weather, temp, hum)
    fun drawn(c: Card) = c !in used && c !is Card.Alerts && c !is Card.Assist
    val blocks = top.mapNotNull { c ->
        when {
            !drawn(c) -> null
            c is Card.Grid -> {
                val rest = c.cards.filter(::drawn)
                when {
                    rest.isEmpty() -> null
                    rest.size == c.cards.size -> HomeBlock.Of(c)
                    else -> HomeBlock.Of(c.copy(cards = rest))
                }
            }
            c is Card.Facts -> agenda(c, states)
            else -> HomeBlock.Of(c)
        }
    }

    return Welcome(
        date = dayLine(now),
        greeting = greetingAt(now.hour),
        sentence = sentence,
        weather = weather?.entity,
        inside = inside?.let { "${Words.number(it)}°" },
        insideMore = hum?.let { states[it.entity] }?.takeIf { it.number() != null }?.let { Words.value(it.state, it.unit) },
        chips = chips,
        alerts = if (all.any { it is Card.Alerts }) alertsOf(states, watched) else emptyList(),
        blocks = blocks,
    )
}

/** « à suivre »: what is known, one line each, the batteries on one line (where the first one was). */
private fun agenda(c: Card.Facts, states: Map<String, EntityState>): HomeBlock.Agenda? {
    val batteries = c.rows.filter { isBattery(it, states) }.mapNotNull { r ->
        val s = states[r.entity]?.takeIf { it.number() != null } ?: return@mapNotNull null
        val name = r.name.trim().let { if (it.lowercase(FR).startsWith("pile ")) it.substring(5).trim() else it }
        "$name ${Words.value(s.state, s.unit)}"
    }
    var batteriesPut = false
    val lines = c.rows.mapNotNull { r ->
        if (isBattery(r, states)) {
            if (batteriesPut || batteries.isEmpty()) return@mapNotNull null
            batteriesPut = true
            return@mapNotNull "Piles · ${batteries.joinToString(", ")}"
        }
        if (r.count.isEmpty()) {
            val s = states[r.entity] ?: return@mapNotNull null
            if (s.state in GONE) return@mapNotNull null
        }
        val v = factText(r, states).first.takeIf { it != "—" } ?: return@mapNotNull null
        "${capitalized(r.name)} · $v"
    }
    return if (lines.isEmpty()) null else HomeBlock.Agenda(c.title, lines)
}
