package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * La seule voix de l'autoradio pour la route : les consignes du guidage (`Parole`) et ce qu'Igor dit de lui-même
 * (`SortieIgor.aDire`). Attributs audio du guidage ; la musique est baissée le temps de la phrase
 * (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK), puis rendue. [fini] reçoit la clé de chaque phrase dite (ou coupée).
 *
 * Non essayé sur le vrai autoradio : le moteur de synthèse et la façon dont l'autoradio baisse sa musique varient.
 */
class VoixRoute(context: Context, private val fini: (String) -> Unit) : TextToSpeech.OnInitListener {
    private val principal = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributs).build()
    private val tts = TextToSpeech(context.applicationContext, this)
    private var pret = false
    private val enAttente = ArrayDeque<Pair<String, String>>()
    private val enCours = HashSet<String>()

    /** Une phrase : dite dès que possible, après celles qui attendent ; [cle] revient par [fini]. */
    fun dit(texte: String, cle: String) {
        principal.post {
            if (!pret) { enAttente += texte to cle; return@post }
            parle(texte, cle)
        }
    }

    /** Tout se tait (l'écran se ferme, Parler à Igor s'ouvre). */
    fun coupe() {
        principal.post {
            enAttente.clear()
            runCatching { tts.stop() }
            enCours.toList().forEach(::termine)
        }
    }

    private fun parle(texte: String, cle: String) {
        runCatching { audio?.requestAudioFocus(focus) }
        enCours += cle
        if (tts.speak(texte, TextToSpeech.QUEUE_ADD, null, cle) != TextToSpeech.SUCCESS) termine(cle)
    }

    override fun onInit(status: Int) {
        principal.post {
            if (status != TextToSpeech.SUCCESS) { enAttente.toList().forEach { fini(it.second) }; enAttente.clear(); return@post }
            runCatching { tts.language = Locale.FRANCE }
            runCatching { tts.setAudioAttributes(attributs) }
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { utteranceId?.let { principal.post { termine(it) } } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { utteranceId?.let { principal.post { termine(it) } } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { principal.post { termine(it) } } }
            })
            pret = true
            while (enAttente.isNotEmpty()) enAttente.removeFirst().let { (t, c) -> parle(t, c) }
        }
    }

    private fun termine(cle: String) {
        if (!enCours.remove(cle)) return
        if (enCours.isEmpty()) runCatching { audio?.abandonAudioFocusRequest(focus) }
        runCatching { fini(cle) }
    }
}
