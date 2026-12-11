package work.igor.telephone

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.RepliVoix
import work.igor.commun.explorer.guidage.Synthese
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.voiture.EnMemoire
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * La voix d'Igor dans « Demander à Igor » ([AskActivity]) : chaque morceau (600 caractères au plus, [ParoleReponse])
 * est demandé au site (`POST /site/app/igor/tts`) et joué depuis la mémoire ; quand le site ne le peut pas (503 « aucune
 * voix réglée », 502, réseau, trop lent…), la voix du téléphone le dit, sans rien afficher. Le délai avant de redemander
 * au site est celui du guidage ([RepliVoix], gardé pour tout le processus). Le focus audio est demandé en transitoire
 * le temps de la réponse, puis rendu.
 *
 * Écrit d'après la documentation d'Android ; pas encore entendu sur l'appareil.
 */
class VoixReponse(private val ctx: Context, private val portee: CoroutineScope) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(ATTRIBUTS).build()
    private var locale: VoixLocale? = null
    private var tache: Job? = null

    /** Dit [morceaux] dans l'ordre (la voix d'avant se tait) ; le travail rendu finit quand tout est dit (ou coupé). */
    fun dit(morceaux: List<String>): Job? {
        coupe()
        if (morceaux.isEmpty()) return null
        return portee.launch {
            runCatching { audio?.requestAudioFocus(focus) }
            try {
                for (m in morceaux) unMorceau(m)
            } finally {
                runCatching { audio?.abandonAudioFocusRequest(focus) }
            }
        }.also { tache = it }
    }

    /** La voix en cours se tait (nouvelle écoute, bouton clavier, fermeture). */
    fun coupe() { tache?.cancel(); tache = null; locale?.tais() }

    /** Le volet s'en va : tout se tait, la voix du téléphone est rendue. */
    fun ferme() { coupe(); locale?.fin(); locale = null }

    private suspend fun unMorceau(m: String) {
        // Le site injoignable (mode dégradé) : sa voix aussi ; la voix du téléphone tout de suite.
        if (repli.igorPossible() && House.etat.value != work.igor.commun.horsligne.EtatMaison.SITE_INJOIGNABLE) {
            val r = withTimeoutOrNull(ATTENTE_MS) {
                withContext(Dispatchers.IO) { appelCoeur(ctx.applicationContext, ATTENTE_MS.toInt()) { it.tts(m) } }.getOrElse { Synthese.Refus(RefusVoix.RESEAU) }
            } ?: Synthese.Refus(RefusVoix.LENTE)
            when (r) {
                is Synthese.Audio -> { if (joueMp3(r.mp3, ATTRIBUTS)) { repli.reussi(); return }; repli.note(RefusVoix.PANNE) }
                is Synthese.Refus -> repli.note(r.raison)
            }
        }
        (locale ?: VoixLocale(ctx, ATTRIBUTS).also { locale = it }).dit(m)
    }

    private companion object {
        val ATTRIBUTS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        /** Une réponse attend sa voix au plus ce temps par morceau ; au-delà, le téléphone la dit. */
        const val ATTENTE_MS = 8_000L
        /** Pour tout le processus : un site sans voix réglée n'est pas redemandé à chaque réponse. */
        val repli = RepliVoix(System::currentTimeMillis)
    }
}

/** Le MP3 de la voix d'Igor joué depuis la mémoire (jamais écrit sur le disque) ; faux s'il n'a pas pu l'être. */
internal suspend fun joueMp3(mp3: ByteArray, attributs: AudioAttributes): Boolean = suspendCancellableCoroutine { c ->
    val mp = MediaPlayer()
    val libre = AtomicBoolean(false)
    fun libere() { if (libre.compareAndSet(false, true)) runCatching { mp.release() } }
    try {
        mp.setAudioAttributes(attributs)
        mp.setDataSource(EnMemoire(mp3))
        mp.setOnCompletionListener { libere(); if (c.isActive) c.resume(true) }
        mp.setOnErrorListener { _, _, _ -> libere(); if (c.isActive) c.resume(false); true }
        mp.setOnPreparedListener { it.start() }
        mp.prepareAsync()
    } catch (_: Exception) {
        libere(); if (c.isActive) c.resume(false)
    }
    c.invokeOnCancellation { if (!libre.get()) runCatching { mp.stop() }; libere() }
}

/** La voix du téléphone (synthèse d'Android), quand celle d'Igor n'est pas là. */
internal class VoixLocale(ctx: Context, private val attributs: AudioAttributes) : TextToSpeech.OnInitListener {
    private val pret = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(ctx.applicationContext, this)
    private val attentes = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            runCatching { tts.language = java.util.Locale.FRANCE }
            runCatching { tts.setAudioAttributes(attributs) }
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { utteranceId?.let { attentes.remove(it)?.complete(Unit) } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { utteranceId?.let { attentes.remove(it)?.complete(Unit) } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { attentes.remove(it)?.complete(Unit) } }
            })
        }
        pret.complete(status == TextToSpeech.SUCCESS)
    }

    suspend fun dit(phrase: String) {
        if (withTimeoutOrNull(5_000) { pret.await() } != true) return
        val cle = java.util.UUID.randomUUID().toString()
        val d = CompletableDeferred<Unit>()
        attentes[cle] = d
        if (tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, cle) != TextToSpeech.SUCCESS) { attentes.remove(cle); return }
        try {
            // Au plus le temps de dire 500 caractères lentement.
            withTimeoutOrNull(60_000) { d.await() }
        } catch (e: CancellationException) {
            runCatching { tts.stop() }
            throw e
        } finally {
            attentes.remove(cle)
        }
    }

    /** Se tait, sans s'éteindre. */
    fun tais() { runCatching { tts.stop() } }

    fun fin() { runCatching { tts.stop() }; runCatching { tts.shutdown() } }
}
