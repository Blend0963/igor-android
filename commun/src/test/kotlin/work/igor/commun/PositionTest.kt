package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class PositionWireTest {
    private val now = 1_800_000_000_000L
    private fun wire(extra: String = "", at: Long = now - 2_000) =
        """{"from":"Téléphone","lat":48.85,"lon":2.35,"accuracy":12.5,"speed":13.9,"bearing":271,"altitude":35.2,"at":$at$extra}"""

    @Test fun `a position event is read whole`() {
        val r = PositionWire.parse(wire(), now)!!
        assertEquals("Téléphone", r.from)
        assertEquals(Fix(48.85, 2.35, 12.5, 13.9, 271.0, 35.2, now - 2_000), r.fix)
    }

    @Test fun `the optional values may be null or missing`() {
        val r = PositionWire.parse("""{"from":"T","lat":1,"lon":2,"accuracy":5,"speed":null,"bearing":null,"at":$now}""", now)!!
        assertEquals(Fix(1.0, 2.0, 5.0, null, null, null, now), r.fix)
    }

    @Test fun `anything out of bounds, not a number or malformed is dropped`() {
        val bad = listOf(
            "",
            "pas du json",
            "[]",
            """{"from":"T","lat":91,"lon":2,"accuracy":5,"at":$now}""",
            """{"from":"T","lat":-90.5,"lon":2,"accuracy":5,"at":$now}""",
            """{"from":"T","lat":1,"lon":180.1,"accuracy":5,"at":$now}""",
            """{"from":"T","lat":"1","lon":2,"accuracy":5,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":-1,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"at":"$now"}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"speed":-3,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"speed":500,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"bearing":360.5,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"altitude":99999,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"speed":200.1,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"altitude":20000.5,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":5,"altitude":-1000.5,"at":$now}""",
            """{"from":"T","lat":1,"lon":2,"accuracy":100001,"at":$now}""",
            """{"from":"","lat":1,"lon":2,"accuracy":5,"at":$now}""",
            """{"from":"\u0007","lat":1,"lon":2,"accuracy":5,"at":$now}""",
            """{"lat":1,"lon":2,"accuracy":5,"at":$now}""",
            """{"from":"T","lat":1e999,"lon":2,"accuracy":5,"at":$now}""",
        )
        for (b in bad) assertNull(b, PositionWire.parse(b, now))
    }

    @Test fun `the site's bounds are accepted whole, and its sender's name cleaned rather than refused`() {
        val edge = PositionWire.parse("""{"from":"T","lat":90,"lon":-180,"accuracy":100000,"speed":200,"bearing":0,"altitude":-1000,"at":$now}""", now)!!
        assertEquals(Fix(90.0, -180.0, 100_000.0, 200.0, 0.0, -1_000.0, now), edge.fix)
        assertEquals(20_000.0, PositionWire.parse("""{"from":"T","lat":1,"lon":2,"accuracy":5,"altitude":20000,"at":$now}""", now)!!.fix.altitude)
        assertEquals("ab", PositionWire.parse("""{"from":"a\u0007b","lat":1,"lon":2,"accuracy":5,"at":$now}""", now)!!.from)
        assertEquals(64, PositionWire.parse("""{"from":"${"x".repeat(80)}","lat":1,"lon":2,"accuracy":5,"at":$now}""", now)!!.from.length)
        // A time written with a decimal point is still a time.
        assertEquals(now, PositionWire.parse("""{"from":"T","lat":1,"lon":2,"accuracy":5,"at":$now.0}""", now)!!.fix.at)
    }

    @Test fun `a position older than ten minutes, or from the future, is dropped`() {
        assertNotNull(PositionWire.parse(wire(at = now - 9 * 60_000), now))
        assertNull(PositionWire.parse(wire(at = now - 11 * 60_000), now))
        assertNotNull(PositionWire.parse(wire(at = now + 30_000), now))
        assertNull(PositionWire.parse(wire(at = now + 2 * 60_000), now))
    }

    @Test fun `the body of POST position holds only what is known`() {
        val full = Json.parseToJsonElement(PositionWire.body(Fix(48.85, 2.35, 12.5, 13.9, 271.0, 35.2, now))!!.decodeToString()) as JsonObject
        assertEquals(setOf("lat", "lon", "accuracy", "speed", "bearing", "altitude", "at"), full.keys)
        assertEquals("48.85", full["lat"]!!.jsonPrimitive.content)
        assertEquals("$now", full["at"]!!.jsonPrimitive.content)
        val bare = Json.parseToJsonElement(PositionWire.body(Fix(1.0, 2.0, 5.0, null, null, null, now))!!.decodeToString()) as JsonObject
        assertEquals(setOf("lat", "lon", "accuracy", "at"), bare.keys)
    }

    @Test fun `a fix Android gives badly is cleaned or not sent`() {
        // Strange optional values are left out rather than refused by the site.
        val o = Json.parseToJsonElement(PositionWire.body(Fix(1.0, 2.0, 5.0, Double.NaN, 400.0, 1e6, now))!!.decodeToString()) as JsonObject
        val fast = Json.parseToJsonElement(PositionWire.body(Fix(1.0, 2.0, 5.0, 250.0, null, 25_000.0, now))!!.decodeToString()) as JsonObject
        assertEquals(setOf("lat", "lon", "accuracy", "at"), fast.keys)
        assertEquals(setOf("lat", "lon", "accuracy", "at"), o.keys)
        // Bearing 360 is north.
        val n = Json.parseToJsonElement(PositionWire.body(Fix(1.0, 2.0, 5.0, null, 360.0, null, now))!!.decodeToString()) as JsonObject
        assertEquals("0.0", n["bearing"]!!.jsonPrimitive.content)
        // Without a place, nothing.
        assertNull(PositionWire.body(Fix(Double.NaN, 2.0, 5.0, null, null, null, now)))
        assertNull(PositionWire.body(Fix(1.0, 200.0, 5.0, null, null, null, now)))
        assertNull(PositionWire.body(Fix(1.0, 2.0, Double.POSITIVE_INFINITY, null, null, null, now)))
        assertNull(PositionWire.body(Fix(1.0, 2.0, 5.0, null, null, null, 0)))
    }

    @Test fun `what the phone sends, the radio reads back`() {
        val f = Fix(-33.9, 151.2, 8.0, 0.0, 0.0, -2.0, now)
        val body = Json.parseToJsonElement(PositionWire.body(f)!!.decodeToString()) as JsonObject
        val event = JsonObject(body + ("from" to kotlinx.serialization.json.JsonPrimitive("Téléphone"))).toString()
        assertEquals(f, PositionWire.parse(event, now)!!.fix)
    }
}

