package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.ButtonAction
import work.igor.commun.Card
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/**
 * Buttons: a service is called here; Igor's journal, Home Assistant's updates (their screen) and what opens on the
 * site say so (« ↗ »). Home Assistant's own pages and its editor never reach here (Board.kt leaves them out).
 */
@Composable
fun ButtonsCard(card: Card.Buttons, env: CardEnv) {
    val view = LocalView.current
    // The tablet keeps only what acts in the house: nothing that opens elsewhere.
    val shown = if (env.tablet) card.buttons.filter { it.action is ButtonAction.Service } else card.buttons
    if (shown.isEmpty()) return
    Frame(null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.chunked(3).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { b ->
                        Column(
                            Modifier.weight(1f).height(if (card.big) 84.dp else 64.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                                .clickable(role = Role.Button) { Haptics.touch(view); env.onButton(b) }.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            MdiIcon(b.icon, IgorColors.texte, 22.dp)
                            Text(
                                b.name + if (b.action is ButtonAction.Service) "" else " ↗",
                                style = text.copy(fontSize = 12.sp, color = IgorColors.pale), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
