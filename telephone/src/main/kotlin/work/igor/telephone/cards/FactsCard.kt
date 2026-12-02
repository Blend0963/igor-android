package work.igor.telephone.cards

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Card
import work.igor.commun.FactRow
import work.igor.telephone.IgorColors

private val ON = setOf("on", "open", "playing", "cleaning", "home")

/** Home Assistant's words, in Igor's (as the wall writes them). */
val STATE_WORDS = mapOf(
    "on" to "allumé", "off" to "éteint", "open" to "ouvert", "closed" to "fermé", "opening" to "s'ouvre", "closing" to "se ferme",
    "playing" to "en lecture", "paused" to "en pause", "idle" to "inactif", "standby" to "en veille", "buffering" to "chargement",
    "docked" to "à la base", "cleaning" to "nettoie", "returning" to "rentre", "error" to "bloqué",
    "home" to "à la maison", "not_home" to "absent", "locked" to "verrouillée", "unlocked" to "déverrouillée", "jammed" to "bloquée",
    "armed_away" to "armée", "armed_home" to "armée (présence)", "armed_night" to "armée (nuit)", "disarmed" to "désarmée", "triggered" to "déclenchée",
    "heat" to "chauffe", "cool" to "froid", "auto" to "auto", "above_horizon" to "jour", "below_horizon" to "nuit",
)

/** A row's value, as the wall writes it. */
fun factValue(r: FactRow, env: CardEnv): Pair<String, Boolean> {
    if (r.count.isNotEmpty()) return r.count.count { env.states[it]?.state in ON }.toString() to false
    val s = env.states[r.entity] ?: return "—" to false
    val raw = r.attribute?.let { (s.attributes[it] as? JsonPrimitive)?.content } ?: s.state
    val warn = r.ok != null && raw !in r.ok!!
    val value = r.text[raw] ?: when {
        raw == "unavailable" -> "indisponible"
        raw == "unknown" -> "—"
        STATE_WORDS[raw] != null -> STATE_WORDS.getValue(raw)
        else -> work.igor.commun.Words.value(raw, if (r.attribute == null) s.unit else null)
    }
    return value to warn
}

@Composable
fun FactsCard(card: Card.Facts, env: CardEnv) {
    Frame(card.title) {
        card.rows.forEach { r ->
            val (value, warn) = factValue(r, env)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(r.name, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                Text(value, style = text.copy(fontSize = 14.sp, color = if (warn) IgorColors.ambre else IgorColors.texte), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