class DistanceTest {
    @Test fun `haversine, on known places`() {
        // Paris (Notre-Dame) to Lyon (Bellecour): about 392 km.
        assertEquals(392_000.0, Geo.distanceM(48.853, 2.3499, 45.7578, 4.832), 3_000.0)
        assertEquals(0.0, Geo.distanceM(10.0, 10.0, 10.0, 10.0), 1e-9)
        // A thousandth of a degree of latitude: about 111 m.
        assertEquals(111.2, Geo.distanceM(45.0, 5.0, 45.001, 5.0), 0.5)
        // Across the date line.
        assertEquals(22_200.0, Geo.distanceM(0.0, 179.9, 0.0, -179.9), 200.0)
    }
}

class PositionPolicyTest {
    private val t0 = 1_800_000_000_000L
    private fun fix(dLatM: Double = 0.0, at: Long = t0, acc: Double = 10.0) = Fix(45.0 + dLatM / 111_195.0, 5.0, acc, null, null, null, at)

    @Test fun `the first position goes at once`() {
        assertTrue(PositionPolicy().shouldSend(fix(), t0))
    }

    @Test fun `moved more than 25 m, every 30 s at most`() {
        val p = PositionPolicy()
        p.sent(fix(), t0)
        assertFalse(p.shouldSend(fix(40.0), t0 + 29_000))
        assertTrue(p.shouldSend(fix(40.0), t0 + 30_000))
        // Measured from what was last sent, not from the last fix seen.
        p.sent(fix(40.0), t0 + 30_000)
        assertFalse(p.shouldSend(fix(55.0), t0 + 90_000))
        assertTrue(p.shouldSend(fix(70.0), t0 + 90_000))
    }

