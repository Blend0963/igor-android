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
import work.igor.commun.Card
import work.igor.commun.FactRow
import work.igor.telephone.IgorColors

/** A row's value, as the wall writes it (the logic is in commun: [work.igor.commun.factText]). */
fun factValue(r: FactRow, env: CardEnv): Pair<String, Boolean> = work.igor.commun.factText(r, env.states)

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
