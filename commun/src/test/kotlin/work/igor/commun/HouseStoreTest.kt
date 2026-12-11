package work.igor.commun

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun st(id: String, state: String) = EntityState(id, state, JsonObject(emptyMap()))
private val on: (EntityState) -> EntityState = { it.copy(state = "on") }

@OptIn(ExperimentalCoroutinesApi::class)
class HouseStoreTest {
    @Test fun `the aimed state shows at once, the real one replaces it`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        val answer = CompletableDeferred<Outcome>()
        val job = async { store.command("light.a", on) { answer.await() } }
        runCurrent()
        assertEquals("on", store.states.value["light.a"]!!.state)
        assertTrue(store.pending.value.contains("light.a"))
        answer.complete(Outcome.Done)
        assertEquals(Outcome.Done, job.await())
        // Still the aimed state until the house says.
        assertEquals("on", store.states.value["light.a"]!!.state)
        store.apply(Event.State(st("light.a", "on")))
        assertEquals("on", store.states.value["light.a"]!!.state)
        assertTrue(store.pending.value.isEmpty())
    }

    @Test fun `refused, the tile goes back to the real state and says why`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        val said = mutableListOf<String>()
        backgroundScope.launch { store.notices.collect { said += it } }
        runCurrent()
        val r = store.command("light.a", on) { Outcome.Failed("Ce téléphone n'a pas le droit de le faire.") }
        runCurrent()
        assertTrue(r is Outcome.Failed)
        assertEquals("off", store.states.value["light.a"]!!.state)
        assertTrue(store.pending.value.isEmpty())
        assertEquals(listOf("Ce téléphone n'a pas le droit de le faire."), said)
    }

    @Test fun `a command that throws is a refusal too`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        val r = store.command("light.a", on) { throw SiteException(502, "Home Assistant ne répond pas.") }
        assertEquals(Outcome.Failed("Home Assistant ne répond pas."), r)
        assertEquals("off", store.states.value["light.a"]!!.state)
    }

    @Test fun `the stream that says otherwise wins`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        store.command("light.a", on) { Outcome.Done }
        store.apply(Event.State(st("light.a", "unavailable")))
        assertEquals("unavailable", store.states.value["light.a"]!!.state)
        assertTrue(store.pending.value.isEmpty())
    }

    // Twenty seconds, counted once the house took the command (a cloud fan is read every 15 s: TabletButtonsTest).
    @Test fun `without news after twenty seconds, back to the real state, said`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        val said = mutableListOf<String>()
        backgroundScope.launch { store.notices.collect { said += it } }
        store.command("light.a", on) { Outcome.Done }
        advanceTimeBy(19_900); runCurrent()
        assertEquals("on", store.states.value["light.a"]!!.state)
        advanceTimeBy(200); runCurrent()
        assertEquals("off", store.states.value["light.a"]!!.state)
        assertEquals(listOf("Pas de nouvelles de la maison : l'état affiché est le dernier connu."), said)
    }

    @Test fun `a second touch replaces the first aim, the first timer does not undo it`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        store.command("light.a", on) { Outcome.Done }
        advanceTimeBy(3_000)
        store.command("light.a", { it.copy(state = "off") }) { Outcome.Done }
        advanceTimeBy(1_500); runCurrent()
        // The first timer is gone: the second aim still shows.
        assertEquals("off", store.states.value["light.a"]!!.state)
        assertTrue(store.pending.value.contains("light.a"))
    }

    @Test fun `a full reading replaces everything and ends the aims`() = runTest {
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off"), st("light.b", "on")))
        store.command("light.a", on) { Outcome.Done }
        store.replaceAll(listOf(st("light.a", "off")))
        assertEquals(mapOf("light.a" to st("light.a", "off")), store.states.value)
        assertTrue(store.pending.value.isEmpty())
    }

    @Test fun `an unknown entity is never commanded`() = runTest {
        val store = HouseStore(backgroundScope)
        var sent = false
        val r = store.command("light.z", on) { sent = true; Outcome.Done }
        assertTrue(r is Outcome.Failed)
        assertTrue(!sent)
    }
}

