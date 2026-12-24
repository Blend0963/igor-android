package work.igor.voiture.android.bluetooth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Les appels du Bluetooth qui bloquent sans délai (`connect`, `write`, `close`) : quand un autoradio s'est endormi, ils
 * peuvent ne jamais rendre la main, et la lecture resterait figée jusqu'au redémarrage de l'appareil. Chacun part donc
 * dans son propre fil ; au bout du délai (ou si la lecture s'arrête), [abandonne] ferme ce qui le retient et on continue.
 */
class FilsBloquants {
    private val vivants = ConcurrentHashMap.newKeySet<Thread>()

    suspend fun <T> fais(quoi: String, delaiMs: Long, abandonne: () -> Unit, f: () -> T): T {
        val fin = CompletableDeferred<Result<T>>()
        lance(quoi) { fin.complete(runCatching(f)) }
        val r = try {
            withTimeoutOrNull(delaiMs) { fin.await() }
        } catch (e: CancellationException) {
            lance("$quoi : abandon", abandonne)
            throw e
        }
        if (r == null) {
            lance("$quoi : abandon", abandonne)
            throw IOException("$quoi sans réponse après ${delaiMs / 1000} s")
        }
        return r.getOrThrow()
    }

    /** Ferme sans jamais bloquer plus de [delaiMs] celui qui le demande. */
    fun ferme(delaiMs: Long = FERMETURE_MS, f: () -> Unit) { lance("fermeture", f).join(delaiMs) }

    /** Les appels d'une ancienne connexion encore retenus : on leur laisse [delaiMs] pour finir. Vrai s'il n'en reste pas. */
    suspend fun attendsLaFin(delaiMs: Long): Boolean =
        withTimeoutOrNull(delaiMs) { while (vivants.any { it.isAlive }) delay(100); true } ?: false

    private fun lance(nom: String, f: () -> Unit): Thread =
        thread(start = false, isDaemon = true, name = "igor-obd $nom") {
            try { runCatching(f) } finally { vivants.remove(Thread.currentThread()) }
        }.also { vivants += it; it.start() }

    companion object { const val FERMETURE_MS = 2_000L }
}
