package work.igor.telephone.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EnergyCard
import work.igor.commun.energyDay
import work.igor.commun.energyNow
import work.igor.telephone.IgorColors

/** The power now, large, and today hour by hour (Home Assistant's statistics, read every 5 min). */
@Composable
fun EnergyView(card: EnergyCard, env: CardEnv) {
    val now = env.now()
    val hours = now.hour + 1
    val stats = rememberRead("s:${card.entity}:hour:$hours", 300_000, env) { it.statistics(listOf(card.entity), "hour", hours)?.get(card.entity) }.value
    val day = stats?.let { energyDay(it, env.states[card.entity]?.unit ?: "W", now.toInstant().toEpochMilli(), now.zone) }
    Frame(card.title) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(day?.total ?: "en ce moment", style = text.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text(energyNow(card, env.states), style = text.copy(fontSize = 28.sp, fontWeight = FontWeight.Light), maxLines = 1)
        }
        if (day != null && day.hours.any { it != null }) {
            BarChart(day.hours, day.current, Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0h", "6h", "12h", "18h", "23h").forEach { Text(it, style = text.copy(fontSize = 10.sp, color = IgorColors.sourd)) }
            }
        }
    }
}
