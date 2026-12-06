package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import work.igor.voiture.ecrans.PortesAutoradio
import work.igor.voiture.ecrans.HoteAutoradio
import work.igor.voiture.ecrans.demarrage.DemarrageAutoradioOverlay
import work.igor.voiture.ecrans.demarrage.ReglesSonDemarrage
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * L'écran Route de l'autoradio, avec l'habillage de démarrage (croquis 74, 1.4) joué une seule fois par lancement de
 * l'application. L'habillage se coupe au premier toucher ou à la fin (2,2 s) ; « mouvements réduits » le remplace par
 * l'état final. Le son suit le réglage (coupé par défaut) et ne part jamais par-dessus la musique en cours.
 *
 * Non essayé sur le vrai autoradio : le micro, les haut-parleurs et la fluidité sur l'Unisoc ne sont pas connus ici.
 */
@Composable
internal fun DemarrageAutoradioEcran(portes: PortesAutoradio) {
    val ctx = LocalContext.current.applicationContext
    var habillage by remember { mutableStateOf(DemarrageUneFois.aJouer()) }
    if (!habillage) { HoteAutoradio(portes); return }

    val reduit = remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    LaunchedEffect(Unit) {
        if (!reduit && ReglesSonDemarrage.doitJouer(Autoradio.sonDemarrage(), musiqueEnCours(ctx))) runCatching { SonDemarrage.joue(ctx) }
    }
    DemarrageAutoradioOverlay(prete = false, reduit = reduit, onFini = { habillage = false }) { HoteAutoradio(portes) }
}

private fun musiqueEnCours(ctx: Context): Boolean =
    runCatching { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive }.getOrDefault(false)

/** Une seule fois par lancement : l'habillage ne rejoue pas à chaque retour sur l'écran Route. */
private object DemarrageUneFois {
    private val restant = AtomicBoolean(true)
    fun aJouer(): Boolean = restant.getAndSet(false)
}

/**
 * Les huit notes qui montent, et un souffle, du croquis (B4.son). Rendues une fois dans un petit tampon et jouées d'un
 * coup (pas de synthèse en continu) ; très bas, sur la sortie média, et seulement quand rien d'autre ne joue.
 */
private object SonDemarrage {
    private const val SR = 22_050

    fun joue(ctx: Context) {
        val pcm = tampon()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        track.write(pcm, 0, pcm.size)
        track.setNotificationMarkerPosition(pcm.size)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack?) { runCatching { t?.release() } }
            override fun onPeriodicNotification(t: AudioTrack?) {}
        })
        track.play()
    }

    /** Huit demi-tons (0,2,4,7,9,12,14,16) au-dessus de 330 Hz, chacun court, de plus en plus serré. */
    private fun tampon(): ShortArray {
        val demitons = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)
        val duree = 1.9 // s
        val n = (SR * duree).toInt()
        val out = ShortArray(n)
        demitons.forEachIndexed { i, s ->
            val hz = 330.0 * Math.pow(2.0, s / 12.0)
            val depart = (0.15 + Math.pow((i + 1) / 8.0, 1.0 / 3.0) * 0.85)
            val d0 = (depart * SR).toInt()
            val longueur = (0.09 * SR).toInt()
            for (j in 0 until longueur) {
                val idx = d0 + j
                if (idx >= n) break
                val env = exp(-j / (longueur * 0.35))
                val v = sin(2 * PI * hz * j / SR) * env * 0.08
                out[idx] = (out[idx] + (v * Short.MAX_VALUE).toInt().toShort()).toShort()
            }
        }
        return out
    }
}
