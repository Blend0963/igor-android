package work.igor.telephone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.Answer
import work.igor.commun.Transport
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val MAX_BODY = 4 * 1024 * 1024

/** At most 4 MB of an answer: a site gone wrong cannot fill the phone's memory. (No readNBytes: Android 13 and later only.) */
private fun readBounded(input: java.io.InputStream): String = readBoundedBytes(input).decodeToString()

private fun readBoundedBytes(input: java.io.InputStream): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        if (out.size() > MAX_BODY) throw java.io.IOException("réponse trop grande")
    }
    return out.toByteArray()
}

/** One line of at most `max` characters: a line without end never fills the memory. */
private fun java.io.Reader.boundedLine(max: Int): String? {
    val sb = StringBuilder()
    while (true) {
        val c = read()
        if (c < 0) return if (sb.isEmpty()) null else sb.toString()
        if (c == '\n'.code) return sb.toString().removeSuffix("\r")
        sb.append(c.toChar())
        if (sb.length > max) throw java.io.IOException("ligne trop longue")
    }
}

/** HTTPS only, nothing followed elsewhere, bounded times and sizes. */
class HttpTransport(private val readTimeoutMs: Int = 30_000) : Transport {
    /**
     * Annulable pour de bon : à l'échéance d'un `withTimeout` (Mistral, 20 s au plus), la connexion est fermée depuis
     * un autre fil, ce qui libère une lecture bloquée ([work.igor.commun.Annulable]).
     */
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        return work.igor.commun.Annulable.bloquant(Dispatchers.IO, ferme = { c.disconnect() }) {
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = readTimeoutMs
            // HttpURLConnection ne sait pas envoyer PATCH (les fils, la mémoire, les rappels) : un POST qui le dit dans
            // X-HTTP-Method-Override. La signature porte « PATCH » : le site remet la méthode avant de la vérifier.
            // Un DELETE avec un corps (la clé du mode dégradé, `si_version`) part de même : toutes les versions d'Android
            // n'envoient pas le corps d'un DELETE. Le site accepte POST → PATCH ou DELETE, jamais l'inverse.
            val remplace = method == "PATCH" || (method == "DELETE" && body != null)
            c.requestMethod = if (remplace) "POST" else method
            headers.forEach(c::setRequestProperty)
            if (remplace) c.setRequestProperty("X-HTTP-Method-Override", method)
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val status = c.responseCode
            val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) c.inputStream else c.errorStream
            Answer(status, stream?.use { readBounded(it) } ?: "")
        }
    }

    /** A picture (a camera's): its bytes as they come, 4 MB at most, nothing read of an error. */
    override suspend fun fetch(method: String, url: String, headers: Map<String, String>): work.igor.commun.BinaryAnswer = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = readTimeoutMs
        c.requestMethod = method
        headers.forEach(c::setRequestProperty)
        try {
            val status = c.responseCode
            // An error's few words are kept (a clock refused is read there), never its picture.
            if (status != HttpURLConnection.HTTP_OK) work.igor.commun.BinaryAnswer(status, c.contentType ?: "", c.errorStream?.use { readBoundedBytes(it) } ?: ByteArray(0))
            else work.igor.commun.BinaryAnswer(status, c.contentType ?: "", c.inputStream.use { readBoundedBytes(it) })
        } finally {
            c.disconnect()
        }
    }

    /** A body sent, the answer as bytes (Igor's voice): 4 MB at most; an error's few words are kept, never more. */
    override suspend fun exchange(method: String, url: String, headers: Map<String, String>, body: ByteArray, contentType: String): work.igor.commun.BinaryAnswer = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = readTimeoutMs
        c.requestMethod = method
        headers.forEach(c::setRequestProperty)
        c.setRequestProperty("Content-Type", contentType)
        try {
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
            val status = c.responseCode
            if (status != HttpURLConnection.HTTP_OK) work.igor.commun.BinaryAnswer(status, c.contentType ?: "", c.errorStream?.use { readBoundedBytes(it) } ?: ByteArray(0))
            else work.igor.commun.BinaryAnswer(status, c.contentType ?: "", c.inputStream.use { readBoundedBytes(it) })
        } finally {
            c.disconnect()
        }
    }
}

