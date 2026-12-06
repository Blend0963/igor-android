package work.igor.telephone.voiture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.CallStatus
import work.igor.commun.MessageVoiture
import work.igor.commun.PhoneAction
import work.igor.commun.PhoneState
import work.igor.commun.SiteClient
import work.igor.commun.explorer.guidage.Synthese
import work.igor.telephone.Micro
import work.igor.telephone.Recorder
import work.igor.telephone.actions.RemotePhone
import work.igor.voiture.ecrans.messages.DerouleMessage
import work.igor.voiture.ecrans.messages.EnvoiMessage
import work.igor.voiture.ecrans.messages.EtapeMessage
import work.igor.voiture.ecrans.messages.NouveauxMessages
import work.igor.voiture.ecrans.messages.OuiNon
import work.igor.voiture.ecrans.messages.PiecesMessage
import work.igor.voiture.ecrans.parler.EcouteMicro
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.parler.Verdict
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Les messages du téléphone lus à voix haute sur l'autoradio ([DerouleMessage]) : la voix d'Igor (le MP3 du site, joué
 * en mémoire, jamais écrit), sinon celle de l'autoradio ; la dictée par le micro et la transcription du site (la même
 * chaîne que « Parler à Igor ») ; la réponse par la télécommande (`message_repondre`).
 *
 * Le texte des messages ne vit qu'en mémoire, le temps d'être dit : il n'est ni écrit, ni journalisé, ni montré.
 * La musique est mise en pause pendant tout le déroulé (focus audio AUDIOFOCUS_GAIN_TRANSIENT), puis rendue.
 *
 * Non essayé sur le vrai autoradio : la pause de la musique (chaque lecteur répond au focus à sa façon), le micro et
 * le lecteur MP3 n'y ont pas été entendus.
 */
internal object MessagesAutoradio {
    /** Ce que le déroulé demande au reste de l'autoradio. */
    interface Hote {
        fun client(): SiteClient?
        fun sensibilite(): Sensibilite
        fun microAppel(): Boolean
        fun lectureAuto(): Boolean
    }

    private val _etape = MutableStateFlow<EtapeMessage?>(null)
    val etape: StateFlow<EtapeMessage?> = _etape.asStateFlow()

    private lateinit var app: Context
    private lateinit var hote: Hote
    private lateinit var portee: CoroutineScope
    private var tache: Job? = null
    @Volatile private var boutons: CompletableDeferred<Boolean>? = null
    private val nouveaux = NouveauxMessages()

    fun demarre(ctx: Context, h: Hote, p: CoroutineScope) {
        if (::app.isInitialized) return
        app = ctx.applicationContext; hote = h; portee = p
        p.launch { RemotePhone.state.collect(::arrive) }
    }

    /** L'état du téléphone a changé : les nouveaux messages sont annoncés si la lecture automatique est allumée. */
    private fun arrive(s: PhoneState?) {
        val liste = s?.messages?.liste
        if (liste == null) { nouveaux.oublie(); return }
        val neufs = nouveaux.voit(liste)
        if (neufs.isEmpty() || !hote.lectureAuto() || tache?.isActive == true) return
        if (s.call.status != CallStatus.None) return
        lance(neufs, demande = false)
    }

    /** La carte touchée, ou « lis mes messages » : tous les non-lus montrés, du plus ancien au plus récent. */
    fun lire() {
        val liste = RemotePhone.state.value?.messages?.liste.orEmpty()
        if (liste.isEmpty()) { work.igor.voiture.android.Voiture.signale("Aucun message à lire."); return }
        lance(liste, demande = true)
    }

    fun reponse(oui: Boolean) { boutons?.complete(oui) }

    fun arrete() { tache?.cancel() }

    private fun lance(liste: List<MessageVoiture>, demande: Boolean) {
        if (!::app.isInitialized || tache?.isActive == true) return
        RouteAutoradio.tais()
        tache = portee.launch {
            val pieces = PiecesAndroid(app, hote) { boutons = it }
            try {
                pieces.prend()
                DerouleMessage(pieces) { _etape.value = it }.deroule(liste, demande)
            } finally {
                pieces.rend()
                _etape.value = null
            }
        }
    }

    /** La réponse du téléphone à `message_repondre`, en ce que l'autoradio en dit. */
    fun issue(o: ActionOutcome): EnvoiMessage = when (o) {
        is ActionOutcome.Ok -> EnvoiMessage.Envoye
        is ActionOutcome.Err -> when (o.error) {
            ActionError.NoReply -> EnvoiMessage.PasDeReponse
            ActionError.NotFound -> EnvoiMessage.Introuvable
            ActionError.Offline, ActionError.Timeout -> EnvoiMessage.HorsLigne
            ActionError.Refused -> EnvoiMessage.Refuse
            else -> EnvoiMessage.Echec
        }
    }
}

