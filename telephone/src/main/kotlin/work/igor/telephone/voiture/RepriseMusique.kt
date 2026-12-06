package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.CallStatus
import work.igor.commun.PhoneState
import work.igor.voiture.ecrans.MusiqueVue

/** Ce qui jouait à l'appui sur « Parler » (relevé AVANT la pause), et où irait sa relance. */
data class ReleveMusique(val vue: MusiqueVue?, val cible: CibleMusique)

/** Remettre la lecture, là où elle jouait. */
data class Relance(val cible: CibleMusique)

/**
 * La musique remise en lecture après « Parler » (conception du 6 décembre 2026, § 4) : rendre le focus ne suffit pas à
 * tous les lecteurs. [ATTENTE_MS] après chaque fin (réponse dite, échec, « Arrêter », écran caché, messages, et avant
 * l'écoute d'un morceau), on relit ce qui est montré ([montree]) et on relance une fois si la musique jouait au relevé
 * et ne joue plus, jamais pendant un appel ([appel]). Une nouvelle demande remplace celle en attente ; [annule] (une
 * nouvelle écoute) l'efface.
 *
 * Le geste réel ([relance]) est donné par l'autoradio : `MusiqueLocale.lecture()` (lecture, jamais la bascule
 * lecture/pause), ou la télécommande du téléphone (`PhoneAction.Media(MediaCommand.Play)`). Il tourne dans la portée de
 * l'autoradio, pour survivre à la fermeture de l'écran.
 *
 * Non essayé sur le vrai autoradio : certains lecteurs (des tuners) peuvent ignorer `play()`.
 */
class RepriseMusique(
    private val portee: CoroutineScope,
    private val montree: () -> MusiqueVue?,
    private val appel: () -> Boolean,
    private val relance: suspend (CibleMusique) -> Unit,
) {
    private var attente: Job? = null

    /** Dans [attenteMs], relance si besoin ; rend la tâche (à attendre avant d'écouter un morceau). */
    @Synchronized fun apres(r: ReleveMusique, attenteMs: Long = ATTENTE_MS): Job {
        attente?.cancel()
        return portee.launch {
            delay(attenteMs)
            val g = geste(r.vue, montree(), r.cible, appel()) ?: return@launch
            try { relance(g.cible) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }.also { attente = it }
    }

    @Synchronized fun annule() { attente?.cancel(); attente = null }

    companion object {
        const val ATTENTE_MS = 1_500L

        /** Relancer seulement si [avant] jouait, que [maintenant] ne joue pas, sans appel, et s'il y a où l'envoyer. */
        fun geste(avant: MusiqueVue?, maintenant: MusiqueVue?, cible: CibleMusique, appelEnCours: Boolean): Relance? = when {
            avant?.joue != true || maintenant?.joue == true || appelEnCours || cible == CibleMusique.Aucune -> null
            else -> Relance(cible)
        }

        private val ORDRE_SON = Regex(
            "\\b(pause|arr[eê]te|stop|coupe|silence|tais|mute|muet|appel|appelle|t[eé]l[eé]phone|compose|raccroche|d[eé]croche)",
        )

        /**
         * Garder la musique arrêtée après une réponse : Igor a fait une action ([actions] non vide) et la question
         * parlait de couper le son ou d'appeler (« mets en pause », « appelle Paul »). Relancer défairait l'ordre.
         */
        fun retenir(question: String?, actions: List<String>): Boolean =
            actions.isNotEmpty() && question != null && ORDRE_SON.containsMatchIn(question.lowercase())
    }
}

/** Un appel en cours : sur le téléphone posé (son état relayé), ou sur l'autoradio même (le mode du son). */
internal fun appelEnCours(ctx: Context, telephone: PhoneState?): Boolean {
    if (telephone != null && telephone.call.status != CallStatus.None) return true
    val mode = runCatching { ctx.getSystemService(AudioManager::class.java)?.mode }.getOrNull()
    return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE
}
