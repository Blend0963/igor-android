package work.igor.commun

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private class ScriptedStream(vararg opens: StreamAnswer) : StreamTransport {
    val urls = mutableListOf<String>()
    val headers = mutableListOf<Map<String, String>>()
    private val queue = ArrayDeque(opens.toList())
    override suspend fun open(url: String, headers: Map<String, String>): StreamAnswer {
        urls += url; this.headers += headers
        return queue.removeFirst()
    }
}

private fun lines(vararg l: String): Flow<String> = flowOf(*l)

class EventStreamTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(s: StreamTransport, clock: Long = 1_000_000L) =
        SiteClient(site, signer, object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = error("no") },
            "0123456789abcdef01234567", clock = { clock }, stream = s)

    @Test fun `states and reloads come as events, comments are ignored`() = runTest {
        val s = ScriptedStream(StreamAnswer(200, "", lines(
            ": ouvert", "",
            "event: etat", """data: {"entity_id":"light.salon","state":"on","attributes":{"friendly_name":"Salon","rgb_color":[255,0,0]}}""", "",
            ": ", "",
            "event: relire", "data: {}", "",
        )))
        val events = client(s).events().toList()
        assertEquals(3, events.size)
        assertEquals(Event.Opened, events[0])
        val st = (events[1] as Event.State).state
        assertEquals("light.salon", st.entityId)
        assertEquals("on", st.state)
        assertEquals("Salon", st.name)
        assertEquals(Event.Reload, events[2])
        assertEquals("https://igor.example/site/app/evenements", s.urls[0])
        assertTrue(s.headers[0]["X-Igor-Signature"]!!.isNotBlank())
        assertEquals("alertes", s.headers[0]["x-igor-route"])
    }

    @Test fun `a malformed event or an unknown one is skipped, never a crash`() = runTest {
        val s = ScriptedStream(StreamAnswer(200, "", lines(
            "event: etat", "data: {pas du json", "",
            "event: etat", """data: {"entity_id":"../x","state":"on"}""", "",
            "event: autre", "data: {}", "",
            "event: etat", """data: {"entity_id":"fan.a","state":"off"}""", "",
        )))
        val events = client(s).events().toList()
        assertEquals(listOf(Event.Opened, Event.State(EntityState("fan.a", "off", kotlinx.serialization.json.JsonObject(emptyMap())))), events)
    }

    @Test fun `data split over several lines is joined`() = runTest {
        val s = ScriptedStream(StreamAnswer(200, "", lines("event: etat", """data: {"entity_id":"light.a",""", """data: "state":"on"}""", "")))
        assertEquals("on", ((client(s).events().toList()[1]) as Event.State).state.state)
    }

    @Test fun `the stream ends when the site closes it, the caller then reads again`() = runTest {
        val s = ScriptedStream(StreamAnswer(200, "", lines(": ouvert", "")))
        assertEquals(listOf(Event.Opened), client(s).events().toList())
    }

    @Test fun `a wrong clock is put right once, then the stream opens`() = runTest {
        val s = ScriptedStream(
            StreamAnswer(401, """{"error":"clock","serverTime":5000000}""", lines()),
            StreamAnswer(200, "", lines(": ouvert")),
        )
        val c = client(s)
        assertEquals(listOf(Event.Opened), c.events().toList())
        assertEquals("1000000", s.headers[0]["X-Igor-Time"])
        assertEquals("5000000", s.headers[1]["X-Igor-Time"])
    }

    @Test fun `refused, too many or absent says so`() = runTest {
        assertEquals(401, (runCatching { client(ScriptedStream(StreamAnswer(401, """{"error":"refused"}""", lines()))).events().toList() }.exceptionOrNull() as SiteException).status)
        assertEquals(429, (runCatching { client(ScriptedStream(StreamAnswer(429, "{}", lines()))).events().toList() }.exceptionOrNull() as SiteException).status)
        assertEquals(404, (runCatching { client(ScriptedStream(StreamAnswer(404, "{}", lines()))).events().toList() }.exceptionOrNull() as SiteException).status)
    }

    @Test fun `without a stream transport the client says so`() = runTest {
        val c = SiteClient(site, signer, object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = error("no") }, "0123456789abcdef01234567")
        assertTrue(runCatching { c.events().toList() }.exceptionOrNull() is SiteException)
    }

    @Test fun `the parser alone`() {
        val p = SseParser()
        assertEquals(null, p.feed("event: etat"))
        assertEquals(null, p.feed("""data: {"entity_id":"cover.v","state":"open","attributes":{"current_position":40}}"""))
        val e = p.feed("") as Event.State
        assertEquals(JsonPrimitive(40), e.state.attributes["current_position"])
        assertEquals(null, p.feed(""))
    }

    private fun voiture(data: String): Event? {
        val p = SseParser()
        p.feed("event: voiture"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `the car running or not (event voiture) is read strictly`() {
        assertEquals(Event.Voiture(true, 1_764_770_000_000), voiture("""{"marche":true,"a":1764770000000}"""))
        assertEquals(Event.Voiture(false, 0), voiture("""{"marche":false,"a":0}"""))
        // Strictement : un booléen, un instant entier positif, rien d'autre.
        for (faux in listOf(
            """{"marche":"true","a":1}""", """{"marche":1,"a":1}""", """{"marche":true}""", """{"a":1}""",
            """{"marche":true,"a":-1}""", """{"marche":true,"a":1.5}""", """{"marche":true,"a":"1"}""",
            """{"marche":true,"a":1,"autre":2}""", """[true,1]""", "pas du json", "",
        )) assertEquals(faux, null, voiture(faux))
    }

    private fun reconnues(data: String): Event? {
        val p = SseParser()
        p.feed("event: reconnues"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `a new recognised song (event reconnues) is read strictly, the instant alone`() {
        assertEquals(Event.Reconnues(1_765_400_000_000), reconnues("""{"a":1765400000000}"""))
        for (faux in listOf(
            """{"a":-1}""", """{"a":"1"}""", """{"a":1.5}""", """{"a":1,"titre":"X"}""", """{}""", "[1]", "pas du json", "",
        )) assertEquals(faux, null, reconnues(faux))
    }

    private fun autoradio(data: String): Event? {
        val p = SseParser()
        p.feed("event: autoradio"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `the head unit online or not (event autoradio) is read strictly`() {
        assertEquals(Event.Autoradio(true, 1_764_770_000_000), autoradio("""{"enLigne":true,"a":1764770000000}"""))
        assertEquals(Event.Autoradio(false, 0), autoradio("""{"enLigne":false,"a":0}"""))
        for (faux in listOf(
            """{"enLigne":"true","a":1}""", """{"enLigne":1,"a":1}""", """{"enLigne":true}""", """{"a":1}""",
            """{"enLigne":true,"a":-1}""", """{"enLigne":true,"a":1.5}""", """{"enLigne":true,"a":"1"}""",
            """{"enLigne":true,"a":1,"autre":2}""", """{"marche":true,"a":1}""", "[true,1]", "pas du json", "",
        )) assertEquals(faux, null, autoradio(faux))
    }

    private fun igor(data: String): Event? {
        val p = SseParser()
        p.feed("event: igor"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `a message from Igor for the car radio (event igor) is passed on as an object`() {
        val e = igor("""{"id":"m1","a":1,"sorte":"conseil","titre":"Pause","texte":"","urgence":"conseil","expire":2}""") as Event.Igor
        assertEquals(JsonPrimitive("m1"), e.message["id"])
        // L'autoradio le lit strictement ensuite (MessagesSite) ; ici, seul un objet passe.
        for (faux in listOf("[1]", "pas du json", "\"texte\"", "")) assertEquals(faux, null, igor(faux))
    }

    private fun moment(data: String): Event? {
        val p = SseParser()
        p.feed("event: moment"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `the living widget's moments (event moment) are read strictly`() {
        val e = moment("""{"v":1,"a":7,"liste":[{"id":"j","niveau":"journee","sujet":"meteo","phrase":"9°, pluie vers 17 h.","mot":"pluie","source":"Maison","depuis":1,"actions":[]}]}""") as Event.Moment
        assertEquals(7L, e.liste.a)
        assertEquals("pluie", e.liste.liste.single().mot)
        // Le paquet v2 (widget vivant v2) se lit aussi ; une version inconnue, non.
        assertEquals(2, (moment("""{"v":2,"a":7,"liste":[]}""") as Event.Moment).liste.v)
        for (faux in listOf("""{"v":3,"a":7,"liste":[]}""", """{"a":7,"liste":[]}""", "[1]", "pas du json", "")) assertEquals(faux, null, moment(faux))
    }
}