/** Les pièces Android du déroulé : la voix, le micro, la télécommande. Une instance par déroulé. */
private class PiecesAndroid(
    private val app: Context,
    private val hote: MessagesAutoradio.Hote,
    private val attendBoutons: (CompletableDeferred<Boolean>?) -> Unit,
) : PiecesMessage {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    /** La musique en pause tout le déroulé (et non seulement baissée : le micro écoute entre les phrases). */
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributs).build()
    private var locale: VoixLocale? = null
    /** La voix d'Igor a été refusée une fois : celle de l'autoradio pour le reste du déroulé. */
    private var siteMuet = false

    fun prend() { runCatching { audio?.requestAudioFocus(focus) } }

    fun rend() {
        runCatching { audio?.abandonAudioFocusRequest(focus) }
        locale?.fin(); locale = null
        attendBoutons(null)
    }

    override suspend fun dit(phrase: String) {
        if (!siteMuet) {
            val mp3 = hote.client()?.let { c ->
                withTimeoutOrNull(8_000) {
                    withContext(Dispatchers.IO) { try { c.tts(phrase) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
                }
            }
            if (mp3 is Synthese.Audio && joue(mp3.mp3)) return
            siteMuet = true
        }
        (locale ?: VoixLocale(app, attributs).also { locale = it }).dit(phrase)
    }

    override suspend fun ecoute(): String? {
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val c = hote.client() ?: return null
        val r = Recorder(app)
        val son = try {
            withTimeoutOrNull(DICTEE_MS) { enregistre(r) }
        } finally {
            r.stopQuietly()
        } ?: return null
        return withContext(Dispatchers.IO) {
            try { c.transcribe(son, Recorder.MIME) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }

    /** L'enregistrement jusqu'à la fin de la phrase ([EcouteMicro], la sensibilité réglée) ; null : rien entendu. */
    private suspend fun enregistre(r: Recorder): ByteArray? {
        try { r.start(Micro.sources(autoradio = true, appel = hote.microAppel())) {} } catch (e: CancellationException) { throw e } catch (_: Exception) { return null }
        val e = EcouteMicro(hote.sensibilite())
        val t0 = SystemClock.elapsedRealtime()
        while (r.recording) {
            delay(100)
            when (e.lit(r.amplitude(), SystemClock.elapsedRealtime() - t0).verdict) {
                Verdict.Continue -> {}
                Verdict.Fini -> break
                Verdict.Rien -> return null
            }
        }
        return r.stop()
    }

    /** Oui ou non : le premier des deux, le bouton touché ou le mot dit (deux écoutes au plus). */
    override suspend fun ouiNon(): Boolean? = withTimeoutOrNull(OUI_NON_MS) {
        val d = CompletableDeferred<Boolean>()
        attendBoutons(d)
        try {
            coroutineScope {
                val voix = launch {
                    repeat(2) {
                        val r = ecoute()?.let(OuiNon::lit)
                        if (r != null) { d.complete(r); return@launch }
                    }
                }
                try { d.await() } finally { voix.cancel() }
            }
        } finally {
            attendBoutons(null)
        }
    }

    override suspend fun envoie(id: String, texte: String): EnvoiMessage {
        val c = hote.client() ?: return EnvoiMessage.HorsLigne
        return withContext(Dispatchers.IO) {
            try { MessagesAutoradio.issue(c.remote(PhoneAction.MessageReply(id, texte))) } catch (e: CancellationException) { throw e } catch (_: Exception) { EnvoiMessage.HorsLigne }
        }
    }

    override suspend fun marqueLu(id: String) {
        val c = hote.client() ?: return
        withContext(Dispatchers.IO) { try { c.remote(PhoneAction.MessageRead(id)) } catch (e: CancellationException) { throw e } catch (_: Exception) {} }
    }

    /** Le MP3 joué depuis la mémoire (jamais écrit sur le disque) ; faux s'il n'a pas pu l'être. */
    private suspend fun joue(mp3: ByteArray): Boolean = suspendCancellableCoroutine { c ->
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

    private companion object {
        /** Un oui ou un non attendu : au plus ce temps (les boutons et la voix), puis on passe. */
        const val OUI_NON_MS = 15_000L
        /** Une dictée : au plus ce temps. */
        const val DICTEE_MS = 30_000L
    }
}

/** Le MP3 de la voix d'Igor, lu depuis la mémoire. */
private class EnMemoire(private val b: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= b.size) return -1
        val n = minOf(size.toLong(), b.size - position).toInt()
        System.arraycopy(b, position.toInt(), buffer, offset, n)
        return n
    }
    override fun getSize(): Long = b.size.toLong()
    override fun close() {}
}

/** La voix de l'autoradio (synthèse d'Android), quand celle d'Igor n'est pas là. */
private class VoixLocale(ctx: Context, private val attributs: AudioAttributes) : TextToSpeech.OnInitListener {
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

    fun fin() { runCatching { tts.stop() }; runCatching { tts.shutdown() } }
}
