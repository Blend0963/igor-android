package work.igor.commun

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun e(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)

/**
 * Les boutons de la tablette (2 décembre au soir) : le projecteur « bloqué »,
 * le ventilateur en retard. Les appareils réels : un BenQ (benqprojector :
 * ni lecture ni pause, rien d'écrit avant la relève suivante) et un Dreo
 * (nuage, relevé toutes les 15 s).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TabletButtonsTest {
    // supported_features du BenQ : VOLUME_SET 4 | VOLUME_MUTE 8 | TURN_ON 128 | TURN_OFF 256 | VOLUME_STEP 1024 | SELECT_SOURCE 2048.
    private val benq = e("media_player.videoprojecteur", "on", """{"source":"hdmi2","source_list":["hdmi","hdmi2"],"supported_features":3468}""")

    @Test fun `the projector's switch on its sheet shows at once`() {
        val toggle = optionsFor(benq).first { it is Option.Toggle } as Option.Toggle
        assertEquals("media_player.turn_off", toggle.call.service)
        assertEquals("off", toggle.call.aim?.state)
        val off = optionsFor(benq.copy(state = "off")).first { it is Option.Toggle } as Option.Toggle
        assertEquals("media_player.turn_on", off.call.service)
        assertEquals("on", off.call.aim?.state)
    }

    @Test fun `a player without play nor pause is switched by a touch, not paused`() {
        val spec = TileSpec("media_player.videoprojecteur", "Projecteur", null)
        val tap = tapOf(spec, benq) as Tap.Call
        assertEquals("media_player.turn_off", tap.call.service)
        assertEquals("off", tap.call.aim?.state)
        assertEquals("media_player.turn_on", (tapOf(spec, benq.copy(state = "off")) as Tap.Call).call.service)
        // A speaker that plays and pauses keeps « lecture / pause ».
        val speaker = e("media_player.enceinte", "playing", """{"supported_features":16897}""")
        assertEquals("media_player.media_play_pause", (tapOf(TileSpec("media_player.enceinte", null, null), speaker) as Tap.Call).call.service)
        // Nothing said (an old Home Assistant): as before.
        assertEquals("media_player.media_play_pause", (tapOf(TileSpec("media_player.x", null, null), e("media_player.x", "on")) as Tap.Call).call.service)
    }

    @Test fun `the fan, slow to say it changed, keeps the aimed state while the house still says the old one`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(e("fan.circulateur_d_air", "off")))
        store.command("fan.circulateur_d_air", { it.copy(state = "on") }) { Outcome.Done }
        // The cloud's first relève after the command: still « off » (an attribute moved).
        advanceTimeBy(1_500); runCurrent()
        store.apply(Event.State(e("fan.circulateur_d_air", "off", """{"temperature":21}""")))
        assertEquals("on", store.states.value["fan.circulateur_d_air"]!!.state)
        assertTrue("fan.circulateur_d_air" in store.pending.value)
        // Fifteen seconds later, the next relève: « on ».
        advanceTimeBy(13_000); runCurrent()
        assertEquals("on", store.states.value["fan.circulateur_d_air"]!!.state)
        store.apply(Event.State(e("fan.circulateur_d_air", "on", """{"temperature":21,"percentage":40}""")))
        assertEquals("on", store.states.value["fan.circulateur_d_air"]!!.state)
        assertTrue(store.pending.value.isEmpty())
        // The new attributes are the house's.
        assertEquals("40", store.states.value["fan.circulateur_d_air"]!!.attributes["percentage"].toString())
    }

    @Test fun `a command still travelling is not undone after four seconds`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(e("fan.f", "off")))
        val answer = CompletableDeferred<Outcome>()
        val job = async { store.command("fan.f", { it.copy(state = "on") }) { answer.await() } }
        advanceTimeBy(6_000); runCurrent()
        assertEquals("on", store.states.value["fan.f"]!!.state)
        answer.complete(Outcome.Done)
        job.await()
        assertEquals("on", store.states.value["fan.f"]!!.state)
    }

    @Test fun `taken but never confirmed, the real state comes back after the longer wait, said`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(e("media_player.p", "on")))
        val said = mutableListOf<String>()
        backgroundScope.launch { store.notices.collect { said += it } }
        store.command("media_player.p", { it.copy(state = "off") }) { Outcome.Done }
        advanceTimeBy(19_000); runCurrent()
        assertEquals("off", store.states.value["media_player.p"]!!.state)
        advanceTimeBy(2_000); runCurrent()
        assertEquals("on", store.states.value["media_player.p"]!!.state)
        assertEquals(1, said.size)
    }

    @Test fun `a cover on its way, or a device gone, ends the aim at once`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(e("cover.v", "open"), e("media_player.p", "on")))
        store.command("cover.v", { it.copy(state = "closing") }) { Outcome.Done }
        store.apply(Event.State(e("cover.v", "closing")))
        assertTrue(store.pending.value.isEmpty())
        // The projector cooling down: unavailable for a while (benqprojector).
        store.command("media_player.p", { it.copy(state = "off") }) { Outcome.Done }
        store.apply(Event.State(e("media_player.p", "unavailable")))
        assertEquals("unavailable", store.states.value["media_player.p"]!!.state)
        assertTrue(store.pending.value.isEmpty())
    }

    @Test fun `an aim on attributes only still ends with the house's next word`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(e("light.a", "on", """{"brightness":100}""")))
        store.command("light.a", { it.copy(attributes = JsonObject(it.attributes + ("brightness" to kotlinx.serialization.json.JsonPrimitive(128)))) }) { Outcome.Done }
        store.apply(Event.State(e("light.a", "on", """{"brightness":127}""")))
        assertEquals("127", store.states.value["light.a"]!!.attributes["brightness"].toString())
        assertTrue(store.pending.value.isEmpty())
    }

    @Test fun `a touch on a speaker shows play or pause at once`() {
        val playing = tapOf(TileSpec("media_player.enceinte", null, null), e("media_player.enceinte", "playing")) as Tap.Call
        assertEquals("paused", playing.call.aim?.state)
        val paused = tapOf(TileSpec("media_player.enceinte", null, null), e("media_player.enceinte", "paused")) as Tap.Call
        assertEquals("playing", paused.call.aim?.state)
    }
}
