package work.igor.telephone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.Answer
import work.igor.commun.Transport
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val MAX_BODY = 4 * 1024 * 1024

/** At most 4 MB of an answer: a site gone wrong cannot fill the phone's memory. */
private fun readBounded(input: java.io.InputStream): String {
    val bytes = input.readNBytes(MAX_BODY + 1)
    if (bytes.size > MAX_BODY) throw java.io.IOException("réponse trop grande")
    return bytes.decodeToString()
}

/** HTTPS only, nothing followed elsewhere, bounded times and sizes. */
class HttpTransport(private val readTimeoutMs: Int = 30_000) : Transport {
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection()
        require(c is HttpsURLConnection) { "https seulement" }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = readTimeoutMs
        c.requestMethod = method
        headers.forEach(c::setRequestProperty)
        try {
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val status = c.responseCode
            val stream = if (status < HttpURLConnection.HTTP_BAD_REQUEST) c.inputStream else c.errorStream
            Answer(status, stream?.use { readBounded(it) } ?: "")
        } finally {
            c.disconnect()
        }
    }
}
