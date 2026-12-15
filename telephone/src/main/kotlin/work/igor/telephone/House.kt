package work.igor.telephone

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.onEach
import work.igor.commun.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.LinkStatus
import work.igor.commun.RawBoard
import work.igor.commun.horsligne.CopieMaison
import work.igor.commun.horsligne.EtatMaison
import work.igor.commun.horsligne.ReculMaison
import work.igor.commun.horsligne.SuiviMaison
import java.io.File
import work.igor.commun.Board
import work.igor.commun.entities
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
 *
 * Sans la maison (11 décembre 2026) : une copie sur disque (`maison/copie.json`, dossier privé) ouvre l'application
 * sur le dernier relevé ; un seul état maison ([etat], [bandeau]) ; de nouveaux essais avec recul tant qu'un écran est
 * montré, et tout de suite quand le réseau revient ou que le lien permanent repasse « connecté » ; au retour, le
 * tableau est relu, les widgets, la file des notes et les pages qui écoutent [retours] suivent.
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

    /** L'état unique de la maison ; au retour (dégradé → direct), [auRetour]. */
    private val suivi = SuiviMaison(auRetour = { scope.launch { auRetour() } })
    val etat: StateFlow<EtatMaison> get() = suivi.etat
    /** Le bandeau fin (« Le site d'Igor ne répond pas · dernier relevé à … ») est à montrer. */
    val bandeau: StateFlow<Boolean> get() = suivi.bandeau
    fun masqueBandeau() = suivi.masque()
    /** L'heure du dernier relevé des états montrés (la copie, puis chaque lecture). */
    private val _releve = MutableStateFlow<Long?>(null)
    val releve: StateFlow<Long?> = _releve.asStateFlow()
    private val _retours = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** La maison est revenue : l'agenda, la météo, les notes se relisent. */
    val retours: SharedFlow<Unit> = _retours.asSharedFlow()
    /** Le tableau a été lu sur le site depuis le démarrage (pas seulement la copie). */
    @Volatile private var chargeOk = false
    private var relance: Job? = null
    private val recul = ReculMaison()
    private var copieLue = false
    private var branche = false
    private var brut: RawBoard? = null
    private val ecriture = Mutex()
    private var copieEcriteA = 0L

    /** La mesure du temps (lot 2, point 3) : qui a répondu au tour d'appareil, et en combien de temps côté serveur. */
    private fun journaliseTour(r: work.igor.commun.Reply) {
        if (r.modele != null || r.ms != null) android.util.Log.i("igor", "tour d'appareil : modèle ${r.modele ?: "?"}, ${r.ms ?: "?"} ms")
    }

    /** The talk with Igor, kept while the process lives (the conversation screen and the panel share it). */
    val talk: Talk by lazy {
        Talk(
            ask = { q -> withClient(95_000) { it.ask(q) }.also(::journaliseTour) },
            transcribe = { audio, mime -> withClient(60_000) { it.transcribe(audio, mime) } },
            // Une question avec des images (« Qu'est-ce que c'est ? ») : Igor lit les images avant de répondre.
            askWith = { q, images -> withClient(95_000) { it.ask(q, images) } },
            // Une question dite au micro (le volet, la conversation, « Parler » de l'autoradio) : le style de la voix.
            askSpoken = { q -> withClient(95_000) { it.ask(q, voix = true) }.also(::journaliseTour) },
            // Le site injoignable : Mistral depuis l'appareil (mode dégradé, téléphone et autoradio).
            secours = work.igor.telephone.horsligne.ModeDegrade.secours { context },
        )
    }

    /** Une panne du site vue ailleurs (la conversation) : dite au suivi de la maison. */
    fun panne(e: Throwable) = suivi.echec(e)

    /** Le site a répondu ailleurs (le flux de la connexion permanente ouvert, la sonde du mode dégradé). */
    fun reussi() = suivi.reussi()

    /** Le site est injoignable d'après une panne de moins de 2 min (le mode dégradé) ; ensuite il est réessayé. */
    fun injoignable(): Boolean = suivi.injoignable()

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
        branche(ctx.applicationContext)
        lisCopie(ctx.applicationContext)
        ensure(ctx)
    }

    /** Une fois par processus : le réseau revenu et le lien permanent repassé « connecté » font essayer tout de suite. */
    private fun branche(ctx: Context) {
        if (branche) return
        branche = true
        scope.launch { Connection.status.collect { if (it == LinkStatus.Connected) essaieMaintenant(ctx) } }
        runCatching {
            ctx.getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { scope.launch { essaieMaintenant(ctx) } }
            })
        }
    }

    /** La maison n'est pas en direct (ou le tableau pas encore lu) : un essai tout de suite, au plus toutes les 5 s. */
    private fun essaieMaintenant(ctx: Context) {
        if (shown == 0 || (suivi.etat.value == EtatMaison.DIRECT && chargeOk)) return
        if (!recul.essaiImmediat(System.currentTimeMillis())) return
        // Le suivi des états repart d'une lecture (il attendait son prochain tour, 30 s).
        following?.cancel(); following = null
        relance?.cancel(); relance = null
        // Le suivi relancé relit d'abord le tableau s'il n'a pas encore été lu sur le site.
        ensure(ctx)
    }

    /** Au démarrage : la copie gardée, si le site n'a pas encore répondu. */
    private fun lisCopie(ctx: Context) {
        if (copieLue) return
        copieLue = true
        scope.launch {
            // Les échanges du mode dégradé gardés (pas encore versés au site) : remontrés ici.
            runCatching { talk.reprend(work.igor.telephone.horsligne.ModeDegrade.echangesLocaux(ctx)) }
            val copie = withContext(Dispatchers.IO) { runCatching { fichierCopie(ctx).takeIf { it.exists() }?.readText() }.getOrNull()?.let(CopieMaison::lis) }
                ?: return@launch
            if (chargeOk || _me.value != null || Store(ctx).saved == null) return@launch
            _me.value = copie.me
            val landing = Landing.of(copie.me)
            _landing.value = landing
            if (landing != null && copie.tableau != null) runCatching { Board.of(copie.tableau!!) }.getOrNull()?.let { _board.value = it; brut = copie.tableau }
            if (store.states.value.isEmpty()) { store.replaceAll(copie.etats); _releve.value = copie.lu }
        }
    }

    private fun fichierCopie(ctx: Context) = File(File(ctx.filesDir, "maison"), "copie.json")

    /** La copie gardée suit le site : après chaque tableau lu, et au plus toutes les 2 min pendant le suivi. */
    private fun ecritCopie(force: Boolean = false) {
        val ctx = context ?: return
        val me = _me.value ?: return
        val maintenant = System.currentTimeMillis()
        if (!force && maintenant - copieEcriteA < 120_000) return
        copieEcriteA = maintenant
        val etats = store.states.value.values.toList()
        // Seulement ce que le tableau montre, avec un plafond (2 000 états, 2 Mo) : la copie ne grossit pas sans fin.
        val nommees = _board.value?.let { b -> runCatching { b.entities() }.getOrNull() }
        val releve = _releve.value ?: maintenant
        val brutGarde = brut
        scope.launch(Dispatchers.IO) {
            val copie = CopieMaison.pour(me, brutGarde, etats, nommees, releve)
            ecriture.withLock {
                // Gardée seulement si l'appareil est toujours appairé (l'oubli a pu passer entre-temps).
                if (Store(ctx).saved == null) return@withLock
                runCatching {
                    val f = fichierCopie(ctx)
                    f.parentFile?.mkdirs()
                    val t = File(f.parentFile, f.name + ".tmp")
                    t.writeText(copie.texte())
                    if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
                }
            }
        }
    }

    /** La maison est revenue : le tableau relu (s'il venait de la copie), les widgets, la file des notes, les pages. */
    private suspend fun auRetour() {
        val ctx = context ?: return
        if (!chargeOk) client(ctx)?.let { load(it) }
        _retours.tryEmit(Unit)
        // Le mode dégradé : sa file d'échanges versée au fil de l'appareil ; une clé saisie sans le site part maintenant
        // (relue au plus une fois par heure).
        runCatching { work.igor.telephone.horsligne.ModeDegrade.retour(ctx) }
        runCatching { WidgetData.refreshAll(ctx) }
        runCatching { work.igor.telephone.coeur.RejeuNotes.rejoue(ctx) }
        // Le mode dégradé se signale aussi à son retour (lot 2, point 8) : une notification discrète.
        runCatching { Notices.maisonRevenue(ctx) }
    }

    /** Le tableau n'a pas pu être lu : un nouvel essai après un délai qui s'allonge, tant qu'un écran est montré. */
    private fun relanceApres(c: SiteClient) {
        if (shown == 0 || relance?.isActive == true) return
        relance = scope.launch {
            delay(recul.prochain())
            relance = null
            if (shown > 0 && !chargeOk) load(c)
        }
    }

    /** Follows the house if a screen is shown and the phone is paired (called again just after pairing). */
    fun ensure(ctx: Context) {
        if (shown == 0) return
        val c = client(ctx) ?: return
        if (following?.isActive == true) return
        following = scope.launch {
            if (!chargeOk) load(c)
            // Le flux partagé avec la connexion permanente : un seul par appareil (Live).
            // Chaque réouverture du flux (après la première) relit /me : la clé retirée ou remise s'y voit.
            var ouvertures = 0
            follow(object : HouseSource by c {
                override fun events() = Live.events(ctx).onEach { e ->
                    if (e == Event.Opened && (++ouvertures > 1 || _me.value?.verrouillee == true)) scope.launch { relisMe(ctx) }
                }
            }, store,
                onLu = { suivi.reussi(); _releve.value = System.currentTimeMillis(); ecritCopie() },
                onErreur = { suivi.echec(it) })
            Site.keep(ctx.applicationContext, c)
        }
    }

    /** That screen is gone: the stream is let go once no screen of Igor is shown. */
    fun hidden() {
        shown = (shown - 1).coerceAtLeast(0)
        if (shown == 0) {
            following?.cancel(); following = null
            relance?.cancel(); relance = null
            if (chargeOk) ecritCopie(force = true)
        }
    }

    /**
     * Relit seulement qui est cet appareil (/me) : pendant le verrou de la clé (toutes les 10 s) et à chaque reconnexion
     * du flux. Le verrou posé ou levé change le rôle : le tableau et le suivi sont alors tout relus.
     */
    suspend fun relisMe(ctx: Context) {
        val c = client(ctx) ?: return
        val avant = _me.value
        val me = try { c.me() } catch (e: CancellationException) { throw e } catch (_: Exception) { return } ?: return
        if (Store(ctx).saved == null) return
        _me.value = me
        if (avant != null && avant.verrouillee != me.verrouillee) {
            chargeOk = false
            following?.cancel(); following = null
            relance?.cancel(); relance = null
            ensure(ctx)
        }
    }

    /** Reads who this device is and its board again (after pairing, or « réessayer »). */
    fun reload(ctx: Context) {
        val c = client(ctx) ?: return
        scope.launch { load(c) }
    }

    private suspend fun load(c: SiteClient) {
        var refus = false
        _problem.value = try {
            val me = c.me() ?: return run { _problem.value = "En attente de la confirmation du propriétaire."; relanceApres(c) }
            _me.value = me
            val landing = Landing.of(me) ?: return run { _problem.value = "Aucun tableau n'est ouvert à cet appareil."; relanceApres(c) }
            _landing.value = landing
            val raw = c.tableau(landing.board)
            _board.value = Board.of(raw)
            brut = raw
            chargeOk = true
            recul.remet()
            suivi.reussi()
            ecritCopie(force = true)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: SiteException) {
            suivi.echec(e)
            // Les mêmes refus que ceux qui arrêtent le suivi (HouseStore) : un rejeu ou une horloge (401) se réessaient.
            refus = e.status == 403 || (e.status == 401 && e.error != "replayed" && e.error != "clock")
            e.message
        } catch (e: IOException) {
            suivi.echec(e)
            "Le site ne répond pas."
        } catch (_: Exception) {
            "Réponse du site illisible."
        }
        // Appareil oublié ou rôle retiré : rien à réessayer tout seul.
        if (_problem.value != null && !refus) relanceApres(c)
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
            } catch (e: IOException) {
                suivi.echec(e)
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

    /** Forgotten (unpaired): nothing of this device is kept in memory, nor its copy on disk. */
    fun forget(ctx: Context) {
        following?.cancel(); following = null
        relance?.cancel(); relance = null
        chargeOk = false; brut = null; _releve.value = null; recul.remet()
        val app = ctx.applicationContext
        scope.launch(Dispatchers.IO) { ecriture.withLock { runCatching { File(app.filesDir, "maison").deleteRecursively() } } }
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
