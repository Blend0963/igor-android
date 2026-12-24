package work.igor.voiture.android.bluetooth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.Liaison
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Une seule connexion à l'adaptateur à la fois, dans toute l'application (la lecture, l'essai depuis les réglages, un
 * service qui s'arrête pendant qu'un autre démarre) : un ELM327 n'accepte qu'un interlocuteur, et deux tentatives en
 * même temps s'empêchent l'une l'autre. La place est prise avant d'ouvrir, rendue une fois la liaison fermée.
 */
class PlaceUnique {
    private val verrou = Mutex()
    val prise: Boolean get() = verrou.isLocked

    fun garde(dedans: Liaison, attenteMs: Long = ATTENTE_MS): Liaison = object : Liaison {
        private val tenue = AtomicBoolean(false)
        override val ouverte: Boolean get() = tenue.get() && dedans.ouverte

        override suspend fun ouvre() {
            if (!tenue.get()) {
                if (withTimeoutOrNull(attenteMs) { verrou.lock(); tenue.set(true) } == null) {
                    if (tenue.getAndSet(false)) verrou.unlock()  // prise à l'instant même où le délai tombait
                    throw IOException("Une autre connexion à l'adaptateur est déjà en cours")
                }
            }
            try { dedans.ouvre() } catch (e: Throwable) { ferme(); throw e }
        }

        override suspend fun ecrit(octets: ByteArray) = dedans.ecrit(octets)
        override suspend fun lit(delaiMs: Long): ByteArray = dedans.lit(delaiMs)
        override fun ferme() {
            try { dedans.ferme() } finally { if (tenue.getAndSet(false)) verrou.unlock() }
        }
    }

    companion object {
        /** Le temps laissé à l'ancienne connexion pour finir de se fermer. */
        const val ATTENTE_MS = 15_000L
    }
}