/** A site for the follow loop: each reading and each stream are scripted. */
private class FakeHouse {
    var reads = 0
    var opens = 0
    val readings = ArrayDeque<Result<List<EntityState>>>()
    val streams = ArrayDeque<Flow<Event>>()
    val source = object : HouseSource {
        override suspend fun states(): List<EntityState> { reads++; return readings.removeFirst().getOrThrow() }
        override fun events(): Flow<Event> { opens++; return streams.removeFirst() }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FollowTest {
    @Test fun `reads, opens the stream, applies what comes, and says it is live`() = runTest {
        val house = FakeHouse()
        val live = MutableSharedFlow<Event>()
        house.readings += Result.success(listOf(st("light.a", "off")))
        house.streams += flow { emit(Event.Opened); live.collect { emit(it) } }
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(house.source, store) }
        runCurrent()
        assertEquals(Freshness.Live, store.freshness.value)
        live.emit(Event.State(st("light.a", "on")))
        runCurrent()
        assertEquals("on", store.states.value["light.a"]!!.state)
    }

    @Test fun `a reload asks for everything again, the stream stays open`() = runTest {
        val house = FakeHouse()
        house.readings += Result.success(listOf(st("light.a", "off")))
        house.readings += Result.success(listOf(st("light.a", "on")))
        val live = MutableSharedFlow<Event>()
        house.streams += flow { emit(Event.Opened); live.collect { emit(it) } }
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(house.source, store) }
        runCurrent()
        live.emit(Event.Reload)
        runCurrent()
        assertEquals(2, house.reads)
        assertEquals(1, house.opens)
        assertEquals("on", store.states.value["light.a"]!!.state)
    }

    @Test fun `the stream falls, said at once, read every 30 s meanwhile, then opened again`() = runTest {
        val house = FakeHouse()
        house.readings += Result.success(listOf(st("light.a", "off")))
        house.streams += flow { emit(Event.Opened); throw java.io.IOException("tunnel") }
        house.readings += Result.success(listOf(st("light.a", "on")))
        house.streams += flow { throw SiteException(502, "x") }
        house.readings += Result.success(listOf(st("light.a", "off")))
        house.streams += flow { emit(Event.Opened); kotlinx.coroutines.awaitCancellation() }
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(house.source, store, readEveryMs = 30_000) }
        runCurrent()
        assertEquals(Freshness.Reading, store.freshness.value)
        assertEquals(1, house.reads)
        advanceTimeBy(30_001); runCurrent()
        assertEquals(2, house.reads)
        assertEquals("on", store.states.value["light.a"]!!.state)
        assertEquals(Freshness.Reading, store.freshness.value)
        advanceTimeBy(30_001); runCurrent()
        assertEquals(3, house.reads)
        assertEquals(Freshness.Live, store.freshness.value)
    }

    @Test fun `nothing answers, the screen says the states are old`() = runTest {
        val house = FakeHouse()
        repeat(5) { house.readings += Result.failure(SiteException(0, "réseau")) }
        val store = HouseStore(backgroundScope)
        store.replaceAll(listOf(st("light.a", "off")))
        backgroundScope.launch { follow(house.source, store, readEveryMs = 30_000) }
        runCurrent()
        assertEquals(Freshness.Lost, store.freshness.value)
        assertEquals("off", store.states.value["light.a"]!!.state)
        assertEquals(0, house.opens)
    }

    @Test fun `a device removed stops following and says so`() = runTest {
        val house = FakeHouse()
        house.readings += Result.failure(SiteException(401, "Ce téléphone n'est pas (ou plus) reconnu par le site."))
        val store = HouseStore(backgroundScope)
        follow(house.source, store)
        assertEquals(Freshness.Refused, store.freshness.value)
    }
}

/** Ce que le suivi dit à l'état maison (application sans la maison) : chaque lecture réussie, chaque panne. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowRappelsTest {
    @Test fun `chaque lecture reussie et chaque panne sont dites`() = runTest {
        val house = FakeHouse()
        house.readings += Result.failure(java.io.IOException("tunnel"))
        house.readings += Result.success(listOf(st("light.a", "off")))
        house.streams += flow { throw SiteException(502, "x") }
        house.readings += Result.success(listOf(st("light.a", "on")))
        house.streams += flow { emit(Event.Opened); kotlinx.coroutines.awaitCancellation() }
        val lus = mutableListOf<String>()
        val store = HouseStore(backgroundScope)
        backgroundScope.launch { follow(house.source, store, readEveryMs = 30_000, onLu = { lus += "lu" }, onErreur = { lus += it.javaClass.simpleName }) }
        runCurrent()
        assertEquals(listOf("IOException"), lus)
        advanceTimeBy(30_001); runCurrent()
        assertEquals(listOf("IOException", "lu", "SiteException"), lus)
        advanceTimeBy(30_001); runCurrent()
        // Le flux ouvert compte aussi comme une réponse de la maison.
        assertEquals(listOf("IOException", "lu", "SiteException", "lu", "lu"), lus)
    }
}
