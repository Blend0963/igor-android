package work.igor.commun

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import kotlin.time.Duration.Companion.seconds

/**
 * The phone's code against the REAL site code (server/src/site/app-router.ts), run by Node.
 * Needs IGOR_SERVER_DIR (the server's folder, with its node_modules): skipped without it.
 */
class SiteCrossTest {
    private var process: Process? = null
    private var port = 0
    private var code = ""
    private lateinit var host: String

    /** Plain HTTP to the loopback bench; the host signed is the bench's configured name, as on the real site. */
    private val loopback = object : Transport {
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            val path = URI(url).rawPath + (URI(url).rawQuery?.let { "?$it" } ?: "")
            val c = URI("http://127.0.0.1:$port$path").toURL().openConnection() as HttpURLConnection
            c.requestMethod = method
            headers.forEach(c::setRequestProperty)
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
            val status = c.responseCode
            val text = (if (status < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() } ?: ""
            return Answer(status, text)
        }
    }

    @Before fun start() {
        val dir = System.getenv("IGOR_SERVER_DIR")
        assumeTrue("IGOR_SERVER_DIR n'est pas réglé : essai croisé sauté", !dir.isNullOrBlank())
        val bench = File(javaClass.getResource("/banc-site.mts")!!.toURI())
        val p = ProcessBuilder("$dir/node_modules/.bin/tsx", bench.absolutePath).directory(File(dir)).redirectErrorStream(true).start()
        process = p
        val first = p.inputStream.bufferedReader().readLine() ?: error("le banc n'a rien dit")
        val o = Json.parseToJsonElement(first).jsonObject
        port = o["port"]!!.jsonPrimitive.int
        code = o["code"]!!.jsonPrimitive.content
        host = o["host"]!!.jsonPrimitive.content
    }

    @After fun stop() { process?.destroy() }

    @Test fun `pairs, waits, then reads, commands, disarms and asks, accepted by the real site`() = runBlocking { withTimeout(60.seconds) {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val c = SiteClient(SiteAddress(host, "https://$host"), JcaSigner(keys.private, keys.public), loopback, deviceId = null, clock = { System.currentTimeMillis() })
        val paired = c.pair(code.lowercase().chunked(3).joinToString("-"))
        assertTrue(paired.toString(), paired is Paired.Waiting)
        var me: Me? = null
        repeat(40) { if (me == null) { me = c.me(); if (me == null) delay(100) } }
        assertEquals("telephone", me!!.role)
        assertTrue(me!!.disarm && me!!.talk)
        assertEquals(listOf("light.salon", "sensor.dedans"), c.states().map { it.entityId })
        assertEquals(Outcome.Done, c.service("light.turn_off", listOf("light.salon")))
        assertTrue(c.service("lock.unlock", listOf("lock.porte")) is Outcome.Failed)
        assertEquals(Disarm.Wrong(2), c.disarm("0000"))
        assertEquals(Disarm.Done, c.disarm("4321"))
        assertEquals(Reply("Reçu : bonsoir", listOf("Salon allumé")), c.ask("bonsoir"))
        // A phone whose clock is ten minutes late is put right by the site, and still accepted.
        val late = SiteClient(SiteAddress(host, "https://$host"), JcaSigner(keys.private, keys.public), loopback, deviceId = c.deviceId, clock = { System.currentTimeMillis() - 600_000 })
        assertEquals(2, late.states().size)
    } }
}
