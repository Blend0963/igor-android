package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How fresh the states shown are: the screen says it whenever they are not live. */
enum class Freshness {
    /** The stream is open: every change shows as it happens. */
    Live,
    /** No stream: the states are read again every 30 s. */
    Reading,
    /** Nothing answers: the states shown are the last known. */
    Lost,
    /** The site no longer knows this device: pairing again is the only way. */
    Refused,
}

/** Where the states come from (the site's client; a script in tests). */
interface HouseSource {
    suspend fun states(): List<EntityState>
    fun events(): Flow<Event>
}

/**
 * The house as the screen shows it: the real states, with, for an entity just
 * touched, the state aimed at until the house says (the stream, a reading) or
 * four seconds pass. A command refused puts the real state back and says why.
 */
class HouseStore(private val scope: CoroutineScope, private val timeoutMs: Long = 4_000) {
    private class Aim(val state: EntityState, val token: Long, var timer: Job? = null)

    private val lock = Any()
    private var real: Map<String, EntityState> = emptyMap()
    private val aims = mutableMapOf<String, Aim>()
    private var tokens = 0L

    private val _states = MutableStateFlow<Map<String, EntityState>>(emptyMap())
    val states: StateFlow<Map<String, EntityState>> = _states.asStateFlow()
    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    /** The entities showing an aimed state, not yet the house's word. */
    val pending: StateFlow<Set<String>> = _pending.asStateFlow()
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Short sentences for the person (a refusal, a house that does not answer). */
    val notices: SharedFlow<String> = _notices.asSharedFlow()
    internal val _freshness = MutableStateFlow(Freshness.Reading)
    val freshness: StateFlow<Freshness> = _freshness.asStateFlow()

    fun replaceAll(list: List<EntityState>) = synchronized(lock) {
        real = list.associateBy { it.entityId }
        aims.values.forEach { it.timer?.cancel() }
        aims.clear()
        publish()
    }

    fun apply(event: Event) {
        if (event !is Event.State) return
        synchronized(lock) {
            real = real + (event.state.entityId to event.state)
            aims.remove(event.state.entityId)?.timer?.cancel()
            publish()
        }
    }

    /**
     * Shows `aim(current)` at once, then sends. Refused (or failed), the real
     * state comes back and the reason is said.
     */
    suspend fun command(entityId: String, aim: (EntityState) -> EntityState, send: suspend () -> Outcome): Outcome {
        val token: Long
        synchronized(lock) {
            val current = real[entityId] ?: return Outcome.Failed("Cet appareil n'est pas connu de cet écran.")
            token = ++tokens
            aims.remove(entityId)?.timer?.cancel()
            val a = Aim(aim(current), token)
            aims[entityId] = a
            a.timer = scope.launch {
                delay(timeoutMs)
                if (drop(entityId, token)) _notices.tryEmit("Pas de nouvelles de la maison : l'état affiché est le dernier connu.")
            }
            publish()
        }
        val outcome = try {
            send()
        } catch (e: CancellationException) {
            drop(entityId, token)
            throw e
        } catch (e: Exception) {
            Outcome.Failed(e.message ?: "La commande n'est pas passée.")
        }
        // Said even when a reading already put the real state back meanwhile.
        if (outcome is Outcome.Failed) { drop(entityId, token); _notices.tryEmit(outcome.reason) }
        return outcome
    }

    /** Ends this aim if it is still the one shown. */
    private fun drop(entityId: String, token: Long): Boolean = synchronized(lock) {
        val a = aims[entityId]
        if (a == null || a.token != token) return false
        aims.remove(entityId)
        a.timer?.cancel()
        publish()
        true
    }

    private fun publish() {
        _states.value = if (aims.isEmpty()) real else real + aims.mapValues { it.value.state }
        _pending.value = aims.keys.toSet()
    }
}

/**
 * Keeps the store true to the house while the screen is shown: one reading,
 * then the stream of changes; when the stream falls (tunnel, sleep), a reading
 * every `readEveryMs` and a new stream. Returns only when the site refuses the
 * device (or the caller stops it).
 */
suspend fun follow(source: HouseSource, store: HouseStore, readEveryMs: Long = 30_000) {
    try {
        following(source, store, readEveryMs)
    } finally {
        // Stopped (the screen left): what is shown is no longer live, until the stream opens again.
        if (store._freshness.value == Freshness.Live) store._freshness.value = Freshness.Reading
    }
}

/** Removed or not given a role: the only refusals that end the following. A restart (503), a replayed request, are not. */
private fun refused(e: Throwable) = e is SiteException && (e.status == 403 || (e.status == 401 && e.error != "replayed" && e.error != "clock"))

private suspend fun following(source: HouseSource, store: HouseStore, readEveryMs: Long) {
    while (true) {
        try {
            store.replaceAll(source.states())
            // Read, the stream not open yet: not live.
            store._freshness.value = Freshness.Reading
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (refused(e)) { store._freshness.value = Freshness.Refused; return }
            store._freshness.value = Freshness.Lost
            delay(readEveryMs)
            continue
        }
        try {
            source.events().collect { e ->
                when (e) {
                    Event.Opened -> store._freshness.value = Freshness.Live
                    Event.Reload -> store.replaceAll(source.states())
                    is Event.State -> store.apply(e)
                    // The permanent connection's own events: not the screen's business.
                    else -> {}
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (refused(e)) { store._freshness.value = Freshness.Refused; return }
        }
        store._freshness.value = Freshness.Reading
        delay(readEveryMs)
    }
}
