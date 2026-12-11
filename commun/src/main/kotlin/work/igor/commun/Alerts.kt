package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Dangers of the house only: a generic « problem » (a train line, a machine's health) is not one. */
private val PROBLEMS = setOf("safety", "smoke", "gas", "carbon_monoxide", "moisture", "heat", "cold", "tamper")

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
            else -> out.addAll(moreEntities(c))
        }
    }
    views.forEach { v -> v.columns.flatten().forEach(::card) }
    return out
}

/** What the board switches (its tiles): what no longer answering matters at home. */
fun Board.controlled(): Set<String> =
    views.flatMap { v -> v.columns.flatten() }.flatMap { c ->
        when (c) {
            is Card.Tiles -> c.tiles.mapNotNull { it.entity }
            // The alarm too: « the alarm no longer answers » must be said.
            is SecurityCard -> listOf(c.alarm)
            else -> emptyList()
        }
    }.toSet()

/**
 * Une entité orpheline de Home Assistant, sans conséquence : `restored` vrai (un vrai booléen) ET un domaine anodin
 * ([ANODINS] : lecteurs, télécommandes, mises à jour, boutons, scènes, scripts). Home Assistant met aussi `restored`
 * à toutes les entités d'une intégration qui n'a pas démarré (une clé Zigbee débranchée) : un détecteur, une serrure,
 * une alarme, un volet, un thermostat ne sont donc jamais tus.
 */
val EntityState.orpheline: Boolean
    get() = domain in ANODINS && (attributes["restored"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true

private val ANODINS = setOf("media_player", "remote", "update", "button", "scene", "script")

/** Les lecteurs et les consoles en veille sont indisponibles normalement : jamais « ne répond plus ». */
private val VEILLE_NORMALE = setOf("media_player")

/**
 * « Ce qui ne va pas », in a few lines: a danger sensor on, a battery low, a
 * thing the board shows that no longer answers. The worst first, six at most.
 */
fun alertsOf(states: Map<String, EntityState>, watched: Set<String>): List<String> {
    // Aucune entité n'est tue parce qu'elle est « restored » : une intégration arrêtée doit se voir ici.
    val danger = states.values.filter { it.domain == "binary_sensor" && it.state == "on" && it.attr("device_class") in PROBLEMS }
        .map { "Alerte · ${it.name}" }
    val battery = states.values.filter { it.domain == "sensor" && it.attr("device_class") == "battery" }
        .mapNotNull { s -> s.state.toDoubleOrNull()?.takeIf { it < 15 }?.let { "Pile faible · ${s.name} · ${it.toInt()} %" } }
    val gone = watched.sorted().mapNotNull { id ->
        val s = states[id]
        when {
            s == null -> null
            s.domain in VEILLE_NORMALE -> null
            s.state == "unavailable" -> "${s.name} ne répond plus"
            else -> null
        }
    }
    return (danger + battery + gone).take(6)
}

private fun EntityState.attr(k: String) = (attributes[k] as? JsonPrimitive)?.content
