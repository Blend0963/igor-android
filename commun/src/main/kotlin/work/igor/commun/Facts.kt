package work.igor.commun

import kotlinx.serialization.json.JsonPrimitive

/** The states that count as « on » in a facts row. */
val ON_STATES = setOf("on", "open", "playing", "cleaning", "home")

/** Home Assistant's words, in Igor's (as the wall writes them). */
val STATE_WORDS = mapOf(
    "on" to "allumé", "off" to "éteint", "open" to "ouvert", "closed" to "fermé", "opening" to "s'ouvre", "closing" to "se ferme",
    "playing" to "en lecture", "paused" to "en pause", "idle" to "inactif", "standby" to "en veille", "buffering" to "chargement",
    "docked" to "à la base", "cleaning" to "nettoie", "returning" to "rentre", "error" to "bloqué",
    "home" to "à la maison", "not_home" to "absent", "locked" to "verrouillée", "unlocked" to "déverrouillée", "jammed" to "bloquée",
    "armed_away" to "armée", "armed_home" to "armée (présence)", "armed_night" to "armée (nuit)", "disarmed" to "désarmée", "triggered" to "déclenchée",
    "heat" to "chauffe", "cool" to "froid", "auto" to "auto", "above_horizon" to "jour", "below_horizon" to "nuit",
)

/** How many of a counted row are on. */
fun countOn(r: FactRow, states: Map<String, EntityState>): Int = r.count.count { states[it]?.state in ON_STATES }

/** A row's value, as the wall writes it, and whether it is a warning. */
fun factText(r: FactRow, states: Map<String, EntityState>): Pair<String, Boolean> {
    if (r.count.isNotEmpty()) return countOn(r, states).toString() to false
    val s = states[r.entity] ?: return "—" to false
    val raw = r.attribute?.let { (s.attributes[it] as? JsonPrimitive)?.content } ?: s.state
    val warn = r.ok != null && raw !in r.ok
    val value = r.text[raw] ?: when {
        raw == "unavailable" -> "indisponible"
        raw == "unknown" -> "—"
        STATE_WORDS[raw] != null -> STATE_WORDS.getValue(raw)
        else -> Words.value(raw, if (r.attribute == null) s.unit else null)
    }
    return value to warn
}
