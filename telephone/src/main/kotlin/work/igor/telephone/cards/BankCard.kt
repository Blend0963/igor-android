package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.BankCard
import work.igor.commun.bankSummary
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/**
 * The bank's overview (croquis 53 §3): the total, the month, each account,
 * and its links (« Ma banque › » opens the bank's board here, with its tabs).
 * `compact`: the home's single line, the total and the links.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BankView(card: BankCard, env: CardEnv, compact: Boolean = false) {
    val view = LocalView.current
    val sum = bankSummary(card, env.states)
    Frame(card.title ?: "comptes") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (card.total != null) Text(sum.total, style = text.copy(fontSize = 30.sp, fontWeight = FontWeight.Light, color = if (sum.negative) IgorColors.rouge else IgorColors.texte), maxLines = 1)
                if (!compact && sum.month != null) Text(sum.month!!, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
            }
            // In the home: the way to the bank beside the total.
            if (compact) card.links.firstOrNull()?.let { l -> LinkChip(l.name, l.icon) { Haptics.touch(view); env.onGo(l.go) } }
        }
        if (!compact) {
            sum.accounts.forEach { (name, v) ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(name, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(10.dp))
                    Text(v, style = text.copy(fontSize = 14.sp, color = if (v.startsWith("-")) IgorColors.rouge else IgorColors.texte))
                }
            }
            sum.budgets?.let { Text(it, style = text.copy(fontSize = 14.sp, color = if (it.startsWith("Budget dépassé")) IgorColors.ambre else IgorColors.texte), modifier = Modifier.padding(top = 8.dp)) }
            if (card.links.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                card.links.forEach { l -> LinkChip(l.name, l.icon) { Haptics.touch(view); env.onGo(l.go) } }
            }
        }
    }
}

@Composable
private fun LinkChip(name: String, icon: String?, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(IgorColors.carte2).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { MdiIcon(icon, IgorColors.texte, 18.dp); Spacer(Modifier.width(6.dp)) }
        Text("$name ›", style = text.copy(fontSize = 14.sp))
    }
}
