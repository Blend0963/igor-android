package work.igor.commun

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private const val ID = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

private fun parse(event: String, data: String): Event? {
    val p = SseParser()
    p.feed("event: $event")
    p.feed("data: $data")
    return p.feed("")
}

/** What the site says, and what it is sent back. */
class InboxTest {
    @Test fun `a notification is read as plain text, bounded`() {
        val e = parse("message", """{"id":"$ID","kind":"notification","title":"Porte\u0007 ouverte","text":"<b>Le garage</b>\nest ouvert","at":1700000000000}""") as Event.Message
        assertEquals(ID, e.message.id)
        assertEquals("Porte ouverte", e.message.title)
        // Never HTML: the tags stay as they are, shown as letters.
        assertEquals("<b>Le garage</b>\nest ouvert", e.message.text)
        assertEquals(1700000000000, e.message.at)
        val long = parse("message", """{"id":"$ID","kind":"notification","title":"${"t".repeat(300)}","text":"${"x".repeat(5000)}","at":1}""") as Event.Message
        assertEquals(80, long.message.title.length)
        assertEquals(1000, long.message.text.length)
    }

    @Test fun `a message without a readable id is dropped, one of another kind or without text is acknowledged only`() {
        assertNull(parse("message", """{"id":"../../x","kind":"notification","title":"a","text":"b","at":1}"""))
        assertNull(parse("message", """{"kind":"notification","title":"a","text":"b","at":1}"""))
        assertNull(parse("message", "pas du json"))
        assertEquals(Event.Ignored(ID), parse("message", """{"id":"$ID","kind":"sondage","title":"a","text":"b","at":1}"""))
        assertEquals(Event.Ignored(ID), parse("message", """{"id":"$ID","kind":"notification","title":"","text":"  ","at":1}"""))
    }

