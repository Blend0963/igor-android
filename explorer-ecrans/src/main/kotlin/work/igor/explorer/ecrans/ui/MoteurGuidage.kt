package work.igor.explorer.ecrans.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.Parleur
import java.util.Locale

/**
 * Le moteur du guidage (Navigation) tant que l'écran d'Explorer est là, avec la voix d'Android et les préférences de
 * l'appareil. Rien sans igor-geo (appareil non appairé, captures) ni en mode d'inspection : ni voix, ni réseau.
 */
@Composable
fun MoteurGuidage(etat: ExplorerEtat, ctx: ContexteExplorer) {
    if (LocalInspectionMode.current || ctx.geo == null) return
    val contexte = LocalContext.current.applicationContext
    val parleur = remember { ParleurAndroid(contexte) }
    DisposableEffect(parleur) { onDispose { parleur.ferme() } }
    LaunchedEffect(etat, ctx.geo, ctx.carte) {
        Navigation(etat, ctx.geo, ctx.carte, parleur, MemoireAndroid(contexte)).suis()
    }
}

/** Les choix du guidage (voix, carburant, mode, évitements), gardés dans les préférences de l'appareil. */
private class MemoireAndroid(contexte: Context) : Memoire {
    private val prefs = contexte.getSharedPreferences("explorer_guidage", Context.MODE_PRIVATE)
    override fun lis(cle: String): String? = prefs.getString(cle, null)
    override fun ecris(cle: String, valeur: String) { prefs.edit().putString(cle, valeur).apply() }
}

/**
 * La voix du guidage : TextToSpeech en français, comme un guidage (la musique baisse pendant la phrase). Une phrase
 * remplace celle en cours (la plus récente est la bonne).
 */
private class ParleurAndroid(contexte: Context) : Parleur {
    private val audio = contexte.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= 26)
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributs).build() else null
    @Volatile private var pret = false
    private val tts: TextToSpeech = TextToSpeech(contexte) { statut ->
        if (statut == TextToSpeech.SUCCESS) pret = true
    }

    init {
        tts.setAudioAttributes(attributs)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { rends() }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { rends() }
        })
    }

    override fun dis(texte: String) {
        if (!pret || texte.isBlank()) return
        if (tts.voice?.locale?.language != "fr") tts.language = Locale.FRANCE
        focus?.let { audio.requestAudioFocus(it) }
        tts.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "guidage")
    }

    private fun rends() { focus?.let { audio.abandonAudioFocusRequest(it) } }

    fun ferme() { runCatching { tts.stop(); tts.shutdown() }; rends() }
}
