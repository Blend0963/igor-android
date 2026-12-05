package work.igor.commun

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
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
    private var codeTablette = ""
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
        codeTablette = o["codeTablette"]!!.jsonPrimitive.content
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
        assertTrue(me!!.admin)
        assertEquals(listOf("igor-admin"), me!!.dashboards)
        assertEquals("/igor-admin", me!!.home)
        assertEquals(listOf("light.salon", "sensor.dedans", "light.bureau"), c.states().map { it.entityId })
        assertEquals(Outcome.Done, c.service("light.turn_off", listOf("light.salon")))
        assertTrue(c.service("lock.unlock", listOf("lock.porte")) is Outcome.Failed)
        assertEquals(Disarm.Wrong(2), c.disarm("0000"))
        assertEquals(Disarm.Done, c.disarm("4321"))
        assertEquals(Reply("Reçu : bonsoir", listOf("Salon allumé")), c.ask("bonsoir"))
        // A phone whose clock is ten minutes late is put right by the site, and still accepted.
        val late = SiteClient(SiteAddress(host, "https://$host"), JcaSigner(keys.private, keys.public), loopback, deviceId = c.deviceId, clock = { System.currentTimeMillis() - 600_000 })
        assertEquals(3, late.states().size)
    } }

    /** Plain HTTP to the bench, its lines as they come; stopping the collector closes the connection. */
    private val loopbackStream = object : StreamTransport {
        override suspend fun open(url: String, headers: Map<String, String>): StreamAnswer = withContext(Dispatchers.IO) {
            val c = URI("http://127.0.0.1:$port${URI(url).rawPath}").toURL().openConnection() as HttpURLConnection
            headers.forEach(c::setRequestProperty)
            val status = c.responseCode
            if (status != 200) return@withContext StreamAnswer(status, c.errorStream?.use { it.readBytes().decodeToString() } ?: "", emptyFlow())
            StreamAnswer(200, "", flow {
                c.inputStream.bufferedReader().use { r -> while (true) emit(r.readLine() ?: break) }
            }.flowOn(Dispatchers.IO))
        }
    }

    private suspend fun paired(code: String, role: String): SiteClient {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val c = SiteClient(SiteAddress(host, "https://$host"), JcaSigner(keys.private, keys.public), loopback, deviceId = null, stream = loopbackStream)
        assertTrue(c.pair(code) is Paired.Waiting)
        var me: Me? = null
        repeat(40) { if (me == null) { me = c.me(); if (me == null) delay(100) } }
        assertEquals(role, me!!.role)
        return c
    }

    private fun emit() { loopback.let { runBlocking { it.send("GET", "https://$host/banc/emit", emptyMap(), null) } } }

    @Test fun `the dashboard, the voice and the live changes, accepted by the real site`() = runBlocking { withTimeout(60.seconds) {
        val c = paired(code, "telephone")
        assertEquals(listOf(BoardRef("igor-admin", "Admin")), c.tableaux())
        val board = c.tableau("igor-admin")
        assertEquals(2, board.views.size)
        assertEquals(mapOf("mdi:lamp" to "M0 0L1 1Z"), board.icons)
        assertEquals("entendu 5 octets audio/mp4", c.transcribe(byteArrayOf(1, 2, 3, 4, 5), "audio/mp4"))
        val events = c.events().onEach { if (it == Event.Opened) emit() }.take(4).toList()
        assertEquals(Event.Opened, events[0])
        assertEquals(listOf("light.bureau", "light.salon"), events.drop(1).take(2).map { (it as Event.State).state.entityId })
        assertEquals(Event.Reload, events[3])
    } }

    @Test fun `the tablet sees its view only, drives only what it shows, and never talks`() = runBlocking { withTimeout(60.seconds) {
        val t = paired(codeTablette, "tablette")
        val me = t.me()!!
        assertEquals(listOf("commandes"), me.views)
        assertTrue(!me.admin && !me.talk && me.edit.isEmpty())
        val board = t.tableau("igor-admin")
        assertEquals(listOf("commandes"), board.views.map { it.jsonObject["path"]!!.jsonPrimitive.content })
        assertEquals(listOf("light.salon"), t.states().map { it.entityId })
        assertEquals(Outcome.Done, t.service("light.turn_off", listOf("light.salon")))
        assertTrue(t.service("light.turn_on", listOf("light.bureau")) is Outcome.Failed)
        assertTrue(runCatching { t.ask("bonsoir") }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { t.transcribe(byteArrayOf(1), "audio/mp4") }.exceptionOrNull() is SiteException)
        // The live changes it gets are those of its view only.
        val events = t.events().onEach { if (it == Event.Opened) emit() }.take(3).toList()
        assertEquals("light.salon", (events[1] as Event.State).state.entityId)
        assertEquals(Event.Reload, events[2])
    } }

    /** Les mises à jour (plan 7) : `ClientMaj` sur la porte signée, contre les vraies routes ; le dossier du banc est faux, rien ne s'installe. */
    @Test fun `the updates are read, prepared and launched through the signed door, and closed to the tablet`() = runBlocking { withTimeout(60.seconds) {
        val c = paired(code, "telephone")
        assertTrue(c.me()!!.updates)
        val maj = ClientMaj(c.porte())
        val tout = maj.tout()
        assertEquals("0.66.1", tout.igor.installee)
        assertEquals("0.67.0", tout.igor.disponible)
        assertEquals("pret", tout.igor.service)
        assertTrue(!tout.igor.aJour)
        assertEquals(null, tout.application)
        assertTrue(tout.maison.joignable)
        assertEquals(1, tout.maison.disponibles)
        assertEquals("repos", maj.etatIgor().etat?.phase)
        // La maison : la ligne, ses notes, la confirmation puis l'installation, par le seul chemin prévu.
        val ligne = maj.maison().single()
        assertEquals("update.un_module", ligne.id)
        assertEquals("1.1.0", ligne.nouvelle)
        assertTrue(maj.notes(ligne.id).contains("texte"))
        val pretMaison = maj.prepareMaison(listOf(ligne.id))
        assertEquals(listOf(ligne.id), pretMaison.lignes.map { it.id })
        assertEquals(listOf(ligne.id), maj.installeMaison(pretMaison.jeton, sauvegarde = false).lancees)
        val appels = loopback.send("GET", "https://$host/banc/calls", emptyMap(), null).body
        assertTrue(appels, appels.contains("update.install update.un_module"))
        // Igor : préparer, puis lancer ; la demande est déposée telle que le contrat la décrit, une seule fois.
        val pret = maj.prepareIgor()
        assertEquals("0.66.1" to "0.67.0", pret.de to pret.vers)
        val lance = maj.lanceIgor(pret.jeton)
        assertEquals("0.67.0", lance.vers)
        val demande = Json.parseToJsonElement(loopback.send("GET", "https://$host/banc/demande", emptyMap(), null).body).jsonObject["demande"]!!.jsonPrimitive.content
        assertEquals("{\"id\":\"${lance.id}\",\"vers\":\"0.67.0\"}\n", demande)
        val rejoue = runCatching { maj.lanceIgor(pret.jeton) }.exceptionOrNull()
        assertTrue(rejoue.toString(), rejoue is SiteException && rejoue.status in setOf(403, 409))
        // La tablette : confirmée, mais pas administratrice ; fermé, et /me ne lui annonce rien.
        val t = paired(codeTablette, "tablette")
        assertTrue(!t.me()!!.updates)
        val refus = runCatching { ClientMaj(t.porte()).tout() }.exceptionOrNull()
        assertEquals(403, (refus as SiteException).status)
    } }
}
