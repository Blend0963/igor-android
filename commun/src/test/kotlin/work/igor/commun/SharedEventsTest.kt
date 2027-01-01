package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** A site's stream, played by the test: each open is counted, each close too. */
private class FakeUpstream {
    var opens = 0
    var closes = 0
    /** What each next open does (by default: open, then stay open until let go). */
    val scripts = ArrayDeque<suspend kotlinx.coroutines.flow.FlowCollector<Event>.() -> Unit>()
    /** Events pushed by the test into the stream that is open now. */
    var live = Channel<Event>(Channel.UNLIMITED)

    fun open(): Flow<Event> = flow {
        opens++
        try {
            val script = scripts.removeFirstOrNull()
            if (script != null) script() else {
                live = Channel(Channel.UNLIMITED)
                emit(Event.Opened)
                live.consumeAsFlow().collect { emit(it) }
            }
        } finally {
            closes++
        }
    }
}

private fun st(id: String, state: String) = Event.State(EntityState(id, state, JsonObject(emptyMap())))

@OptIn(ExperimentalCoroutinesApi::class)
class SharedEventsTest {
    /** Reads again and again, as the screen and the permanent connection do (their own waits left out). */
    private suspend fun again(h: SharedEvents) {
        while (currentCoroutineContext().isActive) try { h.events().toList() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private fun TestScope.hub(up: FakeUpstream) = SharedEvents(backgroundScope, clock = { testScheduler.currentTime }) { up.open() }

    @Test fun `the screen and the permanent connection share ONE stream`() = runTest {
        val up = FakeUpstream()
        val h = hub(up)
        val a = mutableListOf<Event>()
        val b = mutableListOf<Event>()
        val ja = backgroundScope.launch { h.events().collect { a += it } }
        val jb = backgroundScope.launch { h.events().collect { b += it } }
        runCurrent()
        up.live.send(st("light.a", "on"))
        runCurrent()
        assertEquals(1, up.opens)
        assertEquals(listOf(Event.Opened, st("light.a", "on")), a)
        assertEquals(listOf(Event.Opened, st("light.a", "on")), b)
        ja.cancel(); jb.cancel()
    }

    @Test fun `one who joins a stream already open is told it is open`() = runTest {
        val up = FakeUpstream()
        val h = hub(up)
        backgroundScope.launch { h.events().collect {} }
        runCurrent()
        val late = mutableListOf<Event>()
        backgroundScope.launch { h.events().collect { late += it } }
        runCurrent()
        assertEquals(1, up.opens)
        assertEquals(listOf<Event>(Event.Opened), late)
    }

    @Test fun `the stream is let go when the last one leaves, kept while one stays`() = runTest {
        val up = FakeUpstream()
        val h = hub(up)
        val ja = backgroundScope.launch { h.events().collect {} }
        val jb = backgroundScope.launch { h.events().collect {} }
        runCurrent()
        ja.cancel(); runCurrent()
        assertEquals(0, up.closes)
        jb.cancel(); runCurrent()
        assertEquals(1, up.closes)
    }

    @Test fun `the end of the stream ends it for everyone, the refusal too`() = runTest {
        val up = FakeUpstream()
        up.scripts += { emit(Event.Opened); throw SiteException(401, "refusé", "refused") }
        val h = hub(up)
        val ends = mutableListOf<Throwable?>()
        val a = backgroundScope.launch { ends += runCatching { h.events().toList() }.exceptionOrNull() }
        val b = backgroundScope.launch { ends += runCatching { h.events().toList() }.exceptionOrNull() }
        runCurrent()
        assertTrue(a.isCompleted && b.isCompleted)
        assertEquals(listOf(401, 401), ends.map { (it as SiteException).status })
        assertEquals(1, up.opens)
        assertEquals(1, up.closes)
    }

    @Test fun `a stream that falls is opened again after a growing wait, never in a burst`() = runTest {
        val up = FakeUpstream()
        repeat(3) { up.scripts += { throw IOException("coupé") } }
        val h = hub(up)
        val j = backgroundScope.launch { again(h) }
        runCurrent()
        assertEquals(1, up.opens)
        advanceTimeBy(999); runCurrent()
        assertEquals("1 s after the first fall, not before", 1, up.opens)
        advanceTimeBy(1); runCurrent()
        assertEquals(2, up.opens)
        advanceTimeBy(1_999); runCurrent()
        assertEquals("then 2 s", 2, up.opens)
        advanceTimeBy(1); runCurrent()
        assertEquals(3, up.opens)
        j.cancel()
    }

    @Test fun `too many streams (429), a minute at least before trying again`() = runTest {
        val up = FakeUpstream()
        repeat(2) { up.scripts += { throw SiteException(429, "trop") } }
        val h = hub(up)
        val j = backgroundScope.launch { again(h) }
        runCurrent()
        assertEquals(1, up.opens)
        advanceTimeBy(59_999); runCurrent()
        assertEquals(1, up.opens)
        advanceTimeBy(1); runCurrent()
        assertEquals(2, up.opens)
        // Refused again: longer still.
        advanceTimeBy(60_000); runCurrent()
        assertEquals(2, up.opens)
        j.cancel()
    }

    @Test fun `after a stream that held, the wait starts again from a second`() = runTest {
        val up = FakeUpstream()
        up.scripts += { throw IOException("coupé") }
        up.scripts += { emit(Event.Opened); kotlinx.coroutines.delay(60_000); throw IOException("coupé après une minute") }
        val h = hub(up)
        val j = backgroundScope.launch { again(h) }
        runCurrent()
        advanceTimeBy(1_000); runCurrent()
        assertEquals(2, up.opens)
        advanceTimeBy(60_000); runCurrent()
        advanceTimeBy(1_000); runCurrent()
        assertEquals(3, up.opens)
        j.cancel()
    }

    @Test fun `the old stream is closed before a new one opens`() = runTest {
        val up = FakeUpstream()
        val h = hub(up)
        val j = backgroundScope.launch { h.events().collect {} }
        runCurrent()
        j.cancel()
        backgroundScope.launch { h.events().collect {} }
        runCurrent()
        advanceTimeBy(5_000); runCurrent()
        assertEquals(2, up.opens)
        assertEquals(1, up.closes)
    }

    @Test fun `closing the hub lets the stream go and ends every reader`() = runTest {
        val up = FakeUpstream()
        val h = hub(up)
        val j = backgroundScope.launch { runCatching { h.events().toList() } }
        runCurrent()
        h.close(); runCurrent()
        assertEquals(1, up.closes)
        assertTrue(j.isCompleted)
    }

    @Test fun `a stream silent too long counts as dead and is closed`() = runTest {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        var closed = 0
        val s = object : StreamTransport {
            override suspend fun open(url: String, headers: Map<String, String>) =
                StreamAnswer(200, "", flow { emit(": ouvert"); emit(""); awaitCancellation() }, close = { closed++ })
        }
        val c = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public),
            object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = error("no") },
            "0123456789abcdef01234567", clock = { 1_000_000L }, stream = s)
        val got = mutableListOf<Event>()
        var error: Throwable? = null
        val j = backgroundScope.launch { try { c.events().collect { got += it } } catch (e: Exception) { error = e } }
        runCurrent()
        advanceTimeBy(44_999); runCurrent()
        assertEquals(null, error)
        advanceTimeBy(2); runCurrent()
        assertTrue(error is IOException)
        assertEquals(listOf<Event>(Event.Opened), got)
        assertTrue(closed >= 1)
        assertTrue(j.isCompleted)
    }

    @Test fun `a stream that speaks (even comments) is not dead`() = runTest {
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val s = object : StreamTransport {
            override suspend fun open(url: String, headers: Map<String, String>) =
                StreamAnswer(200, "", flow { repeat(5) { emit(": "); emit(""); kotlinx.coroutines.delay(25_000) } }, close = {})
        }
        val c = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public),
            object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = error("no") },
            "0123456789abcdef01234567", clock = { 1_000_000L }, stream = s)
        assertEquals(listOf<Event>(Event.Opened), c.events().toList())
    }

    @Test fun `started over, a stream believed open is let go, and the next one opens without the long wait`() = runTest {
        val up = FakeUpstream()
        repeat(5) { up.scripts += { throw IOException("tunnel") } }
        val h = hub(up)
        backgroundScope.launch { again(h) }
        advanceTimeBy(15_500); runCurrent()
        assertEquals(5, up.opens)
        h.relance(); runCurrent()
        assertEquals(6, up.opens)
        // Ouvert, mais muet depuis la veille : relâché, puis rouvert une seconde après.
        h.relance(); advanceTimeBy(1_001); runCurrent()
        assertEquals(7, up.opens); assertEquals(6, up.closes)
    }

    @Test fun `too many streams, starting over does not shorten that wait`() = runTest {
        val up = FakeUpstream()
        up.scripts += { throw SiteException(429, "trop") }
        val h = hub(up)
        backgroundScope.launch { again(h) }
        runCurrent(); assertEquals(1, up.opens)
        h.relance(); advanceTimeBy(59_000); runCurrent()
        assertEquals(1, up.opens)
        advanceTimeBy(1_500); runCurrent()
        assertEquals(2, up.opens)
    }
}
