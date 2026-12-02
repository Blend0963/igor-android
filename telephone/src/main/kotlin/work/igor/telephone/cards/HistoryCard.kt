package work.igor.telephone.cards

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.HistoryCard
import work.igor.commun.historyNow
import work.igor.telephone.IgorColors

/** Each line's last value, in its colour; the graph stays on the site for now. */
@Composable
fun HistoryView(card: HistoryCard, env: CardEnv) {
    Frame(card.title ?: "historique") {
        historyNow(card, env.states).zip(card.series).forEach { (line, series) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(line.first, style = text.copy(fontSize = 14.sp, color = series.color?.let { Color(it) } ?: IgorColors.texte), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                Text(line.second, style = text.copy(fontSize = 14.sp), maxLines = 1)
            }
        }
    }
}
