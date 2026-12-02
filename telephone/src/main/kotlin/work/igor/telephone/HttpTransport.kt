package work.igor.telephone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.Answer
import work.igor.commun.Transport
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** HTTPS only, nothing followed elsewhere, bounded times. */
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
            Answer(status, stream?.use { it.readBytes().decodeToString() } ?: "")
        } finally {
            c.disconnect()
        }
    }
}
