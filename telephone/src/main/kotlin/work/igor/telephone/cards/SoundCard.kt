package work.igor.telephone.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Presence
import work.igor.commun.ServiceCall
import work.igor.commun.SoundCard
import work.igor.commun.soundLook
import work.igor.commun.soundVolumeText
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import kotlin.math.roundToInt

/**
 * « Son du salon »: the television's volume (sent when the finger lets go,
 * as the music's), Bluetooth on or off, « Appairer », « Déconnecter », and
 * the device connected. A missing entity hides its control; one not
 * answering greys it.
 */
@Composable
fun SoundView(card: SoundCard, env: CardEnv) {
    val view = LocalView.current
    val look = soundLook(card, env.states)
    Frame(card.title) {
        if (look.volumePresence != Presence.Absent) {
            val o = look.volume
            var held by remember(card.volume, o?.value) { mutableStateOf<Float?>(null) }
            val shown = o?.let { soundVolumeText(it, held ?: it.value) } ?: "injoignable"
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Volume", style = text.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text(shown, style = text.copy(fontSize = 15.sp, color = if (o == null) IgorColors.sourd else IgorColors.texte))
            }
            if (o != null) {
                val steps = (((o.max - o.min) / o.step).roundToInt() - 1).coerceIn(0, 200)
                Slider(
                    value = held ?: o.value, onValueChange = { held = it }, valueRange = o.min..o.max,
                    steps = if (steps <= 100) steps else 0,
                    onValueChangeFinished = { held?.let { env.onCall(o.call(it)) }; held = null },
                    modifier = Modifier.semantics { contentDescription = "Volume" },
                    colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = IgorColors.texte, inactiveTrackColor = IgorColors.carte2,
                        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                )
            } else {
                Box(Modifier.fillMaxWidth().padding(vertical = 18.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.carte2))
            }
        }
        if (look.bluetoothPresence != Presence.Absent) {
            val on = look.bluetoothOn
            val call = look.bluetoothCall
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                    .alpha(if (call == null) .45f else 1f)
                    .semantics { stateDescription = if (on) "oui" else "non" }
                    .clickable(enabled = call != null, role = Role.Switch) { call?.let { Haptics.touch(view); env.onCall(it) } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Bluetooth", style = text.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                Box(Modifier.width(40.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (on) IgorColors.texte else IgorColors.trait).padding(3.dp),
                    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(if (on) IgorColors.fond else IgorColors.sourd))
                }
            }
        }
        val buttons = listOfNotNull(
            Triple("Appairer", look.pairCall, look.pairPresence).takeIf { look.pairPresence != Presence.Absent },
            Triple("Déconnecter", look.disconnectCall, look.disconnectPresence).takeIf { look.disconnectPresence != Presence.Absent },
        )
        if (buttons.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons.forEach { (label, call, _) -> SoundButton(label, call, Modifier.weight(1f)) { Haptics.touch(view); env.onCall(it) } }
        }
        Text(
            look.device, style = text.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SoundButton(label: String, call: ServiceCall?, modifier: Modifier, onCall: (ServiceCall) -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2).alpha(if (call == null) .45f else 1f)
            .clickable(enabled = call != null, role = Role.Button) { call?.let(onCall) }.padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = text.copy(fontSize = 14.sp), maxLines = 1) }
}
