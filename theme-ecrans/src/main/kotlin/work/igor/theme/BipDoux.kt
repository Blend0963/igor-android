package work.igor.theme

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper

/**
 * Un bip court (PCM 16 bits, mono) par-dessus la musique, qui baisse le temps du son puis revient : le focus audio
 * transitoire du guidage (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK), comme la voix. Sur le fil principal.
 */
class BipDoux(contexte: Context, private val son: ShortArray, private val frequence: Int) {
    private val audio = contexte.applicationContext.getSystemService(AudioManager::class.java)
    private val principal = Handler(Looper.getMainLooper())
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributs).build()
    private var enCours = false

    fun joue() {
        if (enCours) return
        enCours = true
        var piste: AudioTrack? = null
        fun fini() {
            piste?.let { runCatching { it.release() } }
            runCatching { audio?.abandonAudioFocusRequest(focus) }
            enCours = false
        }
        try {
            audio?.requestAudioFocus(focus)
            val p = AudioTrack.Builder().setAudioAttributes(attributs)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(frequence).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(son.size * 2).build()
            piste = p
            p.write(son, 0, son.size)
            p.play()
            principal.postDelayed(::fini, son.size * 1000L / frequence + 150)
        } catch (_: Exception) { fini() }
    }
}