    @Test fun `the orders, as the contract says`() {
        fun order(kind: String, value: String?) = parse("ordre", """{"id":"$ID","kind":"$kind",${if (value != null) "\"value\":$value," else ""}"at":5}""")
        assertEquals(Event.Order(ID, 5, DeviceOrder.Screen(true)), order("ecran", "\"on\""))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Screen(false)), order("ecran", "\"off\""))
        // « veille » (le bouton du mur) : éteint sans dire « la maison dort ».
        assertEquals(Event.Order(ID, 5, DeviceOrder.Screen(false, douce = true)), order("ecran", "\"veille\""))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Brightness(0)), order("luminosite", "0"))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Brightness(100)), order("luminosite", "100"))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Brightness(42)), order("luminosite", "42.0"))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Home), order("accueil", null))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Ring), order("sonner", "null"))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Open(OpenTarget.Conversation)), order("ouvrir", "\"conversation\""))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Open(OpenTarget.Board("igor-maison", null))), order("ouvrir", "\"tableau/igor-maison\""))
        assertEquals(Event.Order(ID, 5, DeviceOrder.Open(OpenTarget.Board("igor-maison", "salon"))), order("ouvrir", "\"tableau/igor-maison/salon\""))
    }

    @Test fun `an unknown or malformed order is acknowledged and nothing else`() {
        fun order(kind: String, value: String) = parse("ordre", """{"id":"$ID","kind":"$kind","value":$value,"at":5}""")
        for ((k, v) in listOf(
            "ecran" to "\"demi\"", "ecran" to "1", "luminosite" to "101", "luminosite" to "-1", "luminosite" to "\"50\"", "luminosite" to "12.5",
            "ouvrir" to "\"https://ailleurs.example\"", "ouvrir" to "\"tableau/../x\"", "ouvrir" to "\"tableau/Maison\"", "ouvrir" to "\"tableau/a/b/c\"",
            "ouvrir" to "\"tableau/\"", "ouvrir" to "3", "effacer" to "true",
        )) assertEquals("$k $v", Event.Ignored(ID), order(k, v))
        // Without an id, it cannot even be acknowledged.
        assertNull(parse("ordre", """{"kind":"sonner","at":5}"""))
        // Without its time, it cannot be judged fresh: acknowledged only.
        assertEquals(Event.Ignored(ID), parse("ordre", """{"id":"$ID","kind":"sonner"}"""))
    }

    @Test fun `the opening target is checked on its own too`() {
        assertEquals(OpenTarget.Conversation, OpenTarget.parse("conversation"))
        assertEquals(OpenTarget.Board("a-1", "v-2"), OpenTarget.parse("tableau/a-1/v-2"))
        assertNull(OpenTarget.parse("tableau/a b"))
        assertNull(OpenTarget.parse("tableau/${"a".repeat(41)}"))
        assertNull(OpenTarget.parse("conversation/x"))
        assertNull(OpenTarget.parse(null))
        assertEquals("tableau/a-1/v-2", OpenTarget.Board("a-1", "v-2").text)
    }

    @Test fun `a position is read within bounds, else dropped`() {
        val e = parse("position", """{"from":"Téléphone","lat":48.85,"lon":2.35,"accuracy":12.5,"speed":3.2,"bearing":null,"altitude":35,"at":7}""") as Event.Position
        assertEquals("Téléphone", e.from)
        assertEquals(Fix(48.85, 2.35, 12.5, 3.2, null, 35.0, 7), e.fix)
        // The site's own bounds: 200 m/s, 20 000 m, null values.
        val far = parse("position", """{"from":"Téléphone","lat":-90,"lon":180,"accuracy":100000,"speed":200,"bearing":360,"altitude":20000,"at":7}""") as Event.Position
        assertEquals(Fix(-90.0, 180.0, 100_000.0, 200.0, 0.0, 20_000.0, 7), far.fix)
        val bare = parse("position", """{"from":"Téléphone","lat":1,"lon":2,"accuracy":0,"speed":null,"bearing":null,"altitude":null,"at":7}""") as Event.Position
        assertEquals(Fix(1.0, 2.0, 0.0, null, null, null, 7), bare.fix)
        assertNull(parse("position", """{"from":"x","lat":1,"lon":1,"accuracy":1,"speed":200.5,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":1,"lon":1,"accuracy":1,"altitude":20001,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":91,"lon":2,"accuracy":1,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":1,"lon":181,"accuracy":1,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":1,"lon":1,"accuracy":-1,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":1,"lon":1,"accuracy":1,"bearing":400,"at":7}"""))
        assertNull(parse("position", """{"from":"x","lat":1,"lon":1,"accuracy":1}"""))
    }

    @Test fun `ids seen are remembered, bounded, and kept between runs`() {
        val seen = SeenIds(max = 3)
        assertTrue(seen.add("a"))
        assertFalse(seen.add("a"))
        seen.add("b"); seen.add("c"); seen.add("d")
        // The oldest is forgotten first.
        assertTrue(seen.add("a"))
        val again = SeenIds.decode(seen.encode(), max = 3)
        assertFalse(again.add("d"))
        assertFalse(again.add("a"))
        assertTrue(SeenIds.decode("pas,../bon,ok", max = 10).add("../bon"))
        assertFalse(SeenIds.decode("pas,../bon,ok", max = 10).add("ok"))
        assertTrue(SeenIds.decode(null).add("x"))
    }

    @Test fun `acknowledgements leave by hundreds, the failed ones stay`() {
        val q = AckQueue(max = 250)
        repeat(230) { q.add("id-$it") }
        q.add("id-3")
        assertEquals(230, q.size)
        val first = q.next()
        assertEquals(100, first.size)
        assertEquals("id-0", first[0])
        q.done(first)
        assertEquals(130, q.size)
        assertEquals("id-100", q.next()[0])
        repeat(200) { q.add("x-$it") }
        // Bounded: the oldest give way.
        assertEquals(250, q.size)
    }

    @Test fun `the wait grows to a minute, and starts again after a stream that held`() {
        var now = 0L
        val b = Backoff(firstMs = 1_000, maxMs = 60_000, stableMs = 30_000, clock = { now })
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), List(8) { b.next() })
        b.opened(); now += 5_000
        // Open five seconds only: the site may be closing it at once, the wait goes on growing.
        assertEquals(60_000L, b.next())
        b.opened(); now += 30_000
        assertEquals(1_000L, b.next())
    }

    @Test fun `an order is followed only while fresh`() {
        assertTrue(DeviceOrder.fresh(at = 1_000_000, siteNow = 1_000_000 + 119_000))
        assertFalse(DeviceOrder.fresh(at = 1_000_000, siteNow = 1_000_000 + 121_000))
        assertTrue(DeviceOrder.fresh(at = 1_000_000 + 60_000, siteNow = 1_000_000))
        assertFalse(DeviceOrder.fresh(at = 1_000_000 + 10 * 60_000, siteNow = 1_000_000))
    }

    @Test fun `the user's name for an order`() {
        assertEquals("Allumer l'écran", DeviceOrder.Screen(true).label)
        assertEquals("Ouvrir le tableau igor-maison", DeviceOrder.Open(OpenTarget.Board("igor-maison", null)).label)
    }
}