    @Test fun `still, every ten minutes`() {
        val p = PositionPolicy()
        p.sent(fix(), t0)
        assertFalse(p.shouldSend(fix(10.0), t0 + 60_000))
        assertFalse(p.shouldSend(fix(10.0), t0 + 599_000))
        assertTrue(p.shouldSend(fix(10.0), t0 + 600_000))
    }

    @Test fun `a jump smaller than the fix's own error is not a move`() {
        val p = PositionPolicy()
        p.sent(fix(), t0)
        assertFalse(p.shouldSend(fix(60.0, acc = 150.0), t0 + 60_000))
        assertTrue(p.shouldSend(fix(200.0, acc = 150.0), t0 + 60_000))
    }

    @Test fun `never twice in 5 s, even after a failure`() {
        val p = PositionPolicy()
        p.attempted(t0)
        assertFalse(p.shouldSend(fix(), t0 + 4_999))
        assertTrue(p.shouldSend(fix(), t0 + 5_000))
        // Failed: nothing counted as sent, so it is tried again after the floor.
        p.attempted(t0 + 5_000)
        assertFalse(p.shouldSend(fix(), t0 + 9_000))
        assertTrue(p.shouldSend(fix(), t0 + 10_000))
    }

    @Test fun `the better of GPS and network`() {
        val gps = fix(acc = 8.0)
        assertTrue(PositionPolicy.better(null, gps))
        // A coarse network fix does not replace a fresh GPS one…
        assertFalse(PositionPolicy.better(gps, fix(acc = 900.0, at = t0 + 5_000)))
        // …but does once the GPS one is a minute old.
        assertTrue(PositionPolicy.better(gps, fix(acc = 900.0, at = t0 + 61_000)))
        // Newer and as precise: taken. Older: never.
        assertTrue(PositionPolicy.better(gps, fix(acc = 12.0, at = t0 + 1_000)))
        assertFalse(PositionPolicy.better(gps, fix(acc = 3.0, at = t0 - 1_000)))
    }
}

class RelayPolicyTest {
    private val now = 1_800_000_000_000L
    private val r = RelayPolicy()
    private fun fix(at: Long) = Fix(45.0, 5.0, 10.0, null, null, null, at)

    @Test fun `a relayed position is taken while it is less than 15 s old`() {
        assertTrue(r.accept(fix(now - 14_000), now, lastOwnFixAt = null))
        assertFalse(r.accept(fix(now - 16_000), now, lastOwnFixAt = null))
        // A slightly early clock is forgiven; far in the future is not.
        assertTrue(r.accept(fix(now + 3_000), now, lastOwnFixAt = null))
        assertFalse(r.accept(fix(now + 20_000), now, lastOwnFixAt = null))
    }

    @Test fun `the car's own GPS keeps the hand while it gave a fix in the last 10 s`() {
        assertFalse(r.accept(fix(now - 1_000), now, lastOwnFixAt = now - 9_000))
        assertTrue(r.accept(fix(now - 1_000), now, lastOwnFixAt = now - 11_000))
        assertTrue(r.ownGpsFresh(now - 9_000, now))
        assertFalse(r.ownGpsFresh(null, now))
    }

    @Test fun `the test provider is let go after 30 s without a position, or when the car's GPS comes back`() {
        assertFalse(r.release(now, lastRelayedAt = now - 29_000, lastOwnFixAt = null))
        assertTrue(r.release(now, lastRelayedAt = now - 31_000, lastOwnFixAt = null))
        assertTrue(r.release(now, lastRelayedAt = null, lastOwnFixAt = null))
        assertTrue(r.release(now, lastRelayedAt = now - 1_000, lastOwnFixAt = now - 2_000))
    }
}

class DeviceStateTest {
    private val t0 = 1_800_000_000_000L

    @Test fun `the body of POST etat`() {
        val o = Json.parseToJsonElement(DeviceStateWire.body(DeviceState(72, true, true))!!.decodeToString()) as JsonObject
        assertEquals("72", o["battery"]!!.jsonPrimitive.content)
        assertEquals("true", o["charging"]!!.jsonPrimitive.content)
        assertEquals("on", o["screen"]!!.jsonPrimitive.content)
        val off = Json.parseToJsonElement(DeviceStateWire.body(DeviceState(null, null, false))!!.decodeToString()) as JsonObject
        assertEquals(setOf("screen"), off.keys)
        assertEquals("off", off["screen"]!!.jsonPrimitive.content)
        // A battery out of bounds is left out; nothing known, nothing sent.
        val odd = Json.parseToJsonElement(DeviceStateWire.body(DeviceState(140, false, null))!!.decodeToString()) as JsonObject
        assertEquals(setOf("charging"), odd.keys)
        assertNull(DeviceStateWire.body(DeviceState(-1, null, null)))
    }