/**
 * The stream of changes: HTTPS only, a line at most 256 kB. The connection is
 * let go as soon as the reader stops (the screen left, the collector
 * cancelled), even while a read is blocked: closing it from another thread
 * ends the read. Silent for 40 s (the site speaks every 25 s), it counts as fallen.
 */
class HttpStreamTransport : work.igor.commun.StreamTransport {
    override suspend fun open(url: String, headers: Map<String, String>): work.igor.commun.StreamAnswer {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 40_000
        c.setRequestProperty("Accept", "text/event-stream")
        headers.forEach(c::setRequestProperty)
        val closed = java.util.concurrent.atomic.AtomicBoolean(false)
        val close = { if (closed.compareAndSet(false, true)) runCatching { c.disconnect() } ; Unit }
        // Opening is not abandoned half-way: a connection opened is always either handed over or closed.
        val status = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            try { c.responseCode } catch (e: Exception) { close(); throw e }
        }
        if (!kotlinx.coroutines.currentCoroutineContext().isActive) { close(); throw kotlinx.coroutines.CancellationException("écran quitté") }
        if (status != HttpURLConnection.HTTP_OK) {
            val body = try { withContext(Dispatchers.IO) { c.errorStream?.use { readBounded(it) } ?: "" } } finally { close() }
            return work.igor.commun.StreamAnswer(status, body, kotlinx.coroutines.flow.emptyFlow(), close)
        }
        val lines = kotlinx.coroutines.flow.callbackFlow {
            val reader = launch(Dispatchers.IO) {
                try {
                    c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                        while (true) send(r.boundedLine(256 * 1024) ?: break)
                    }
                    channel.close()
                } catch (e: Exception) {
                    channel.close(e)
                }
            }
            awaitClose { close(); reader.cancel() }
        }
        return work.igor.commun.StreamAnswer(200, "", lines, close)
    }

    /**
     * Un envoi dont la réponse arrive en flux (la réponse d'Igor dans un fil) : comme [open], avec un corps JSON.
     * Igor peut réfléchir longtemps entre deux étapes : 120 s de silence au plus.
     */
    override suspend fun post(url: String, headers: Map<String, String>, body: ByteArray): work.igor.commun.StreamAnswer {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 120_000
        c.requestMethod = "POST"
        c.setRequestProperty("Accept", "text/event-stream")
        headers.forEach(c::setRequestProperty)
        c.doOutput = true
        c.setFixedLengthStreamingMode(body.size)
        val closed = java.util.concurrent.atomic.AtomicBoolean(false)
        val close = { if (closed.compareAndSet(false, true)) runCatching { c.disconnect() } ; Unit }
        val status = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            try { c.outputStream.use { it.write(body) }; c.responseCode } catch (e: Exception) { close(); throw e }
        }
        if (!kotlinx.coroutines.currentCoroutineContext().isActive) { close(); throw kotlinx.coroutines.CancellationException("écran quitté") }
        if (status != HttpURLConnection.HTTP_OK) {
            val text = try { withContext(Dispatchers.IO) { c.errorStream?.use { readBounded(it) } ?: "" } } finally { close() }
            return work.igor.commun.StreamAnswer(status, text, kotlinx.coroutines.flow.emptyFlow(), close)
        }
        val lines = kotlinx.coroutines.flow.callbackFlow {
            val reader = launch(Dispatchers.IO) {
                try {
                    c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                        while (true) send(r.boundedLine(256 * 1024) ?: break)
                    }
                    channel.close()
                } catch (e: Exception) {
                    channel.close(e)
                }
            }
            awaitClose { close(); reader.cancel() }
        }
        return work.igor.commun.StreamAnswer(200, "", lines, close)
    }
}
