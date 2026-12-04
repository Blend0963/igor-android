package work.igor.explorer.ecrans.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.explorer.ecrans.etat.Lecteur
import java.io.File
import kotlin.coroutines.resume

/**
 * Joue une phrase de la voix d'Igor (un MP3 rendu par le site) comme un guidage : sur le flux de navigation
 * (USAGE_ASSISTANCE_NAVIGATION_GUIDANCE), la musique baissée le temps de la phrase (focus audio transitoire avec
 * atténuation). Le son passe par un fichier du cache de l'application (« voix-igor »), effacé dès la phrase dite ;
 * ce qui resterait d'une fois précédente (application tuée en parlant) est effacé au démarrage.
 *
 * À appeler depuis le fil principal (les retours de MediaPlayer y arrivent). Écrit d'après la documentation
 * d'Android, pas essayé sur l'appareil.
 */
internal class LecteurMp3(contexte: Context) : Lecteur {
    private val audio = contexte.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val dossier = File(contexte.cacheDir, "voix-igor")
    private var numero = 0

    init { runCatching { dossier.listFiles()?.forEach { it.delete() } } }

    override fun muet(): Boolean = runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1) == 0

    override suspend fun joue(mp3: ByteArray): Boolean {
        val fichier = withContext(Dispatchers.IO) {
            runCatching { dossier.mkdirs(); File(dossier, "phrase-${numero++}.mp3").also { it.writeBytes(mp3) } }.getOrNull()
        } ?: return false
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributs).build()
        var lecteur: MediaPlayer? = null
        try {
            // Une phrase qui ne finirait jamais (lecteur bloqué) ne retient pas la file : elle compte pour dite.
            return withTimeoutOrNull(DUREE_MAX_MS) {
                suspendCancellableCoroutine { suite ->
                    fun rends(ok: Boolean) { if (suite.isActive) suite.resume(ok) }
                    try {
                        val m = MediaPlayer()
                        lecteur = m
                        m.setAudioAttributes(attributs)
                        m.setDataSource(fichier.absolutePath)
                        m.setOnPreparedListener { pret ->
                            runCatching { audio.requestAudioFocus(focus); pret.start() }.onFailure { rends(false) }
                        }
                        m.setOnCompletionListener { rends(true) }
                        m.setOnErrorListener { _, _, _ -> rends(false); true }
                        m.prepareAsync()
                    } catch (e: Exception) {
                        rends(false)
                    }
                }
            } ?: true
        } finally {
            runCatching { lecteur?.release() }
            runCatching { audio.abandonAudioFocusRequest(focus) }
            withContext(NonCancellable + Dispatchers.IO) { runCatching { fichier.delete() } }
        }
    }

    private companion object {
        const val DUREE_MAX_MS = 30_000L
    }
}
