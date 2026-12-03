package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Home Assistant's own simple cards (entities, tile, markdown), as Igor
 * draws them: pure, tried on the JVM.
 */

enum class MdKind { Heading, Para, Item }
data class MdSpan(val text: String, val bold: Boolean = false, val link: String? = null)
data class MdBlock(val kind: MdKind, val spans: List<MdSpan>)

private val INLINE = Regex("(\\*\\*[^*]+\\*\\*|\\[[^\\]]*\\]\\([^)\\s]+\\)|https?://[^\\s<>\")]+)")

private fun inline(text: String): List<MdSpan> {
    val out = mutableListOf<MdSpan>()
    var at = 0
    for (m in INLINE.findAll(text)) {
        if (m.range.first > at) out += MdSpan(text.substring(at, m.range.first))
        val part = m.value
        val bold = Regex("^\\*\\*([^*]+)\\*\\*$").find(part)
        val link = Regex("^\\[([^\\]]*)\\]\\(([^)\\s]+)\\)$").find(part)
        out += when {
            bold != null -> MdSpan(bold.groupValues[1], bold = true)
            link != null -> {
                val href = link.groupValues[2]; val label = link.groupValues[1].ifEmpty { href }
                // Where it goes, next to its words: « ma banque (exemple.fr) » (a label may lie, the host does not).
                if (href.startsWith("https://") || href.startsWith("http://")) MdSpan(withHost(label, href), link = href) else MdSpan(label)
            }
            else -> MdSpan(if (part.length > 48) part.take(45) + "…" else part, link = part)
        }
        at = m.range.last + 1
    }
    if (at < text.length) out += MdSpan(text.substring(at))
    return out
}

private fun withHost(label: String, href: String): String {
    if (label == href) return label
    val host = runCatching { java.net.URI(href).host }.getOrNull()?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: return "$label ($href)"
    return "$label ($host)"
}

/** Markdown read as text: titles, bold, lists, links (web ones only clickable); pictures and HTML are never drawn. */
fun markdown(text: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    var para: MutableList<MdSpan>? = null
    for (line in text.take(20_000).lines()) {
        val t = line.trim()
        if (t.isEmpty()) { para = null; continue }
        if (Regex("^!\\[[^\\]]*\\]\\([^)]*\\)$").matches(t)) { para = null; continue }
        val h = Regex("^#{1,6}\\s+(.*)$").find(t)
        val li = Regex("^[-*]\\s+(.*)$").find(t)
        when {
            h != null -> { para = null; out += MdBlock(MdKind.Heading, inline(h.groupValues[1])) }
            li != null -> { para = null; out += MdBlock(MdKind.Item, inline(li.groupValues[1])) }
            para != null -> { para += MdSpan("\n"); para.addAll(inline(t)) }
            else -> { val p = inline(t).toMutableList(); para = p; out += MdBlock(MdKind.Para, p) }
        }
        if (out.size >= 300) break
    }
    return out.map { MdBlock(it.kind, it.spans.toList()) }
}

/** What a touch does on a line of « entities ». */
enum class RowAct { Toggle, Press, Choose, Text, Options, Read }

private val ROW_TOGGLED = setOf("light", "switch", "input_boolean", "fan", "automation", "siren", "humidifier")

fun rowAct(s: EntityState?): RowAct = when {
    s == null || s.state in setOf("unavailable", "unknown") && s.domain !in setOf("text", "input_text", "select", "input_select") -> RowAct.Read
    s.domain in ROW_TOGGLED -> RowAct.Toggle
    s.domain in setOf("scene", "script", "input_button") -> RowAct.Press
    s.domain in setOf("select", "input_select") -> RowAct.Choose
    s.domain in setOf("text", "input_text") -> RowAct.Text
    s.domain in setOf("number", "input_number", "cover", "climate", "media_player", "vacuum", "button") -> RowAct.Options
    else -> RowAct.Read
}

/** A line's value as Igor writes it. */
fun rowValue(s: EntityState?): String = when {
    s == null -> "—"
    s.state == "unavailable" -> "indisponible"
    s.state == "unknown" -> "—"
    s.domain in setOf("text", "input_text") -> s.state.take(80)
    else -> STATE_WORDS[s.state] ?: Words.value(s.state, s.unit)
}

fun selectOptions(s: EntityState): List<String> =
    (s.attributes["options"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(100) }?.take(60) ?: emptyList()

/** Choosing an option: only one the entity offers. */
fun selectCall(s: EntityState, option: String): ServiceCall? {
    if (option !in selectOptions(s)) return null
    return ServiceCall("${s.domain}.select_option", s.entityId, JsonObject(mapOf("option" to JsonPrimitive(option))), Aim(option))
}

/** A text written, held to the entity's own length (255 at most). */
fun textCall(s: EntityState, value: String): ServiceCall {
    val max = ((s.attributes["max"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 255).coerceIn(0, 255)
    val v = value.replace(Regex("[\\r\\n]"), " ").take(max)
    return ServiceCall("${s.domain}.set_value", s.entityId, JsonObject(mapOf("value" to JsonPrimitive(v))), Aim(v))
}
