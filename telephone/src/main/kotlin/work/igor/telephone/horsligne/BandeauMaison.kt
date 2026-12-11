package work.igor.telephone.horsligne

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors

/**
 * Le bandeau fin de l'application sans la maison : une ligne, en haut, une fois ; touché, il se range jusqu'au
 * prochain changement ; il s'efface seul quand la maison revient. Les pages, elles, continuent.
 */
@Composable
fun BandeauMaison(texte: String, onMasque: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(IgorColors.carte).statusBarsPadding()
            .clickable(role = Role.Button, onClickLabel = "Masquer", onClick = onMasque)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(IgorColors.ambre))
        Spacer(Modifier.size(10.dp))
        Text(texte, style = TextStyle(fontFamily = Barlow, color = IgorColors.pale, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        Text("×", style = TextStyle(fontFamily = Barlow, color = IgorColors.sourd, fontSize = 16.sp), modifier = Modifier.padding(start = 10.dp))
    }
}
