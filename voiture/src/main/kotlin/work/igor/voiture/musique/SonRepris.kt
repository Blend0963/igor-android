package work.igor.voiture.musique

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException

/** Ce que donne une demande du son à partir d'un octet. */
sealed interface OuvertureSon {
    class Son(val flux: InputStream, val ferme: () -> Unit) : OuvertureSon
    /** À redemander : trop de demandes, site qui redémarre, réseau absent. */
    data object PlusTard : OuvertureSon
    /** Le morceau n'est plus là (remplacé, oublié), ou l'appareil n'y a pas droit. */
    data class Perdu(val code: Int) : OuvertureSon

    companion object {
        /** Une réponse autre que 200. */
        fun refus(code: Int): OuvertureSon = if (code == 429 || code >= 500) PlusTard else Perdu(code)
    }
}

/**
 * Le son d'un morceau, lu d'un trait : une coupure (tunnel routier, bascule de réseau) rouvre la lecture à l'octet où elle
 * s'était arrêtée. Le lecteur n'en sait rien, il joue sa réserve. Une réponse cassée est une coupure, jamais une fin.
 * S'utilise sur le seul fil qui charge ; l'interrompre l'arrête.
 */
class SonRepris(
    private val ouvre: (octet: Long) -> OuvertureSon,
    depuis: Long = 0,
    private val attend: (ms: Long) -> Unit = Thread::sleep,
) : Closeable {
    private var octet = depuis
    private var son: OuvertureSon.Son? = null
    private var echecs = 0

    /** Comme [InputStream.read] ; -1 : le morceau est lu en entier. */
    fun lis(tampon: ByteArray, debut: Int, n: Int): Int {
        if (n == 0) return 0
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val s = son ?: rouvre() ?: continue
            val lu = try {
                s.flux.read(tampon, debut, n)
            } catch (e: IOException) {
                if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
                close()
                patiente()
                continue
            }
            if (lu > 0) { octet += lu; echecs = 0 }
            return lu
        }
    }

    private fun rouvre(): OuvertureSon.Son? {
        val o = try { ouvre(octet) } catch (e: InterruptedIOException) {
            // Un délai dépassé porte le même nom qu'une interruption.
            if (Thread.currentThread().isInterrupted) throw e
            OuvertureSon.PlusTard
        } catch (e: IOException) { OuvertureSon.PlusTard }
        return when (o) {
            is OuvertureSon.Son -> o.also { son = it }
            is OuvertureSon.Perdu -> throw IOException("son perdu (${o.code})")
            OuvertureSon.PlusTard -> { patiente(); null }
        }
    }

    private fun patiente() {
        if (++echecs > ESSAIS_MAX) throw IOException("son injoignable")
        try { attend(minOf(500L shl minOf(echecs - 1, 4), ATTENTE_MAX_MS)) } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException()
        }
    }

    override fun close() { son?.let { runCatching(it.ferme) }; son = null }

    companion object {
        const val ATTENTE_MAX_MS = 5_000L
        /** Sans rien recevoir : dix minutes environ, plus que la réserve. */
        const val ESSAIS_MAX = 120
    }
}
