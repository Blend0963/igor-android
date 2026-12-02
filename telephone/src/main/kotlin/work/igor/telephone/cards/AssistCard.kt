package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors

/** The wall's « parler à Igor » card: here, it opens the conversation. */
@Composable
fun AssistCard(card: Card.Assist, env: CardEnv) {
    Row(
        Modifier.fillMaxWidth().height(if (card.big) 76.dp else 58.dp).clip(RoundedCornerShape(18.dp)).background(IgorColors.carte)
            .clickable(onClick = env.onAsk).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Eye(if (card.big) 44.dp else 34.dp)
        Spacer(Modifier.width(12.dp))
        Text("Parler à Igor", style = text.copy(fontSize = 16.sp, color = IgorColors.pale))
    }
}
