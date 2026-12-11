package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A line of the conversation: who said it, and from Igor, what he did and the cards that answer. */
data class Said(
    val fromMe: Boolean,
    val text: String,
    val done: List<String> = emptyList(),
    val scene: List<Card> = emptyList(),
    val failed: Boolean = false,
    /** Les images parties avec cette question (montrées « 1 image »), jamais gardées ici. */
    val pieces: Int = 0,
    /** Igor a compris qu'il faut écouter la musique : l'appareil lance la reconnaissance ([work.igor.commun.musique.MusiqueParIgor]). */
    val ecouteMusique: Boolean = false,
)

enum class Busy { Transcribing, Thinking }

/** The conversation with Igor in the application: written, or spoken and transcribed by the site. */
class Talk(
    private val ask: suspend (String) -> Reply,
    private val transcribe: suspend (ByteArray, String) -> String,
    /** La question avec des images (K3) ; sans lui, les images ne partent pas. */
    private val askWith: (suspend (String, List<work.igor.commun.coeur.ImageJointe>) -> Reply)? = null,
    /**
     * Une question dite au micro ([spoken]), ou posée dans l'assistant vocal ([say] avec voix) : le site la reçoit avec
     * `"voix": true` et répond dans le style de la voix (courte, sans Markdown). Sans lui, elle part comme une question
     * tapée.
     */
    private val askSpoken: (suspend (String) -> Reply)? = null,
) {
    private val _lines = MutableStateFlow<List<Said>>(emptyList())
    val lines: StateFlow<List<Said>> = _lines.asStateFlow()
    private val _busy = MutableStateFlow<Busy?>(null)
    val busy: StateFlow<Busy?> = _busy.asStateFlow()

    /**
     * Une question tapée. [voix] : posée dans l'assistant vocal (« que du vocal ») : la réponse prend le style de la voix
     * même tapée ; la conversation écrite et les fils ne le mettent jamais.
     */
    suspend fun say(text: String, images: List<work.igor.commun.coeur.ImageJointe> = emptyList(), voix: Boolean = false) =
        pose(text, images, dite = voix)

    private suspend fun pose(text: String, images: List<work.igor.commun.coeur.ImageJointe>, dite: Boolean) {
        if (images.isNotEmpty()) {
            val why = work.igor.commun.coeur.Images.probleme(images) ?: if (askWith == null) "Les images ne passent pas encore ici." else null
            if (why != null) { add(Said(false, why, failed = true)); return }
        }
        val q = work.igor.commun.coeur.Images.question(text.take(2000), images) ?: return
        add(Said(true, q, pieces = images.size))
        _busy.value = Busy.Thinking
        try {
            val r = when {
                images.isNotEmpty() -> askWith!!(q, images)
                dite && askSpoken != null -> askSpoken.invoke(q)
                else -> ask(q)
            }
            add(Said(false, r.text, r.done, r.scene.map(Card::of), ecouteMusique = r.ecouteMusique))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            add(Said(false, reason(e), failed = true))
        } finally {
            _busy.value = null
        }
    }

    /**
     * [prend] : une phrase que l'appareil fait lui-même (« lis mes messages » sur l'autoradio) ; elle ne part pas à Igor
     * et n'entre pas dans le fil. Vrai si elle a été prise.
     */
    suspend fun spoken(audio: ByteArray, mime: String, prend: (String) -> Boolean = { false }): Boolean =
        entendu(prend) { transcribe(audio, mime) }

    /**
     * Comme [spoken], le texte venant de [ecoute] : le micro en direct (demande 13) rend le texte final lui-même, ou
     * passe au secours (la transcription de l'enregistrement entier) ; une erreur est dite dans la conversation.
     */
    suspend fun entendu(prend: (String) -> Boolean = { false }, ecoute: suspend () -> String): Boolean {
        _busy.value = Busy.Transcribing
        val heard = try {
            ecoute()
        } catch (e: CancellationException) {
            _busy.value = null
            throw e
        } catch (e: Exception) {
            _busy.value = null
            add(Said(false, reason(e), failed = true))
            return false
        }
        _busy.value = null
        if (heard.isNotBlank() && prend(heard)) return true
        if (heard.isBlank()) add(Said(false, "Je n'ai rien entendu.", failed = true)) else pose(heard, emptyList(), dite = true)
        return false
    }

    /** Forgotten with the phone. */
    fun clear() { _lines.value = emptyList(); _busy.value = null }

    /** The recording stopped with no voice in it. */
    fun heardNothing() = add(Said(false, "Je n'ai rien entendu.", failed = true))

    private fun reason(e: Exception) = when (e) {
        is SiteException -> e.message ?: "Le site a refusé."
        is java.io.IOException -> "Le site ne répond pas."
        else -> "Réponse du site illisible."
    }

    private fun add(s: Said) { _lines.value = (_lines.value + s).takeLast(100) }
}
