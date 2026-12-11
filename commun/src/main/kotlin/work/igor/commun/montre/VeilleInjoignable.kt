package work.igor.commun.montre

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * L'alerte « montre injoignable », évaluée par une minuterie (toutes les [PERIODE_MS]) et non plus seulement à la
 * réception d'un état : une montre en mode furtif, Bluetooth coupé ou trop loin n'en envoie justement plus. Une fois
 * par absence (la dernière synchronisation signalée est notée par [noter]). Aucune détection du mode furtif : la
 * montre ne le dit pas, on dit seulement qu'elle ne répond plus.
 *
 * [etat] : connectée, et l'heure de la dernière synchronisation ; [actif] : le réglage « Montre injoignable » ;
 * [vue] / [noter] : la dernière synchronisation déjà signalée ; [alerter] reçoit la dernière synchronisation.
 */
class VeilleInjoignable(
    private val horloge: () -> Long,
    private val etat: () -> Pair<Boolean, Long?>,
    private val actif: () -> Boolean,
    private val vue: () -> Long?,
    private val noter: (Long) -> Unit,
    private val alerter: (Long) -> Unit,
) {
    /** Une évaluation : vrai si l'alerte est partie. */
    fun verifie(): Boolean {
        if (!actif()) return false
        val (connectee, derniere) = etat()
        if (connectee || derniere == null || !injoignable(derniere, horloge(), HEURES)) return false
        if (vue() == derniere) return false
        noter(derniere)
        alerter(derniere)
        return true
    }

    /** La minuterie : une évaluation tout de suite, puis toutes les [PERIODE_MS] ; une erreur n'arrête rien. */
    suspend fun tourne(avant: suspend () -> Unit = {}) {
        while (true) {
            try {
                avant()
                verifie()
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
            }
            delay(PERIODE_MS)
        }
    }

    companion object {
        const val HEURES = 2
        const val PERIODE_MS = 5 * 60_000L
        const val TITRE = "Montre injoignable"
        const val TEXTE = "La montre ne répond plus depuis 2 h (Bluetooth coupé, mode furtif ou trop loin)."
    }
}
