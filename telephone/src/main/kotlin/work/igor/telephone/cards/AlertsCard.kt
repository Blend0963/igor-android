package work.igor.telephone.cards

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
import work.igor.commun.alertsOf
import work.igor.telephone.IgorColors

@Composable
fun AlertsCard(card: Card.Alerts, env: CardEnv) {
    val alerts = remember(env.states, env.watched) { alertsOf(env.states, env.watched) }
    Frame(card.title ?: "ce qui ne va pas") {
        if (alerts.isEmpty()) Text("Rien à signaler.", style = text.copy(fontSize = 14.sp))
        alerts.forEach { Text(it, style = text.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(vertical = 2.dp)) }
    }
}
