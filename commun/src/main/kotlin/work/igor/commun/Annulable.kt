package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Un appel bloquant (une lecture HTTP) qui obéit vraiment à une échéance : à l'annulation (un `withTimeout`), [ferme]
 * est appelé depuis un autre fil (`disconnect()`), ce qui libère la lecture bloquée. [ferme] est appelé une fois,
 * dans tous les cas (fin normale, panne, annulation).
 */
object Annulable {
    suspend fun <T> bloquant(contexte: CoroutineContext, ferme: () -> Unit, bloc: () -> T): T = withContext(contexte) {
        // ATOMIC : le surveillant démarre même s'il est annulé aussitôt, donc `ferme` part toujours.
        val surveillant = launch(start = CoroutineStart.ATOMIC) { try { awaitCancellation() } finally { runCatching(ferme) } }
        try {
            bloc()
        } catch (e: Exception) {
            // Fermé à l'échéance : c'est l'annulation qui se dit, pas la panne de lecture qu'elle a causée.
            if (!isActive) throw CancellationException("échéance")
            throw e
        } finally {
            surveillant.cancel()
        }
    }
}
