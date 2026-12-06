package work.igor.telephone

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import work.igor.commun.Board
import work.igor.commun.BoardRef
import work.igor.commun.Freshness
import work.igor.commun.HouseSource
import work.igor.commun.HouseStore
import work.igor.commun.Landing
import work.igor.commun.Me
import work.igor.commun.Outcome
import work.igor.commun.ServiceCall
import work.igor.commun.SiteClient
import work.igor.commun.SiteException
import work.igor.commun.Talk
import work.igor.commun.follow
import java.io.IOException

/**
 * The house as this application knows it, one for the whole process: the
 * screen, the panel and the widgets read the same states and send through the
 * same way. It follows the site only while a screen of Igor is shown.
 */
object House {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = HouseStore(scope)

    private val _me = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = _me.asStateFlow()
    private val _board = MutableStateFlow<Board?>(null)
    val board: StateFlow<Board?> = _board.asStateFlow()
    private val _landing = MutableStateFlow<Landing?>(null)
    val landing: StateFlow<Landing?> = _landing.asStateFlow()
    /** The other boards opened in the application (the bank…), by name, kept while the process lives. */
    private val _others = MutableStateFlow<Map<String, Board>>(emptyMap())
    val others: StateFlow<Map<String, Board>> = _others.asStateFlow()

    /** A sentence when the board itself could not be read. */
    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    private var client: SiteClient? = null
    private var context: Context? = null
    private var following: Job? = null
    private var shown = 0

    /** The talk with Igor, kept while the process lives (the conversation screen and the panel share it). */
    val talk: Talk by lazy {
        Talk(
            ask = { q -> withClient(95_000) { it.ask(q) } },
            transcribe = { audio, mime -> withClient(60_000) { it.transcribe(audio, mime) } },
            // Une question avec des images (« Qu'est-ce que c'est ? ») : Igor lit les images avant de répondre.
            askWith = { q, images -> withClient(95_000) { it.ask(q, images) } },
            // Une question dite au micro (le volet, la conversation, « Parler » de l'autoradio) : le style de la voix.
            askSpoken = { q -> withClient(95_000) { it.ask(q, voix = true) } },
        )
    }

    private suspend fun <T> withClient(timeoutMs: Int, block: suspend (SiteClient) -> T): T {
        val ctx = context ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        val c = Site.client(ctx, timeoutMs) ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
        try { return block(c) } finally { Site.keep(ctx, c) }
    }

    fun client(ctx: Context): SiteClient? {
        context = ctx.applicationContext
        return client ?: Site.client(ctx.applicationContext)?.also { client = it }
    }

    /** A screen of Igor is shown: follow the house (counted, the panel and the main screen may overlap). */
    fun shown(ctx: Context) {
        shown++
        ensure(ctx)
    }

    /** Follows the house if a screen is shown and the phone is paired (called again just after pairing). */
    fun ensure(ctx: Context) {
        if (shown == 0) return
        val c = client(ctx) ?: return
        if (following?.isActive == true) return
        following = scope.launch {
            if (_board.value == null) load(c)
            // Le flux partagé avec la connexion permanente : un seul par appareil (Live).
            follow(object : HouseSource by c { override fun events() = Live.events(ctx) }, store)
            Site.keep(ctx.applicationContext, c)
        }
    }

    /** That screen is gone: the stream is let go once no screen of Igor is shown. */
    fun hidden() {
        shown = (shown - 1).coerceAtLeast(0)
        if (shown == 0) { following?.cancel(); following = null }
    }

    /** Reads who this device is and its board again (after pairing, or « réessayer »). */
    fun reload(ctx: Context) {
        val c = client(ctx) ?: return
        scope.launch { load(c) }
    }

    private suspend fun load(c: SiteClient) {
        _problem.value = try {
            val me = c.me() ?: return run { _problem.value = "En attente de la confirmation du propriétaire." }
            _me.value = me
            val landing = Landing.of(me) ?: return run { _problem.value = "Aucun tableau n'est ouvert à cet appareil." }
            _landing.value = landing
            _board.value = Board.of(c.tableau(landing.board))
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            e.message
        } catch (_: IOException) {
            "Le site ne répond pas."
        } catch (_: Exception) {
            "Réponse du site illisible."
        }
    }

    /**
     * Reads another board of the device's role (« Ma banque › », « ⋯ › Tableaux »).
     * Null and a sentence when it cannot be read: the screen then stays where it was.
     */
    suspend fun open(ctx: Context, name: String): String? {
        if (name == _landing.value?.board) return null
        // Read again at each opening (it may have changed in the editor); the copy kept answers meanwhile.
        val known = _others.value.containsKey(name)
        val c = client(ctx) ?: return if (known) null else "Ce téléphone n'est pas appairé."
        val problem = try {
            val b = Board.of(c.tableau(name))
            _others.value = _others.value + (name to b)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            e.message ?: "Ce tableau ne s'ouvre pas."
        } catch (_: IOException) {
            "Le site ne répond pas."
        } catch (_: Exception) {
            "Réponse du site illisible."
        }
        return if (known) null else problem
    }

    /** The boards this device may open, for « ⋯ › Tableaux ». */
    suspend fun boards(ctx: Context): Result<List<BoardRef>> {
        val c = client(ctx) ?: return Result.failure(SiteException(0, "Ce téléphone n'est pas appairé."))
        return try {
            Result.success(c.tableaux())
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            Result.failure(e)
        } catch (_: IOException) {
            Result.failure(SiteException(0, "Le site ne répond pas."))
        } catch (_: Exception) {
            Result.failure(SiteException(0, "Réponse du site illisible."))
        }
    }

    /** A command from a tile, an option, a button: shown at once, confirmed or corrected by the house. */
    suspend fun run(ctx: Context, call: ServiceCall): Outcome {
        val c = client(ctx) ?: return Outcome.Failed("Ce téléphone n'est pas appairé.")
        return store.command(call.entityId, { call.aim?.applyTo(it) ?: it }) {
            try {
                c.service(call.service, listOf(call.entityId), call.data)
            } catch (_: IOException) {
                Outcome.Failed("Le site ne répond pas.")
            }
        }
    }

    /**
     * The sources a player shows, set on its tiles on the site (« Sources affichées »): for every screen.
     * Once saved, the boards are read again, so every tile of this device follows.
     */
    suspend fun sourcesAffichees(ctx: Context, entity: String, visibles: List<String>): Outcome {
        val c = client(ctx) ?: return Outcome.Failed("Cet appareil n'est pas appairé.")
        val r = try {
            c.sourcesAffichees(entity, visibles)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            Outcome.Failed(e.message ?: "Le site a refusé ce réglage.")
        } catch (_: IOException) {
            Outcome.Failed("Le site ne répond pas.")
        }
        if (r == Outcome.Done) scope.launch {
            load(c)
            for (name in _others.value.keys) {
                val b = try { Board.of(c.tableau(name)) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (b != null) _others.update { it + (name to b) }
            }
        }
        return r
    }

    val freshness: StateFlow<Freshness> get() = store.freshness

    /** Forgotten (unpaired): nothing of this device is kept in memory. */
    fun forget() {
        following?.cancel(); following = null
        Live.forget()
        client = null
        _me.value = null; _board.value = null; _others.value = emptyMap(); _landing.value = null; _problem.value = null
        store.replaceAll(emptyList())
        talk.clear()
        // L'état du téléphone poussé à l'autoradio, et les images qui attendaient la prochaine question.
        work.igor.telephone.actions.RemotePhone.clear()
        work.igor.telephone.coeur.PiecesConversation.vide()
    }
}
