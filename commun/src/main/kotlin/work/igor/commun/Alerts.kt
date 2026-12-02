package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive

private val PROBLEMS = setOf("problem", "safety", "smoke", "gas", "carbon_monoxide", "moisture", "tamper", "heat", "cold")

/** Every entity a board names (tiles, rows, minis, weather), to watch what it shows. */
fun Board.entities(): Set<String> {
    val out = mutableSetOf<String>()
    fun card(c: Card) {
        when (c) {
            is Card.Tiles -> c.tiles.mapNotNullTo(out) { it.entity }
            is Card.Facts -> c.rows.forEach { r -> r.entity?.let(out::add); out.addAll(r.count) }
            is Card.Mini -> out += c.entity
            is Card.Weather -> out += c.entity
            is Card.Grid -> c.cards.forEach(::card)
            else -> {}
        }
    }
    views.forEach { v -> v.columns.flatten().forEach(::card) }
    return out
}

/**
 * « Ce qui ne va pas », in a few lines: a danger sensor on, a battery low, a
 * thing the board shows that no longer answers. The worst first, six at most.
 */
fun alertsOf(states: Map<String, EntityState>, watched: Set<String>): List<String> {
    val danger = states.values.filter { it.domain == "binary_sensor" && it.state == "on" && it.attr("device_class") in PROBLEMS }
        .map { "Alerte · ${it.name}" }
    val battery = states.values.filter { it.domain == "sensor" && it.attr("device_class") == "battery" }
        .mapNotNull { s -> s.state.toDoubleOrNull()?.takeIf { it < 15 }?.let { "Pile faible · ${s.name} · ${it.toInt()} %" } }
    val gone = watched.sorted().mapNotNull { id ->
        val s = states[id]
        when {
            s == null -> null
            s.state == "unavailable" -> "${s.name} ne répond plus"
            else -> null
        }
    }
    return (danger + battery + gone).take(6)
}

private fun EntityState.attr(k: String) = (attributes[k] as? JsonPrimitive)?.content