private class FakeLink(private val now: () -> Long = { 1_000_000L }) : LinkSource {
    val streams = ArrayDeque<Flow<Event>>()
    val acked = mutableListOf<List<String>>()
    var ackFails = 0
    var opens = 0
    override fun events(): Flow<Event> { opens++; return streams.removeFirstOrNull() ?: flow { awaitCancellation() } }
    override suspend fun received(ids: List<String>) {
        if (ackFails > 0) { ackFails--; throw java.io.IOException("coupé") }
        acked += ids
    }
    override fun siteNow(): Long = now()
}

private class LinkRecorder : LinkHandler {
    val messages = mutableListOf<DeviceMessage>()
    val orders = mutableListOf<DeviceOrder>()
    val positions = mutableListOf<Fix>()
    val others = mutableListOf<Event>()
    override suspend fun message(m: DeviceMessage) { messages += m }
    override suspend fun order(o: DeviceOrder) { orders += o }
    override fun position(from: String, fix: Fix) { positions += fix }
    override fun other(e: Event) { others += e }
}

private fun msg(id: String) = Event.Message(DeviceMessage(id, "Igor", "Bonjour", 1))

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceLinkTest {
    @Test fun `a message is shown once and acknowledged, even sent twice`() = runTest {
        val link = FakeLink()
        link.streams += flowOf(Event.Opened, msg("m-1"), msg("m-1"), msg("m-2"))
        val h = LinkRecorder()
        val seen = SeenIds()
        val d = DeviceLink(link, h, seen, pause = { kotlinx.coroutines.delay(it) })
        backgroundScope.launch { d.run() }
        runCurrent()
        assertEquals(listOf("m-1", "m-2"), h.messages.map { it.id })
        assertEquals(listOf("m-1", "m-1", "m-2"), link.acked.flatten())
        assertFalse(seen.add("m-2"))
    }

    @Test fun `orders are done when fresh, an old one or an unknown one is only acknowledged`() = runTest {
        val link = FakeLink(now = { 10_000_000L })
        link.streams += flowOf(
            Event.Opened,
            Event.Order("o-1", 10_000_000L - 5_000, DeviceOrder.Screen(true)),
            Event.Order("o-2", 10_000_000L - 10 * 60_000, DeviceOrder.Ring),
            Event.Ignored("o-3"),
            Event.Order("o-1", 10_000_000L - 5_000, DeviceOrder.Screen(true)),
        )
        val h = LinkRecorder()
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf<DeviceOrder>(DeviceOrder.Screen(true)), h.orders)
        assertEquals(listOf("o-1", "o-2", "o-3", "o-1"), link.acked.flatten())
    }

    @Test fun `the car running is followed only when fresh and never older than the last one`() = runTest {
        val n = 10_000_000L
        val link = FakeLink(now = { n })
        link.streams += flowOf(
            Event.Opened,
            Event.Voiture(true, n - 5_000),
            // Plus vieux que le précédent : ignoré.
            Event.Voiture(false, n - 6_000),
            // Plus de deux minutes : ignoré.
            Event.Voiture(false, n - 121_000),
            // Daté trop loin devant : ignoré.
            Event.Voiture(false, n + 121_000),
            Event.Voiture(false, n - 1_000),
        )
        val h = LinkRecorder()
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf(Event.Opened, Event.Voiture(true, n - 5_000), Event.Voiture(false, n - 1_000)), h.others)
        assertTrue(link.acked.isEmpty())
    }

    @Test fun `the head unit online is followed even when old (online for hours), never older than the last one`() = runTest {
        val n = 10_000_000L
        val link = FakeLink(now = { n })
        link.streams += flowOf(
            Event.Opened,
            // En ligne depuis trois heures : toujours vrai.
            Event.Autoradio(true, n - 3 * 3_600_000),
            // Plus vieux que le précédent : ignoré.
            Event.Autoradio(false, n - 4 * 3_600_000),
            Event.Autoradio(false, n - 1_000),
        )
        val h = LinkRecorder()
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf(Event.Opened, Event.Autoradio(true, n - 3 * 3_600_000), Event.Autoradio(false, n - 1_000)), h.others)
        assertTrue(link.acked.isEmpty())
    }

    @Test fun `positions and states go to whoever listens, nothing to acknowledge`() = runTest {
        val link = FakeLink()
        val fix = Fix(1.0, 2.0, 3.0, null, null, null, 4)
        val state = Event.State(EntityState("light.a", "on", JsonObject(emptyMap())))
        link.streams += flowOf(Event.Opened, Event.Position("Téléphone", fix), state)
        val h = LinkRecorder()
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf(fix), h.positions)
        assertEquals(listOf(Event.Opened, state), h.others)
        assertTrue(link.acked.isEmpty())
    }

    @Test fun `an acknowledgement that fails is sent again later`() = runTest {
        val link = FakeLink()
        link.ackFails = 1
        val live = MutableSharedFlow<Event>()
        link.streams += flow { emit(Event.Opened); emit(msg("m-1")); live.collect { emit(it) } }
        val h = LinkRecorder()
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertTrue(link.acked.isEmpty())
        live.emit(msg("m-2"))
        runCurrent()
        assertEquals(listOf("m-1", "m-2"), link.acked.flatten())
        assertEquals(2, h.messages.size)
    }

    @Test fun `a failed acknowledgement is not posted again at every state of the house`() = runTest {
        var tries = 0
        val link = object : LinkSource by FakeLink() {
            override suspend fun received(ids: List<String>) { tries++; throw java.io.IOException("500") }
        }
        val state = Event.State(EntityState("light.a", "on", JsonObject(emptyMap())))
        val src = FakeLink()
        src.streams += flowOf(Event.Opened, msg("m-1"), *Array(50) { state })
        val both = object : LinkSource by link { override fun events() = src.events() }
        backgroundScope.launch { DeviceLink(both, LinkRecorder(), SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(1, tries)
    }

    @Test fun `the stream falls, it is opened again after a growing wait, the status says so`() = runTest {
        val link = FakeLink()
        link.streams += flow { emit(Event.Opened); throw java.io.IOException("tunnel") }
        link.streams += flow { throw SiteException(502, "x") }
        link.streams += flow { emit(Event.Opened); awaitCancellation() }
        val d = DeviceLink(link, LinkRecorder(), SeenIds(), backoff = Backoff(clock = { currentTime }), pause = { kotlinx.coroutines.delay(it) })
        backgroundScope.launch { d.run() }
        runCurrent()
        assertEquals(1, link.opens)
        assertEquals(LinkStatus.Waiting, d.status.value)
        advanceTimeBy(1_001); runCurrent()
        assertEquals(2, link.opens)
        advanceTimeBy(1_500); runCurrent()
        assertEquals(2, link.opens)
        advanceTimeBy(600); runCurrent()
        assertEquals(3, link.opens)
        assertEquals(LinkStatus.Connected, d.status.value)
    }

    @Test fun `the tunnel is back, the link is opened again at once, and its waits start over`() = runTest {
        val link = FakeLink()
        repeat(6) { link.streams += flow { throw java.io.IOException("tunnel") } }
        link.streams += flow { throw java.io.IOException("encore") }
        link.streams += flow { emit(Event.Opened); awaitCancellation() }
        val d = DeviceLink(link, LinkRecorder(), SeenIds(), backoff = Backoff(clock = { currentTime }), pause = { kotlinx.coroutines.delay(it) })
        backgroundScope.launch { d.run() }
        advanceTimeBy(32_000); runCurrent()
        assertEquals(6, link.opens)
        d.reveille(); runCurrent()
        assertEquals(7, link.opens)
        // Repartie de 1 s, et non des 32 s où l'attente en était.
        advanceTimeBy(1_001); runCurrent()
        assertEquals(8, link.opens)
        assertEquals(LinkStatus.Connected, d.status.value)
    }

    @Test fun `removed by the owner, the link stops for good`() = runTest {
        val link = FakeLink()
        link.streams += flow { throw SiteException(401, "x", "refused") }
        val d = DeviceLink(link, LinkRecorder(), SeenIds(), pause = { kotlinx.coroutines.delay(it) })
        d.run()
        assertEquals(LinkStatus.Refused, d.status.value)
        assertEquals(1, link.opens)
    }

    @Test fun `a handler that fails does not break the link, the event is still acknowledged`() = runTest {
        val link = FakeLink()
        link.streams += flowOf(Event.Opened, msg("m-1"), msg("m-2"))
        val h = object : LinkHandler {
            val shown = mutableListOf<String>()
            override suspend fun message(m: DeviceMessage) { if (m.id == "m-1") error("canal absent"); shown += m.id }
            override suspend fun order(o: DeviceOrder) {}
        }
        backgroundScope.launch { DeviceLink(link, h, SeenIds(), pause = { kotlinx.coroutines.delay(it) }).run() }
        runCurrent()
        assertEquals(listOf("m-2"), h.shown)
        assertEquals(listOf("m-1", "m-2"), link.acked.flatten())
    }
}

private class LinkScripted(vararg answers: Pair<Int, String>) : Transport {
    val urls = mutableListOf<String>()
    val bodies = mutableListOf<String>()
    private val queue = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        urls += "$method $url"; bodies += body?.decodeToString() ?: ""
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
}

class SiteLinkTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000L }, clockOffset = 500)

    @Test fun `acknowledgements are posted signed, a hundred at most`() = runTest {
        val t = LinkScripted(200 to "{}")
        client(t).received(List(150) { "id-$it" })
        assertEquals("POST https://igor.example/site/app/recu", t.urls[0])
        assertEquals(100, Json.parseToJsonElement(t.bodies[0]).let { (it as JsonObject)["ids"]!!.jsonArray.size })
        assertTrue(runCatching { client(LinkScripted(502 to "{}")).received(listOf("a")) }.exceptionOrNull() is SiteException)
    }

    @Test fun `the site's time is the phone's corrected`() {
        assertEquals(1_500L, client(LinkScripted()).siteNow())
    }

    @Test fun `a position is checked, then posted, and the site's refusals are said`() = runTest {
        val fix = Fix(48.85, 2.35, 10.0, null, 90.0, null, 1_000)
        val t = LinkScripted(200 to "{}", 403 to "{}", 429 to "{}", 400 to "{}")
        val c = client(t)
        assertEquals(Delivery.Done, c.sendPosition(fix))
        val body = Json.parseToJsonElement(t.bodies[0]) as JsonObject
        assertEquals("48.85", body["lat"]!!.jsonPrimitive.content)
        assertEquals("90.0", body["bearing"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("speed"))
        assertEquals(Delivery.NotAllowed, c.sendPosition(fix))
        // The site's 429 (under 5 s): too soon, said once, not retried.
        assertEquals(Delivery.TooSoon, c.sendPosition(fix))
        assertTrue(c.sendPosition(fix) is Delivery.Failed)
        // Out of bounds: nothing is sent.
        assertTrue(c.sendPosition(fix.copy(lat = 95.0)) is Delivery.Failed)
        assertEquals(4, t.urls.size)
        assertEquals("POST https://igor.example/site/app/position", t.urls[0])
    }

    @Test fun `the device's state is posted, too soon is said`() = runTest {
        val t = LinkScripted(200 to "{}", 429 to "{}")
        val c = client(t)
        assertEquals(Delivery.Done, c.sendState(DeviceState(battery = 80, charging = true, screenOn = false)))
        val body = Json.parseToJsonElement(t.bodies[0]) as JsonObject
        assertEquals("80", body["battery"]!!.jsonPrimitive.content)
        assertEquals("off", body["screen"]!!.jsonPrimitive.content)
        assertEquals("POST https://igor.example/site/app/etat", t.urls[0])
        // The site's 429 (under 2 s): too soon, not retried.
        assertEquals(Delivery.TooSoon, c.sendState(DeviceState(79, true, false)))
        assertEquals(2, t.urls.size)
    }

    @Test fun `messages and orders come through the client's stream`() = runTest {
        val s = object : StreamTransport {
            override suspend fun open(url: String, headers: Map<String, String>) = StreamAnswer(200, "", flowOf(
                "event: message", """data: {"id":"$ID","kind":"notification","title":"T","text":"x","at":1}""", "",
                "event: ordre", """data: {"id":"$ID","kind":"accueil","at":2}""", "",
            ))
        }
        val c = SiteClient(site, JcaSigner(keys.private, keys.public), LinkScripted(), "0123456789abcdef01234567", stream = s)
        val events = c.events().toList()
        assertEquals(3, events.size)
        assertTrue(events[1] is Event.Message)
        assertEquals(Event.Order(ID, 2, DeviceOrder.Home), events[2])
    }

    @Test fun `orders without a value come as the site sends them, and a relayed position too`() = runTest {
        val s = object : StreamTransport {
            override suspend fun open(url: String, headers: Map<String, String>) = StreamAnswer(200, "", flowOf(
                "event: ordre", """data: {"id":"$ID","kind":"accueil","value":null,"at":2}""", "",
                "event: ordre", """data: {"id":"$ID","kind":"sonner","value":null,"at":3}""", "",
                "event: position", """data: {"from":"Téléphone","lat":45,"lon":5,"accuracy":8,"speed":null,"bearing":null,"altitude":null,"at":4}""", "",
            ))
        }
        val c = SiteClient(site, JcaSigner(keys.private, keys.public), LinkScripted(), "0123456789abcdef01234567", stream = s)
        val events = c.events().toList()
        assertEquals(Event.Order(ID, 2, DeviceOrder.Home), events[1])
        assertEquals(Event.Order(ID, 3, DeviceOrder.Ring), events[2])
        assertEquals(Event.Position("Téléphone", Fix(45.0, 5.0, 8.0, null, null, null, 4)), events[3])
    }
}

