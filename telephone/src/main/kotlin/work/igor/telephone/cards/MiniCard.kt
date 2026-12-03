package work.igor.telephone.cards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
import work.igor.commun.fr
import work.igor.commun.resample
import work.igor.telephone.IgorColors

/** The few colours a mini card may name, as the wall's palette; anything else is the text's. */
fun namedColor(c: String?): Color = when {
    c == null -> IgorColors.texte
    c.contains("acc") || c.contains("ok") -> Color(0xFF59D0E0)
    c.contains("wait") -> IgorColors.ambre
    c.contains("bad") -> IgorColors.rouge
    Regex("^#[0-9a-fA-F]{6}$").matches(c) -> Color(0xFF000000 or c.substring(1).toLong(16))
    else -> IgorColors.texte
}

/** One reading, large: « 21,4 °C », and its 24 hours in a small line (read every 10 min). */
@Composable
fun MiniCard(card: Card.Mini, env: CardEnv) {
    val s = env.states[card.entity]
    val day = rememberRead("mini:${card.entity}", 600_000, env) { it.history(listOf(card.entity), 24)?.get(card.entity) }.value
    val pts = day?.let { resample(it, 24, 30, env.now().toInstant().toEpochMilli()) } ?: emptyList()
    Frame(card.name ?: s?.name) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val v = when {
                    s == null -> "—"
                    s.state == "unavailable" -> "indisponible"
                    else -> work.igor.commun.Words.value(s.state, s.unit)
                }
                Text(v, style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = namedColor(card.color)), maxLines = 1)
                if (pts.size >= 2) Text("${fr(pts.min(), 1)}–${fr(pts.max(), 1)} · 24 h", style = text.copy(fontSize = 11.sp, color = IgorColors.sourd))
            }
            if (pts.size >= 2) { Spacer(Modifier.width(10.dp)); Sparkline(pts, if (card.color == null) CardColors.ok else namedColor(card.color)) }
        }
    }
}
