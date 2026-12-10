package work.igor.telephone.montre

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.montre.GesteTrouver
import work.igor.commun.montre.TrouverRegles
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.IgorColors
import work.igor.telephone.R
import work.igor.telephone.VolumeAlarme
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/**
 * « Trouver le téléphone » lancé de la montre : la sonnerie d'alarme (flux alarme, volume au maximum le temps de
 * sonner puis remis, donc même en silencieux) et une notification plein écran « Votre montre cherche le téléphone »
 * avec « Arrêter ». Elle s'arrête toujours : sur l'arrêt de la montre, sur « Arrêter » (la notification ou l'écran),
 * ou après 2 minutes ([TrouverRegles.DUREE_MS]).
 */
object TrouverMontre {
    private const val CANAL = "montre-trouver"
    const val NOTIF_ID = 610
    private val main = Handler(Looper.getMainLooper())
    private var lecteur: MediaPlayer? = null
    private var volumePris = false
    private val fin = Runnable { appli?.let(::arrete) }
    private var appli: Context? = null

    private val _sonne = MutableStateFlow(false)
    /** Le téléphone sonne pour la montre (l'écran plein se ferme quand il repasse à faux). */
    val sonne: StateFlow<Boolean> = _sonne.asStateFlow()

    fun demande(ctx: Context, sorte: SorteDemande) {
        val c = ctx.applicationContext
        when (TrouverRegles.geste(sorte, Montre.reglages(c).trouverTelephone)) {
            GesteTrouver.Sonner -> main.post { sonne(c) }
            GesteTrouver.Arreter -> main.post { arrete(c) }
            null -> {}
        }
    }

    private fun sonne(c: Context) {
        arrete(c)
        appli = c
        _sonne.value = true
        // La minuterie d'abord : quoi qu'il arrive ensuite, l'arrêt est prévu.
        main.postDelayed(fin, TrouverRegles.DUREE_MS)
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val uri = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE)
            ?: android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        try {
            VolumeAlarme.prends(am); volumePris = true
            lecteur = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(c, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            arrete(c)
            return
        }
        notifie(c)
    }

    /** Arrête tout ; sans effet si rien ne sonne. Toujours sur le fil principal. */
    fun arrete(ctx: Context) {
        val c = ctx.applicationContext
        main.removeCallbacks(fin)
        lecteur?.let { runCatching { it.stop() }; runCatching { it.release() } }
        lecteur = null
        if (volumePris) { volumePris = false; VolumeAlarme.rends(c.getSystemService(Context.AUDIO_SERVICE) as AudioManager) }
        runCatching { NotificationManagerCompat.from(c).cancel(NOTIF_ID) }
        _sonne.value = false
    }

    private fun notifie(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Trouver le téléphone", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Quand la montre cherche le téléphone : il sonne, même en silencieux."
                setSound(null, null)
            })
        val ecran = PendingIntent.getActivity(c, 11, Intent(c, TrouverActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val arret = PendingIntent.getBroadcast(c, 12, Intent(c, ArretTrouver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(TITRE)
            .setContentText("Touchez « Arrêter » pour la faire taire.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(ecran, true)
            .setContentIntent(ecran)
            .setDeleteIntent(arret)
            .addAction(0, "Arrêter", arret)
            .setTimeoutAfter(TrouverRegles.DUREE_MS)
            .build()
        try { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) } catch (_: SecurityException) {}
    }

    const val TITRE = "Votre montre cherche le téléphone"
}

/** « Arrêter » de la notification (ou la notification effacée). Privé (non exporté). */
class ArretTrouver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = TrouverMontre.arrete(context)
}

/** L'écran plein, même verrouillé : « Votre montre cherche le téléphone », et « Arrêter ». Privé (non exporté). */
class TrouverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        setContent {
            val sonne by TrouverMontre.sonne.collectAsState()
            LaunchedEffect(sonne) { if (!sonne) finish() }
            TrouverVue { TrouverMontre.arrete(this); finish() }
        }
    }
}

@Composable
fun TrouverVue(onArreter: () -> Unit) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(TrouverMontre.TITRE, style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
        Text("Il sonne, même en silencieux, deux minutes au plus.", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale, textAlign = TextAlign.Center), modifier = Modifier.padding(top = 10.dp))
        Bouton("Arrêter", onArreter, Modifier.padding(top = 36.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
    }
}
