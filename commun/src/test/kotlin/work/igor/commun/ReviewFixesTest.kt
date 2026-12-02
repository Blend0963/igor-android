package work.igor.commun

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

class NeverTheLockTest {
    @Test fun `a tile's own service never unlocks, never arms, never goes through homeassistant`() {
        assertEquals(Tap.Options, tapOf(TileSpec("lock.porte", null, null, service = "lock.unlock"), s("lock.porte", "locked")))
        assertEquals(Tap.Options, tapOf(TileSpec("alarm_control_panel.a", null, null, service = "alarm_control_panel.alarm_arm_home"), s("alarm_control_panel.a", "disarmed")))
        assertEquals(Tap.Options, tapOf(TileSpec("light.a", null, null, service = "lock.open"), s("light.a", "on")))
        assertEquals(Tap.Options, tapOf(TileSpec("light.a", null, null, service = "homeassistant.toggle"), s("light.a", "on")))
    }

    @Test fun `a button that would unlock or arm is sent to the site, not called`() {
        val b = Board.of(RawBoard("T", (Json.parseToJsonElement("""[{"path":"a","cards":[{"type":"custom:igor-buttons-card","buttons":[
            {"name":"Porte","service":"lock.unlock","target":{"entity_id":"lock.porte"}},
            {"name":"Armer","service":"alarm_control_panel.alarm_arm_away","target":{"entity_id":"alarm_control_panel.a"}},
            {"name":"Tout","service":"homeassistant.turn_off","target":{"entity_id":"lock.porte"}},
            {"name":"Café","service":"script.turn_on","target":{"entity_id":"script.cafe"}}
        ]}]}]""") as JsonArray).toList(), emptyMap()))
        val actions = (b.views[0].columns[0][0] as Card.Buttons).buttons.map { it.action }
        assertEquals(listOf(ButtonAction.Elsewhere, ButtonAction.Elsewhere, ButtonAction.Elsewhere), actions.take(3))
        assertTrue(actions[3] is ButtonAction.Service)
    }
}

class NotANumberTest {
    @Test fun `a NaN or infinite attribute is no number, never a crash`() {
        val st = s("light.a", "on", """{"brightness":"NaN","color_temp_kelvin":"Infinity","supported_color_modes":["color_temp"]}""")
        tileLook(TileSpec("light.a", null, null), st)
        optionsFor(st)
        tileLook(TileSpec("fan.a", null, null), s("fan.a", "on", """{"percentage":"NaN"}"""))
        optionsFor(s("fan.a", "on", """{"percentage":"NaN","percentage_step":"NaN"}"""))
        tileLook(TileSpec("climate.a", null, null), s("climate.a", "heat", """{"temperature":"NaN"}"""))
        optionsFor(s("climate.a", "heat", """{"temperature":"NaN","min_temp":"NaN","target_temp_step":"NaN"}"""))
        optionsFor(s("media_player.a", "on", """{"volume_level":"NaN"}"""))
        tileLook(TileSpec("vacuum.a", null, null), s("vacuum.a", "docked", """{"battery_level":"NaN"}"""))
        tileLook(TileSpec("light.a", null, null), s("light.a", "on", """{"hs_color":["NaN",100],"rgb_color":["NaN",1,2]}"""))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FollowReviewTest {
    private class Src(val readings: ArrayDeque<Result<List<EntityState>>>, val streams: ArrayDeque<Flow<Event>>) : HouseSource {
        override suspend fun states() = readings.removeFirst().getOrThrow()
        override fun events() = streams.removeFirst()
    }

    @Test fun `a site just restarted is not a removal, it is read again`() = runTest {
        val src = Src(ArrayDeque(listOf(Result.failure(SiteException(503, "Le site vient de redémarrer : réessayez dans deux minutes.")))), ArrayDeque())
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(src, store) }
        runCurrent()
        assertEquals(Freshness.Lost, store.freshness.value)
    }

    @Test fun `a replayed refusal is not a removal`() = runTest {
        val src = Src(ArrayDeque(listOf(Result.failure(SiteException(401, "x", "replayed")))), ArrayDeque())
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(src, store) }
        runCurrent()
        assertEquals(Freshness.Lost, store.freshness.value)
    }

    @Test fun `left then back, never live until the stream opens again`() = runTest {
        val src = Src(
            ArrayDeque(listOf(Result.success(listOf(s("light.a", "off"))), Result.success(listOf(s("light.a", "on"))))),
            ArrayDeque(listOf(flow { emit(Event.Opened); awaitCancellation() }, flow<Event> { awaitCancellation() })),
        )
        val store = HouseStore(backgroundScope)
        val job = backgroundScope.launch { follow(src, store) }
        runCurrent()
        assertEquals(Freshness.Live, store.freshness.value)
        job.cancel(); runCurrent()
        assertEquals(Freshness.Reading, store.freshness.value)
        backgroundScope.launch { follow(src, store) }
        runCurrent()
        // Read again, the stream not yet open: not live.
        assertEquals(Freshness.Reading, store.freshness.value)
    }

    @Test fun `a refusal is said even when a reading came in between`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(s("light.a", "off")))
        val said = mutableListOf<String>()
        backgroundScope.launch { store.notices.collect { said += it } }
        runCurrent()
        store.command("light.a", { it.copy(state = "on") }) {
            store.replaceAll(listOf(s("light.a", "off")))
            Outcome.Failed("Refusé.")
        }
        runCurrent()
        assertEquals(listOf("Refusé."), said)
    }
}

class SmallFixesTest {
    @Test fun `a tablet with no readable view lands nowhere`() {
        assertNull(Landing.of(Me("x", "T", "r", false, false, false, views = emptyList(), dashboards = listOf("igor-admin"))))
    }

    @Test fun `the stream's answer is closed when the collector stops before reading`() = runTest {
        var closed = false
        val t = object : StreamTransport {
            override suspend fun open(url: String, headers: Map<String, String>) = StreamAnswer(200, "", flow { awaitCancellation() }) { closed = true }
        }
        val keys = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val c = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public),
            object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = error("no") },
            "0123456789abcdef01234567", stream = t)
        c.events().first()
        assertTrue(closed)
    }

    @Test fun `the talk is forgotten with the phone`() = runTest {
        val t = Talk(ask = { Reply("ok", emptyList()) }, transcribe = { _, _ -> "" })
        t.say("bonsoir")
        t.clear()
        assertTrue(t.lines.value.isEmpty())
    }
}
