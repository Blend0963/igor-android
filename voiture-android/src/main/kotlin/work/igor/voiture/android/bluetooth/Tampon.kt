package work.igor.voiture.android.bluetooth

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Les octets arrivés de l'adaptateur, entre le fil qui les reçoit (lecture du socket, rappels du GATT) et la coroutine
 * qui les lit. [prend] rend ce qui est arrivé dans le délai, vide si rien n'est venu ; avec un délai nul, il rend la
 * main tout de suite. Quand la liaison tombe ([casse]), ce qui était arrivé est encore rendu, puis l'erreur est levée.
 */
class Tampon {
    private val canal = Channel<ByteArray>(Channel.UNLIMITED)

    fun depose(octets: ByteArray) { if (octets.isNotEmpty()) canal.trySend(octets) }

    @Volatile private var cassee: IOException? = null

    fun casse(cause: IOException) { cassee = cause; canal.close(cause) }

    /** Jette une réponse tardive restée d'une commande précédente. */
    fun vide() { while (canal.tryReceive().isSuccess) Unit }

    suspend fun prend(delaiMs: Long): ByteArray {
        val premier = canal.tryReceive().getOrNull()
            ?: (if (delaiMs <= 0) null else withTimeoutOrNull(delaiMs) { canal.receive() })
        if (premier == null) {
            // Rien n'est venu : une liaison tombée se dit par une erreur, pas par un silence
            val cause = cassee ?: return VIDE
            // Un dernier morceau a pu arriver juste avant la coupure
            return canal.tryReceive().getOrNull() ?: throw cause
        }
        var tout: ByteArray = premier
        while (true) tout += canal.tryReceive().getOrNull() ?: break
        return tout
    }

    private companion object { val VIDE = ByteArray(0) }
}
