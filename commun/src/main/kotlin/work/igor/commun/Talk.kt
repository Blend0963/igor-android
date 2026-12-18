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
    /** Dit en mode dégradé (Mistral depuis l'appareil, le site injoignable) : un petit signe l'accompagne. */
    val degrade: Boolean = false,
    /** Qui a répondu à un tour d'appareil (« local », « en_ligne »), quand le cœur le dit ; et sa durée côté serveur. */
    val modele: String? = null,
    val ms: Long? = null,
    /** Les pièces d'Igor sous la réponse (coeur/PiecesIgor.kt) ; null : texte seul. */
    val composition: work.igor.commun.coeur.Composition? = null,
)

/**
 * Le mode dégradé vu de la conversation (conception du 11 décembre 2026) : quand le site d'Igor est injoignable, les
 * questions partent à Mistral depuis l'appareil. [actif] : le suivi de la maison dit « site injoignable », l'appareil y
 * a droit et garde une clé. [panne] : une panne du site, dite au suivi de la maison (qui peut passer à « site
 * injoignable »).
 */
interface SecoursConversation {
    /** Suspendue : la clé est lue (déchiffrée) hors du fil principal. */
    suspend fun actif(): Boolean
    fun panne(e: Throwable) {}
    /**
     * En mode dégradé, avant Mistral : le site répond-il de nouveau (un essai court, 4 s au plus) ? Vrai : il est revenu,
     * la question lui va. Une seule panne passagère ne laisse pas la conversation sur Mistral.
     */
    suspend fun siteRevenu(): Boolean = false
    /** Avant une question au site : les échanges gardés du mode dégradé lui sont versés d'abord (borné dans le temps). */
    suspend fun avantSite() {}
    suspend fun demande(question: String, voix: Boolean): Reply
    suspend fun transcrit(audio: ByteArray, mime: String): String
}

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
    /** Le mode dégradé ; sans lui, une panne du site est seulement dite. */
    private val secours: SecoursConversation? = null,
) {
    private val _lines = MutableStateFlow<List<Said>>(emptyList())
    val lines: StateFlow<List<Said>> = _lines.asStateFlow()
    /** La phrase du mode dégradé a été dite pendant cette coupure (remis à faux dès que le site répond). */
    @Volatile private var annonceDite = false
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
            // Le site injoignable : Mistral depuis l'appareil, sans images (rien ne part de plus que la question).
            // Mais le site est réessayé d'abord (4 s au plus) : revenu, la question lui va.
            if (secours?.actif() == true && !secours.siteRevenu()) { degrade(q, images.isNotEmpty(), dite); return }
            secours?.avantSite()
            val r = when {
                images.isNotEmpty() -> askWith!!(q, images)
                dite && askSpoken != null -> askSpoken.invoke(q)
                else -> ask(q)
            }
            annonceDite = false
            add(Said(false, r.text, r.done, r.scene.map(Card::of), ecouteMusique = r.ecouteMusique, modele = r.modele, ms = r.ms, composition = r.composition))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Le site ne répond pas : dit au suivi de la maison ; s'il passe en « site injoignable », le mode dégradé.
            secours?.panne(e)
            if (secours?.actif() == true && injoignable(e)) degrade(q, images.isNotEmpty(), dite)
            else add(Said(false, reason(e), failed = true))
        } finally {
            _busy.value = null
        }
    }

    private suspend fun degrade(q: String, avecImages: Boolean, dite: Boolean) {
        val s = secours ?: return
        if (avecImages) { add(Said(false, "Les images ne passent pas en mode dégradé.", failed = true, degrade = true)); return }
        try {
            val r = s.demande(q, dite)
            // À voix haute, la première réponse d'une coupure le dit, une seule fois (lot 2, point 8).
            val annonce = dite && !annonceDite
            if (annonce) annonceDite = true
            add(Said(false, if (annonce) "$ANNONCE_DEGRADE ${r.text}" else r.text, r.done, degrade = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            add(Said(false, (e as? work.igor.commun.degrade.MistralException)?.message ?: "Le mode dégradé n'a pas pu répondre.", failed = true, degrade = true))
        }
    }

    companion object {
        const val ANNONCE_DEGRADE = "Je n'arrive pas à joindre la maison, je réponds sans elle."

        /** Le petit mot sous une réponse : qui a répondu ; null quand le cœur ne l'a pas dit. */
        fun libelleModele(m: String?): String? = when (m) {
            "local" -> "Igor local"
            "en_ligne" -> "En ligne (Mistral)"
            "aiguille" -> "Mistral · demande faite en ligne"
            "repli" -> "Mistral · Igor local trop lent"
            else -> null
        }
    }

    private fun injoignable(e: Exception) = work.igor.commun.horsligne.CauseMaison.de(e) == work.igor.commun.horsligne.EtatMaison.SITE_INJOIGNABLE

    /** La transcription : Mistral en mode dégradé, sinon le site (et Mistral si le site s'avère injoignable). */
    private suspend fun transcrit(audio: ByteArray, mime: String): String {
        val s = secours
        if (s != null && s.actif() && !s.siteRevenu()) return s.transcrit(audio, mime)
        return try {
            transcribe(audio, mime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            s?.panne(e)
            if (s != null && s.actif() && injoignable(e)) s.transcrit(audio, mime) else throw e
        }
    }

    /** Remet dans la conversation des échanges passés (le mode dégradé gardé dans sa file), sans rien envoyer. */
    fun reprend(echanges: List<Said>) { if (_lines.value.isEmpty()) _lines.value = echanges.takeLast(100) }

    /**
     * [prend] : une phrase que l'appareil fait lui-même (« lis mes messages » sur l'autoradio) ; elle ne part pas à Igor
     * et n'entre pas dans le fil. Vrai si elle a été prise.
     */
    suspend fun spoken(audio: ByteArray, mime: String, prend: (String) -> Boolean = { false }): Boolean =
        entendu(prend) { transcrit(audio, mime) }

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
        is work.igor.commun.degrade.MistralException -> e.message ?: "Mistral n'a pas répondu."
        is java.io.IOException -> "Le site ne répond pas."
        else -> "Réponse du site illisible."
    }

    private fun add(s: Said) { _lines.value = (_lines.value + s).takeLast(100) }
}
