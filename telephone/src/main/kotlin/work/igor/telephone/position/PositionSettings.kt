package work.igor.telephone.position

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import work.igor.telephone.Barlow
import work.igor.telephone.IgorColors
import work.igor.telephone.Toggle

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** What the position may do on this phone. */
enum class LocationGrant { None, Coarse, WhileOpen, Always }

/**
 * « Position du téléphone », dans la page des réglages (rôles téléphone) :
 * l'interrupteur (gardé dans [PositionPrefs]), l'état des autorisations, et
 * les demandes d'autorisation (la position, puis « Toujours autoriser » à
 * part, Android 10 et plus). `status` : celui de l'envoyeur, s'il tourne.
 * `onChange` : appelé après le changement du réglage et après chaque réponse
 * aux autorisations (pour relancer [PositionSender] : [PositionLink.refresh]).
 */
@Composable
fun PositionSettings(status: PositionSender.Status? = null, onChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { PositionPrefs(context) }
    var on by remember { mutableStateOf(prefs.phonePosition) }
    var grant by remember { mutableStateOf(grantOf(context)) }
    LifecycleResumeEffect(Unit) {
        // Granted meanwhile in Android's settings: the sender tries again.
        val now = grantOf(context)
        if (now != grant) { grant = now; onChange(on) }
        onPauseOrDispose {}
    }
    val askForeground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grant = grantOf(context); onChange(on) }
    val askBackground = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { grant = grantOf(context); onChange(on) }
    if (work.igor.telephone.page205.dansLeSocle) return work.igor.telephone.page205.LignePosition(
        on, grant, statusText(status),
        onChange = { v -> on = v; prefs.phonePosition = v; if (v && grant == LocationGrant.None) askForeground.launch(LocationAccess.foreground); onChange(v) },
        onDroit = { askForeground.launch(LocationAccess.foreground) },
        onToujours = LocationAccess.background?.let { p -> { askBackground.launch(p) } },
    )
    PositionSettingsView(
        on = on, grant = grant, status = status,
        onToggle = { v ->
            on = v
            prefs.phonePosition = v
            if (v && grant == LocationGrant.None) askForeground.launch(LocationAccess.foreground)
            onChange(v)
        },
        onAskForeground = { askForeground.launch(LocationAccess.foreground) },
        onAskBackground = LocationAccess.background?.let { p -> { askBackground.launch(p) } },
    )
}

private fun grantOf(c: android.content.Context) = when {
    !LocationAccess.any(c) -> LocationGrant.None
    !LocationAccess.fine(c) -> LocationGrant.Coarse
    !LocationAccess.inBackground(c) -> LocationGrant.WhileOpen
    else -> LocationGrant.Always
}

/** The same, without Android: drawn as it is (captures). */
@Composable
fun PositionSettingsView(
    on: Boolean,
    grant: LocationGrant,
    status: PositionSender.Status?,
    onToggle: (Boolean) -> Unit,
    onAskForeground: () -> Unit,
    onAskBackground: (() -> Unit)?,
) {
    Column(Modifier.fillMaxWidth()) {
        // Croquis 172, planche A : l'interrupteur et l'action à faire (en ambre) dans une même carte.
        work.igor.telephone.Groupe {
            work.igor.telephone.Toggle("Position du téléphone", on, onToggle,
                detail = "Envoyée au site d'Igor par le GPS et le réseau d'Android : toutes les 30 secondes au plus en déplacement, sinon toutes les 10 minutes.")
            if (on) when (grant) {
                LocationGrant.None -> work.igor.telephone.LigneAction("Autoriser la position", onAskForeground, warn = true)
                LocationGrant.Coarse -> work.igor.telephone.LigneAction("Autoriser la position précise", onAskForeground, warn = true)
                LocationGrant.WhileOpen -> if (onAskBackground != null)
                    work.igor.telephone.LigneAction(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Choisir « Toujours autoriser »" else "Autoriser aussi en arrière-plan", onAskBackground, warn = true)
                LocationGrant.Always -> {}
            }
        }
        if (!on) return@Column
        if (grant == LocationGrant.WhileOpen && onAskBackground != null) Note("Sans cela, la position ne part que pendant que la connexion d'Igor est au premier plan.")
        statusText(status)?.let { Note(it) }
    }
}

private fun statusText(s: PositionSender.Status?): String? = when (s) {
    null, PositionSender.Status.Off -> null
    PositionSender.Status.NoPermission -> "En attente de l'autorisation."
    PositionSender.Status.NoProvider -> "Ni GPS ni position par le réseau sur cet appareil."
    PositionSender.Status.Waiting -> "En attente d'une première position."
    is PositionSender.Status.Sent -> "Position envoyée à ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(s.at))}."
    PositionSender.Status.NotAllowed -> "Le site n'accepte pas la position de cet appareil (page « Appareils » du site)."
    is PositionSender.Status.Failed -> s.reason
}

/** The same switch as the rest of the settings page (drawn in Igor's colours, no Material look). */
@Composable
internal fun SettingSwitch(label: String, on: Boolean, onToggle: (Boolean) -> Unit) = Toggle(label, on, onToggle)

@Composable
internal fun Note(text: String, warn: Boolean = false) {
    Text(text, style = style.copy(color = if (warn) IgorColors.ambre else IgorColors.sourd, fontSize = 12.5.sp), modifier = Modifier.padding(top = 6.dp))
}

@Composable
internal fun Action(label: String, onClick: () -> Unit) {
    Text(
        label, style = style.copy(fontSize = 15.sp, color = IgorColors.ambre),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
    )
}
