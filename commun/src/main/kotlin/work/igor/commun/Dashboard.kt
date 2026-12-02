package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

/** One thing to switch with a touch. */
data class Tile(val entityId: String, val name: String, val on: Boolean, val detail: String, val service: String, val enabled: Boolean)

/**
 * The phone's dashboard (the « page entière » of croquis 50), drawn from what
 * the device's role reads: nothing is named in the code, the house decides.
 */
data class Dashboard(
    val date: String,
    val greeting: String,
    val status: String,
    val tiles: List<Tile>,
    val inside: String?,
    val insideDetail: String?,
) {
    companion object {
        private val SWITCHED = setOf("light", "cover", "fan")
        private val FR = Locale.FRENCH
        private val GONE = setOf("unavailable", "unknown")

        fun of(states: List<EntityState>, now: LocalDateTime): Dashboard {
            val tiles = states
                .filter { it.domain in SWITCHED && !it.entityId.startsWith("light.browser_mod_") }
                .map(::tile)
                .sortedBy { it.name.lowercase(FR) }
            val lit = states.count { it.domain == "light" && it.state == "on" && !it.entityId.startsWith("light.browser_mod_") }
            val inside = states.firstOrNull { it.domain == "sensor" && it.attr("device_class") == "temperature" && it.state.toDoubleOrNull() != null }
            val outside = states.firstOrNull { it.domain == "weather" }?.attributes?.get("temperature")?.let { (it as? JsonPrimitive)?.doubleOrNull }
            return Dashboard(
                date = "${now.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, FR)} ${now.dayOfMonth} ${now.month.getDisplayName(java.time.format.TextStyle.FULL, FR)} · %02d:%02d".format(now.hour, now.minute),
                greeting = when (now.hour) { in 5..11 -> "Bonjour."; in 12..17 -> "Bon après-midi."; in 18..22 -> "Bonsoir."; else -> "Bonne nuit." },
                status = when (lit) { 0 -> "Tout est éteint."; 1 -> "1 lampe allumée."; else -> "$lit lampes allumées." },
                tiles = tiles,
                inside = inside?.let { "${decimal(it.state.toDouble())}°" },
                insideDetail = inside?.let { listOfNotNull(it.name.takeIf { n -> n != it.entityId } ?: "Dedans", outside?.let { o -> "${o.roundToInt()}° dehors" }).joinToString(" · ") },
            )
        }

        private fun tile(s: EntityState): Tile {
            val gone = s.state in GONE
            val on = s.state == "on" || s.state == "open" || s.state == "opening"
            val detail = when {
                gone -> "injoignable"
                s.domain == "cover" -> if (on) "ouvert" else "fermé"
                on -> s.attr("brightness")?.toDoubleOrNull()?.let { "allumé · ${(it / 255 * 100).roundToInt()} %" } ?: "allumé"
                else -> "éteint"
            }
            val service = when (s.domain) {
                "cover" -> if (on) "cover.close_cover" else "cover.open_cover"
                else -> "${s.domain}.toggle"
            }
            return Tile(s.entityId, s.name, on && !gone, detail, service, !gone)
        }

        private fun decimal(v: Double) = String.format(FR, "%.1f", v)
    }
}

private fun EntityState.attr(k: String): String? = (attributes[k] as? JsonPrimitive)?.content
