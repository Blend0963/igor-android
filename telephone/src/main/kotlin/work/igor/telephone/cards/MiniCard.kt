package work.igor.telephone.cards

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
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

/** One reading, large: « 21,4 °C ». */
@Composable
fun MiniCard(card: Card.Mini, env: CardEnv) {
    val s = env.states[card.entity]
    Frame(card.name ?: s?.name) {
        val v = when {
            s == null -> "—"
            s.state == "unavailable" -> "indisponible"
            else -> listOfNotNull(s.state.replace('.', ','), s.unit).joinToString(" ")
        }
        Text(v, style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = namedColor(card.color)), maxLines = 1)
    }
}
