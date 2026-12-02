package work.igor.telephone.position

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * « Relais GPS » (autoradio), à poser dans la page des réglages (chantier A),
 * pour le rôle `autoradio` : l'interrupteur (gardé dans [PositionPrefs]), si
 * Igor est choisi comme « application de position fictive » (revu au retour
 * des options pour les développeurs), et le bouton qui les ouvre. `status` :
 * celui du relais, s'il tourne. `onChange` : appelé après le changement.
 */
@Composable
fun RelaySettings(status: GpsRelay.Status? = null, onChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { PositionPrefs(context) }
    var on by remember { mutableStateOf(prefs.gpsRelay) }
    var chosen by remember { mutableStateOf(LocationAccess.mockAppChosen(context)) }
    var fine by remember { mutableStateOf(LocationAccess.fine(context)) }
    LifecycleResumeEffect(Unit) {
        chosen = LocationAccess.mockAppChosen(context)
        fine = LocationAccess.fine(context)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { fine = LocationAccess.fine(context) }
    RelaySettingsView(
        on = on, mockAppChosen = chosen, fineLocation = fine, status = status,
        onToggle = { v ->
            on = v
            prefs.gpsRelay = v
            if (v && !fine) ask.launch(LocationAccess.foreground)
            onChange(v)
        },
        onDeveloperOptions = { openDeveloperOptions(context) },
        onAskLocation = { ask.launch(LocationAccess.foreground) },
    )
}

/** The developer options, where the « application de position fictive » is chosen; Android's settings if a car radio hides them. */
fun openDeveloperOptions(context: Context) {
    val flags = Intent.FLAG_ACTIVITY_NEW_TASK
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(flags))
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(flags)) }
    }
}

/** The same, without Android: drawn as it is (captures). */
@Composable
fun RelaySettingsView(
    on: Boolean,
    mockAppChosen: Boolean,
    fineLocation: Boolean,
    status: GpsRelay.Status?,
    onToggle: (Boolean) -> Unit,
    onDeveloperOptions: () -> Unit,
    onAskLocation: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SettingSwitch("Relais GPS", on, onToggle)
        Note("Les positions du téléphone deviennent le GPS de l'autoradio. Si le GPS de la voiture a sa propre position, il garde la main.")
        if (!on) return@Column
        if (mockAppChosen) Note("Igor est l'application de position fictive.")
        else Note("Choisissez Igor comme « application de position fictive » dans les options pour les développeurs.", warn = true)
        Action("Ouvrir les options pour les développeurs", onDeveloperOptions)
        if (!fineLocation) {
            Action("Autoriser la position", onAskLocation)
            Note("Pour voir si le GPS de la voiture a sa propre position.")
        }
        // Not chosen is already said above.
        if (!(status == GpsRelay.Status.NeedsMockApp && !mockAppChosen)) relayText(status)?.let { Note(it, warn = status == GpsRelay.Status.NeedsMockApp || status is GpsRelay.Status.Refused) }
    }
}

private fun relayText(s: GpsRelay.Status?): String? = when (s) {
    null, GpsRelay.Status.Off -> null
    GpsRelay.Status.Waiting -> "En attente d'une position du téléphone."
    is GpsRelay.Status.Relaying -> "Position de « ${s.from} » relayée à ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date(s.at))}."
    GpsRelay.Status.CarGps -> "Le GPS de la voiture a sa position : il garde la main."
    GpsRelay.Status.NeedsMockApp -> "Android refuse : Igor n'est pas l'application de position fictive."
    is GpsRelay.Status.Refused -> s.reason
}
