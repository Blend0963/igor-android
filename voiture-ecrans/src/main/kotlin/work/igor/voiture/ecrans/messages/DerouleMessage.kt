package work.igor.voiture.ecrans.messages

import kotlinx.coroutines.delay
import work.igor.commun.MessageVoiture
import work.igor.commun.MessagesWire
import java.text.Normalizer

/*
 * Les messages du téléphone lus par l'autoradio, à la voix seulement : annonce, lecture par la voix d'Igor, « Répondre ? »,
 * dictée, relecture, « Envoyer ? », envoi par la réponse rapide du téléphone. L'écran n'affiche que de courtes indications
 * (jamais le texte d'un message). Sans Android : les pièces (voix, micro, télécommande) sont données par l'hôte.
 */

/** Les questions posées à voix haute ; [ecran] : ce que l'écran en montre. */
enum class QuestionMessage(val ecran: String) { Lire("Le lire ?"), Repondre("Répondre ?"), Envoyer("Envoyer ?") }

/** Où en est le déroulé ; [qui] : « Paul · WhatsApp » (jamais le texte). */
sealed interface EtapeMessage {
    val qui: String
    data class Question(override val qui: String, val question: QuestionMessage) : EtapeMessage
    data class Lecture(override val qui: String) : EtapeMessage
    data class Dictee(override val qui: String) : EtapeMessage
    data class Envoi(override val qui: String) : EtapeMessage
    data class Fin(override val qui: String, val phrase: String, val ok: Boolean) : EtapeMessage
}

/** Ce que le téléphone a répondu à `message_repondre`. */
enum class EnvoiMessage(val phrase: String) {
    Envoye("Réponse envoyée."),
    PasDeReponse("Cette application ne permet pas de répondre."),
    Introuvable("Ce message n'est plus sur le téléphone."),
    HorsLigne("Le téléphone ne répond pas."),
    Refuse("Le téléphone refuse la réponse."),
    Echec("La réponse n'est pas partie."),
}

/** Ce que le déroulé demande à l'hôte. */
interface PiecesMessage {
    /** Dit la phrase (la voix d'Igor, sinon celle de l'autoradio) et rend la main quand elle est dite. */
    suspend fun dit(phrase: String)
    /** Écoute une phrase et la rend transcrite ; null ou vide : rien entendu. */
    suspend fun ecoute(): String?
    /** Oui ou non : touché sur l'écran ou dit ; null : rien (le délai est passé). */
    suspend fun ouiNon(): Boolean?
    suspend fun envoie(id: String, texte: String): EnvoiMessage
    suspend fun marqueLu(id: String)
}

object MotsMessage {
    /** La ligne de la carte « Messages » : qui, et l'application ; jamais le texte. */
    fun carte(m: MessageVoiture): String = listOf(m.de, m.app).filter { it.isNotBlank() }.joinToString(" · ")

    fun annonce(m: MessageVoiture, question: Boolean): String {
        val debut = if (m.de.isBlank()) "Message sur ${m.app}" else "Message de ${m.de} sur ${m.app}"
        return if (question) "$debut, je le lis ?" else "$debut."
    }
}

/** Le déroulé, message par message, du plus ancien au plus récent ; [montre] : null quand il est fini. */
class DerouleMessage(private val p: PiecesMessage, private val montre: (EtapeMessage?) -> Unit) {
    /** [demande] : la personne l'a demandé (carte touchée, « lis mes messages ») ; faux : annonce à l'arrivée. */
    suspend fun deroule(liste: List<MessageVoiture>, demande: Boolean) {
        try {
            for (m in liste.sortedBy { it.a }) un(m, demande)
        } finally {
            montre(null)
        }
    }

    private suspend fun un(m: MessageVoiture, demande: Boolean) {
        val qui = MotsMessage.carte(m)
        if (!demande) {
            montre(EtapeMessage.Question(qui, QuestionMessage.Lire))
            p.dit(MotsMessage.annonce(m, question = true))
            if (p.ouiNon() != true) return
            montre(EtapeMessage.Lecture(qui))
        } else {
            montre(EtapeMessage.Lecture(qui))
            p.dit(MotsMessage.annonce(m, question = false))
        }
        p.dit(m.texte)
        p.marqueLu(m.id)
        if (!m.repondre) return
        montre(EtapeMessage.Question(qui, QuestionMessage.Repondre))
        p.dit("Répondre ?")
        if (p.ouiNon() != true) return
        montre(EtapeMessage.Dictee(qui))
        p.dit("Je vous écoute.")
        val texte = p.ecoute()?.trim().orEmpty().take(MessagesWire.TEXTE_MAX)
        if (texte.isEmpty()) return fin(qui, "Je n'ai rien entendu : rien n'est envoyé.", false)
        montre(EtapeMessage.Question(qui, QuestionMessage.Envoyer))
        p.dit("Vous répondez : « $texte ». Envoyer ?")
        if (p.ouiNon() != true) return fin(qui, "Je n'envoie rien.", false)
        montre(EtapeMessage.Envoi(qui))
        val r = p.envoie(m.id, texte)
        fin(qui, r.phrase, r == EnvoiMessage.Envoye)
    }

    private suspend fun fin(qui: String, phrase: String, ok: Boolean) {
        montre(EtapeMessage.Fin(qui, phrase, ok))
        p.dit(phrase)
        delay(FIN_MS)
    }

    companion object {
        /** La dernière indication reste à l'écran ce temps, après avoir été dite. */
        const val FIN_MS = 2_500L
    }
}

private fun plie(t: String): String =
    Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().replace(Regex("[^a-z' -]"), " ").replace(Regex("\\s+"), " ").trim()

/** « Oui » ou « non », dits ; null : ni l'un ni l'autre. */
object OuiNon {
    private val NON = listOf("non", "laisse tomber", "annule", "pas maintenant", "plus tard", "stop", "arrete", "ne l'envoie pas", "n'envoie pas")
    private val OUI = listOf("oui", "ouais", "vas-y", "vas y", "d'accord", "ok", "envoie", "lis", "bien sur", "volontiers", "allez")

    fun lit(t: String): Boolean? {
        val s = " ${plie(t)} "
        if (NON.any { " $it " in s || s.trim().startsWith("$it ") || s.trim() == it }) return false
        if (OUI.any { " $it " in s }) return true
        return null
    }
}

/** « Lis mes messages » dit à Igor sur l'autoradio : le déroulé, sans passer par un tour d'Igor. */
object OrdreMessages {
    private val ORDRE = Regex("^(igor )?((lis|lire|lis-moi|lis moi|lit) )?(moi )?mes (derniers )?messages$")

    fun demande(t: String): Boolean = ORDRE.matches(plie(t).replace("-", " ").replace(Regex("\\s+"), " ").trim().let { it.replace("lis moi", "lis") })
}

/** Ce qui est nouveau depuis le dernier coup d'œil (l'annonce à l'arrivée) : rien au premier, pour ne pas tout relire. */
class NouveauxMessages {
    private var vus: Set<String>? = null

    fun voit(liste: List<MessageVoiture>): List<MessageVoiture> {
        val avant = vus
        vus = (avant.orEmpty() + liste.map { it.id }).let { if (it.size > 200) liste.map { m -> m.id }.toSet() else it }
        return if (avant == null) emptyList() else liste.filter { it.id !in avant }
    }

    fun oublie() { vus = null }
}
