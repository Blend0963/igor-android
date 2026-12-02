package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.AlarmLevel
import work.igor.commun.SecurityCard
import work.igor.commun.securityLook
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/**
 * The alarm, read only: arming and disarming are not done from here (the
 * code has its own screen, in the settings). Only the camera's privacy is
 * switched with a touch.
 */
@Composable
fun SecurityView(card: SecurityCard, env: CardEnv) {
    val view = LocalView.current
    val look = securityLook(card, env.states)
    val color = when (look.level) {
        AlarmLevel.Alert -> IgorColors.rouge
        AlarmLevel.Armed -> IgorColors.ambre
        AlarmLevel.Off -> Color(0xFF5CC28F)
        AlarmLevel.Unknown -> IgorColors.pale
    }
    Frame(card.title ?: "sécurité") {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(look.word, style = text.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium, color = color, letterSpacing = 4.sp), textAlign = TextAlign.Center)
            Text(look.detail, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), textAlign = TextAlign.Center)
        }
        look.camera?.let { cam ->
            // Never from the tablet; on the phone, turning the camera private (no more watching) is asked first.
            val call = look.cameraCall.takeIf { !env.tablet }
            var asking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                    .then(if (call != null) Modifier.clickable(role = Role.Switch) {
                        Haptics.touch(view)
                        if (look.cameraConfirm && !asking) asking = true else { asking = false; env.onCall(call) }
                    } else Modifier)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val private = cam == "caméra privée"
                MdiIcon(if (private) "mdi:cctv-off" else "mdi:cctv", if (private) IgorColors.pale else IgorColors.texte, 22.dp)
                Spacer(Modifier.width(10.dp))
                Text(cam, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                if (call != null) Text(
                    if (asking) "toucher encore pour couper" else if (private) "activer" else "couper",
                    style = text.copy(fontSize = 13.sp, color = if (asking) IgorColors.ambre else IgorColors.pale),
                )
            }
        }
    }
}
