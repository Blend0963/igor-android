package work.igor.telephone.cards

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EnergyCard
import work.igor.commun.energyNow
import work.igor.telephone.IgorColors

/** The power now, large (the day's graph stays on the site for now). */
@Composable
fun EnergyView(card: EnergyCard, env: CardEnv) {
    Frame(card.title) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("en ce moment", style = text.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text(energyNow(card, env.states), style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light), maxLines = 1)
        }
    }
}