class DeviceRulesTest {
    @Test fun `the home screen is offered to the tablet and the car radio, and only when asked`() {
        assertTrue(DeviceRules.homeScreen("tablette", wanted = true))
        assertFalse(DeviceRules.homeScreen("tablette", wanted = false))
        assertTrue(DeviceRules.homeScreen("autoradio", wanted = true))
        assertFalse(DeviceRules.homeScreen("autoradio", wanted = false))
        assertFalse(DeviceRules.homeScreen("telephone", wanted = true))
        assertFalse(DeviceRules.homeScreen(null, wanted = true))
        assertTrue(DeviceRules.kiosk("tablette"))
        assertFalse(DeviceRules.kiosk("autoradio"))
    }

    @Test fun `the phone's position for the phones, the GPS relay for the car radio`() {
        assertTrue(DeviceRules.sendsOwnPosition("telephone"))
        assertTrue(DeviceRules.sendsOwnPosition(null))
        assertFalse(DeviceRules.sendsOwnPosition("tablette"))
        assertFalse(DeviceRules.sendsOwnPosition("autoradio"))
        assertTrue(DeviceRules.relaysGps("autoradio"))
        assertFalse(DeviceRules.relaysGps("telephone"))
        assertFalse(DeviceRules.relaysGps(null))
    }

    @Test fun `the window's brightness follows Igor only when asked, never fully black`() {
        assertEquals(-1f, DeviceRules.windowBrightness(50, follow = false))
        assertEquals(-1f, DeviceRules.windowBrightness(null, follow = true))
        assertEquals(0.5f, DeviceRules.windowBrightness(50, follow = true))
        assertEquals(0.01f, DeviceRules.windowBrightness(0, follow = true))
        assertEquals(1f, DeviceRules.windowBrightness(100, follow = true))
    }

    @Test fun `each message has its own notification number, never the connection's`() {
        val a = DeviceRules.notificationId("m-1")
        assertEquals(a, DeviceRules.notificationId("m-1"))
        assertTrue(a != DeviceRules.notificationId("m-2"))
        assertTrue(a >= 1_000)
    }

    @Test fun `the connection's state in words`() {
        assertEquals("Igor connecté", LinkStatus.Connected.text)
        assertEquals("Éteinte", LinkStatus.Off.text)
    }
}
