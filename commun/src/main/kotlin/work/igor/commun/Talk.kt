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
)

enum class Busy { Transcribing, Thinking }

/** The conversation with Igor in the application: written, or spoken and transcribed by the site. */
class Talk(
    private val ask: suspend (String) -> Reply,
    private val transcribe: suspend (ByteArray, String) -> String,
) {
    private val _lines = MutableStateFlow<List<Said>>(emptyList())
    val lines: StateFlow<List<Said>> = _lines.asStateFlow()
    private val _busy = MutableStateFlow<Busy?>(null)
    val busy: StateFlow<Busy?> = _busy.asStateFlow()

    suspend fun say(text: String) {
        val q = text.trim().take(2000)
        if (q.isEmpty()) return
        add(Said(true, q))
        _busy.value = Busy.Thinking
        try {
            val r = ask(q)
            add(Said(false, r.text, r.done, r.scene.map(Card::of)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            add(Said(false, reason(e), failed = true))
        } finally {
            _busy.value = null
        }
    }

    suspend fun spoken(audio: ByteArray, mime: String) {
        _busy.value = Busy.Transcribing
        val heard = try {
            transcribe(audio, mime)
        } catch (e: CancellationException) {
            _busy.value = null
            throw e
        } catch (e: Exception) {
            _busy.value = null
            add(Said(false, reason(e), failed = true))
            return
        }
        _busy.value = null
        if (heard.isBlank()) add(Said(false, "Je n'ai rien entendu.", failed = true)) else say(heard)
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
