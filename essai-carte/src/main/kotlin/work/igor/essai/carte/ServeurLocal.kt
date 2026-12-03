package work.igor.essai.carte

import work.igor.commun.PmTiles
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Un tout petit serveur http, sur le téléphone seulement (127.0.0.1), qui donne au moteur de Mapbox les tuiles
 * de la carte d'Igor lues dans le fichier PMTiles : /tuiles/z/x/y.pbf. Les glyphes (/glyphes/…) répondent vide :
 * les noms sont dessinés par le téléphone. Tout le reste : 404.
 */
class ServeurLocal(private val carte: PmTiles) {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val travail = Executors.newFixedThreadPool(4)
    val base = "http://127.0.0.1:${socket.localPort}"

    val servies = AtomicLong()
    val absentes = AtomicLong()
    val octets = AtomicLong()
    val tempsMs = AtomicLong()

    @Volatile private var ouvert = true

    fun demarre() {
        Thread({
            while (ouvert) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                travail.execute { runCatching { reponds(client) }; runCatching { client.close() } }
            }
        }, "serveur-carte-igor").apply { isDaemon = true }.start()
    }

    fun arrete() {
        ouvert = false
        runCatching { socket.close() }
        travail.shutdownNow()
    }

    private val chemin = Regex("""^/tuiles/(\d+)/(\d+)/(\d+)\.pbf$""")

    private fun reponds(client: Socket) {
        client.soTimeout = 10_000
        val entree = BufferedInputStream(client.getInputStream())
        val ligne = litLigne(entree) ?: return
        while (true) { val h = litLigne(entree) ?: break; if (h.isEmpty()) break }
        val morceaux = ligne.split(" ")
        val sortie = BufferedOutputStream(client.getOutputStream())
        val cible = morceaux.getOrNull(1)?.substringBefore('?') ?: ""
        if (morceaux.firstOrNull() != "GET") return envoie(sortie, 405, null)
        val m = chemin.matchEntire(cible)
        when {
            m != null -> {
                val (z, x, y) = m.destructured
                val debut = System.nanoTime()
                val brut = carte.tuile(z.toInt(), x.toInt(), y.toInt())
                val tuile = brut?.let { PmTiles.decompresse(it, carte.entete.compressionTuiles) }
                tempsMs.addAndGet((System.nanoTime() - debut) / 1_000_000)
                if (tuile == null) { absentes.incrementAndGet(); envoie(sortie, 204, null) }
                else { servies.incrementAndGet(); octets.addAndGet(tuile.size.toLong()); envoie(sortie, 200, tuile) }
            }
            cible.startsWith("/glyphes/") -> envoie(sortie, 204, null)
            else -> envoie(sortie, 404, null)
        }
    }

    private fun envoie(sortie: BufferedOutputStream, code: Int, corps: ByteArray?) {
        val texte = when (code) { 200 -> "OK"; 204 -> "No Content"; 405 -> "Method Not Allowed"; else -> "Not Found" }
        val entetes = buildString {
            append("HTTP/1.1 $code $texte\r\n")
            if (corps != null) append("Content-Type: application/x-protobuf\r\n")
            append("Content-Length: ${corps?.size ?: 0}\r\n")
            append("Cache-Control: no-store\r\nConnection: close\r\n\r\n")
        }
        sortie.write(entetes.toByteArray(Charsets.US_ASCII))
        if (corps != null) sortie.write(corps)
        sortie.flush()
    }

    private fun litLigne(e: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = e.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) return null
            sb.append(c.toChar())
        }
    }
}
