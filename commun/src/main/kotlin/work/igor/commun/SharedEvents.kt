package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/*
 * One stream of changes per device (/site/app/evenements), shared by
 * whoever reads it in the process: the screen (HouseStore's follow) and the
 * permanent connection (DeviceLink). The site keeps three streams per device
 * at most and answers 429 beyond; two streams of one application, plus a dead
 * one not yet let go, were enough to be refused (« Pas en direct »).
 *
 * Only the life of the stream is here (when it opens, when it is let go, how
 * long before opening it again); what its events say stays in EventStream.kt
 * and Link.kt.
 */

/**
 * When the stream may be opened again: 1 s after a fall, doubled each time,
 * a minute at most; a minute at least after « too many streams » (429), up to
 * five. A stream that held [stableMs] starts the waits again from 1 s.
 */
class StreamGate(
    private val firstMs: Long = 1_000,
    private val maxMs: Long = 60_000,
    private val busyMs: Long = 60_000,
    private val busyMaxMs: Long = 300_000,
    private val stableMs: Long = 30_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var nextMs = firstMs
    private var notBefore = 0L
    private var openedAt: Long? = null
    private var busyUntil = 0L

    /** The network is surely back: no more waiting, but what « too many streams » asked for. */
    @Synchronized fun reset() { nextMs = firstMs; notBefore = busyUntil }

    @Synchronized fun waitMs(): Long = (notBefore - clock()).coerceAtLeast(0)

    @Synchronized fun opened() { openedAt = clock() }

    /** The stream ended ([error] null: closed by the site, or let go). */
    @Synchronized fun ended(error: Throwable?) {
        val o = openedAt
        openedAt = null
        if (o != null && clock() - o >= stableMs) nextMs = firstMs
        val busy = error is SiteException && error.status == 429
        val wait = if (busy) maxOf(nextMs, busyMs) else nextMs.coerceAtMost(maxMs)
        nextMs = (wait * 2).coerceAtMost(if (busy) busyMaxMs else maxMs)
        notBefore = clock() + wait
        if (busy) busyUntil = notBefore
    }
}

/**
 * The shared stream. [events] reads like [SiteClient.events]: [Event.Opened]
 * (at once if the stream is already open), the events, then the end when the
 * stream ends (with its error, a refusal included) — the reader then waits and
 * reads again as before. The stream opens with the first reader, is let go
 * (HTTP closed) with the last one, and is never opened twice at once nor in a
 * burst ([StreamGate]).
 */
class SharedEvents(
    private val scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
    private val gate: StreamGate = StreamGate(clock = clock),
    private val open: () -> Flow<Event>,
) {
    private class Upstream {
        lateinit var job: Job
        val readers = mutableListOf<Channel<Event>>()
        var opened = false
    }

    private val lock = Any()
    private var current: Upstream? = null
    /** The stream before: closed before another opens. */
    private var last: Job? = null
    private var closed = false

    fun events(): Flow<Event> = flow {
        val ch = Channel<Event>(BUFFER)
        val up = join(ch) ?: return@flow
        try {
            for (e in ch) emit(e)
        } finally {
            leave(up, ch)
        }
    }

    /** Lets the stream go and ends every reader (the device forgotten). */
    fun close() {
        val up = synchronized(lock) {
            closed = true
            current.also { current = null }
        } ?: return
        up.job.cancel()
    }

    /**
     * The way to the site is back (the tunnel up again): the stream, perhaps dead without a word, is let go and its
     * readers end; the next one opens without the long wait.
     */
    fun relance() {
        gate.reset()
        val up = synchronized(lock) { current.also { current = null } } ?: return
        up.job.cancel()
        // A job cancelled before it began never reaches its own end: its readers are ended here.
        endReaders(up, null)
    }

    private fun join(ch: Channel<Event>): Upstream? {
        var fresh = false
        val up = synchronized(lock) {
            if (closed) return null
            val u = current ?: Upstream().also { u ->
                val before = last
                u.job = scope.launch(start = CoroutineStart.LAZY) { run(u, before) }
                last = u.job
                current = u
                fresh = true
            }
            u.readers += ch
            if (u.opened) ch.trySend(Event.Opened)
            u
        }
        // Started once the reader is in: nothing it should read is sent before.
        if (fresh) up.job.start()
        return up
    }

    private fun leave(up: Upstream, ch: Channel<Event>) {
        val stop = synchronized(lock) {
            up.readers.remove(ch)
            if (up.readers.isEmpty() && current === up) { current = null; true } else false
        }
        if (stop) up.job.cancel()
    }

    private suspend fun run(up: Upstream, before: Job?) {
        var tried = false
        var error: Throwable? = null
        try {
            // The stream before is closed first (its HTTP connection let go): never two at once.
            before?.join()
            delay(gate.waitMs())
            tried = true
            open().collect { e ->
                synchronized(lock) {
                    if (e == Event.Opened) { up.opened = true; gate.opened() }
                    up.readers.toList().forEach { r ->
                        // A reader far behind (a screen asleep) is ended; it reads everything again and joins anew.
                        if (!r.trySend(e).isSuccess) { up.readers.remove(r); r.close(IOException("Lecteur du flux en retard.")) }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        } finally {
            synchronized(lock) {
                if (tried) gate.ended(error)
                if (current === up) current = null
            }
            endReaders(up, error)
        }
    }

    private fun endReaders(up: Upstream, error: Throwable?) = synchronized(lock) { up.readers.forEach { it.close(error) }; up.readers.clear() }

    private companion object {
        const val BUFFER = 1_024
    }
}

/**
 * Ends with an [IOException] when nothing at all comes for [ms] (the site
 * speaks every 25 s, comments included): a stream dead without a word (a
 * network gone, a phone asleep) is let go instead of being kept forever.
 */
internal fun <T> Flow<T>.idleLimit(ms: Long): Flow<T> = channelFlow {
    val lines = Channel<T>(Channel.RENDEZVOUS)
    val reader = launch {
        try { this@idleLimit.collect { lines.send(it) }; lines.close() } catch (e: CancellationException) { throw e } catch (e: Exception) { lines.close(e) }
    }
    while (true) {
        val r = withTimeoutOrNull(ms) { lines.receiveCatching() }
        if (r == null) { reader.cancel(); throw IOException("Flux muet : considéré comme coupé.") }
        if (r.isClosed) { r.exceptionOrNull()?.let { throw it }; break }
        send(r.getOrThrow())
    }
}