    @Test fun `a notable change goes at once, small ones at most every 5 min`() {
        val p = StatePolicy()
        assertTrue(p.shouldSend(DeviceState(80, false, true), t0))
        p.sent(DeviceState(80, false, true), t0)
        // Same: nothing, even after 5 min.
        assertFalse(p.shouldSend(DeviceState(80, false, true), t0 + 600_000))
        // One per cent: waits for the 5 minutes.
        assertFalse(p.shouldSend(DeviceState(79, false, true), t0 + 60_000))
        assertTrue(p.shouldSend(DeviceState(79, false, true), t0 + 300_000))
        // Plugged in, screen off, five per cent, low battery: at once (after 5 s).
        assertTrue(p.shouldSend(DeviceState(80, true, true), t0 + 6_000))
        assertTrue(p.shouldSend(DeviceState(80, false, false), t0 + 6_000))
        assertTrue(p.shouldSend(DeviceState(75, false, true), t0 + 6_000))
        assertFalse(p.shouldSend(DeviceState(80, true, true), t0 + 4_000))
    }

    @Test fun `crossing into a low battery is notable`() {
        val p = StatePolicy()
        p.sent(DeviceState(17, false, true), t0)
        assertTrue(p.shouldSend(DeviceState(15, false, true), t0 + 10_000))
    }
}

class PositionSiteTest {
    private class Recorder(private vararg val statuses: Int) : Transport {
        val sent = mutableListOf<Pair<String, String>>()
        val bodies = mutableListOf<String>()
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            sent += method to url
            bodies += body?.decodeToString() ?: ""
            require(headers["X-Igor-Signature"]!!.isNotBlank())
            return Answer(statuses[sent.size - 1], "{}")
        }
    }
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `a position is posted signed, and refusals are told apart`() = runTest {
        val t = Recorder(200, 403, 429, 500)
        val c = client(t)
        val f = Fix(45.0, 5.0, 10.0, null, null, null, 1_000_000L)
        assertEquals(Delivery.Done, c.sendPosition(f))
        assertEquals("POST" to "https://igor.example/site/app/position", t.sent[0])
        assertEquals(PositionWire.body(f)!!.decodeToString(), t.bodies[0])
        assertEquals(Delivery.NotAllowed, c.sendPosition(f))
        assertEquals(Delivery.TooSoon, c.sendPosition(f))
        assertTrue(c.sendPosition(f) is Delivery.Failed)
        // A fix that cannot be sent never reaches the site.
        assertTrue(c.sendPosition(f.copy(lat = 100.0)) is Delivery.Failed)
        assertEquals(4, t.sent.size)
    }

    @Test fun `the device's state is posted signed`() = runTest {
        val t = Recorder(200)
        assertEquals(Delivery.Done, client(t).sendState(DeviceState(50, false, true)))
        assertEquals("POST" to "https://igor.example/site/app/etat", t.sent[0])
        assertEquals("""{"battery":50,"charging":false,"screen":"on"}""", t.bodies[0])
    }

    @Test fun `in the car with its radio on, the position leaves often enough to drive by`() {
        val p = PositionPolicy()
        val la = Fix(lat = 45.0, lon = 3.0, accuracy = 5.0, speed = null, bearing = null, altitude = null, at = 0)
        p.sent(la, 0)
        val loin = la.copy(lat = 45.001)
        assertFalse(p.shouldSend(loin, 7_000))
        assertFalse(p.shouldSend(loin, 5_500, enVoiture = true))
        assertTrue(p.shouldSend(loin, 6_000, enVoiture = true))
        // Arrêté au feu : redite avant que l'autoradio la croie perdue (30 s).
        assertFalse(p.shouldSend(la, 15_000, enVoiture = true))
        assertTrue(p.shouldSend(la, 20_000, enVoiture = true))
        assertFalse(p.shouldSend(la, 20_000))
    }
}
