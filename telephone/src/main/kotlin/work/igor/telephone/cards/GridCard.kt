package work.igor.telephone.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.Card

/** Home Assistant's grid: its cards side by side, as many per line as it says. */
@Composable
fun GridCard(card: Card.Grid, env: CardEnv, width: Dp) {
    val cell = (width - 8.dp * (card.columns - 1)) / card.columns
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        card.cards.chunked(card.columns).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { c -> Box(Modifier.weight(1f)) { AnyCard(c, env, cell) } }
                repeat(card.columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
