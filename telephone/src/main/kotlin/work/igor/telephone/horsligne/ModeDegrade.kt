package work.igor.telephone.horsligne

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.ActionOutcome
import work.igor.commun.DeviceRules
import work.igor.commun.PhoneAction
import work.igor.commun.Porte
import work.igor.commun.Reply
import work.igor.commun.Said
import work.igor.commun.SecoursConversation
import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.NouvelleNote
import work.igor.commun.coeur.OpListe
import work.igor.commun.degrade.ApercuDegrade
import work.igor.commun.degrade.ClientMistral
import work.igor.commun.degrade.ConversationDegradee
import work.igor.commun.degrade.EchangeDegrade
import work.igor.commun.degrade.FileDegradee
import work.igor.commun.degrade.GardeCleDegradee
import work.igor.commun.degrade.OutilsDegrades
import work.igor.commun.degrade.OutilsLocaux
import work.igor.commun.degrade.PlafondDegrade
import work.igor.commun.degrade.SupportPlafond
import work.igor.commun.degrade.VerseEchanges
import work.igor.commun.horsligne.CopieAgenda
import work.igor.commun.horsligne.SondeSite
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.MeteoComplete
import work.igor.telephone.HttpTransport
import work.igor.telephone.House
import work.igor.telephone.Site
import work.igor.telephone.Store
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Le mode dégradé avec Mistral sur cet appareil (conception du 11 décembre 2026 ; téléphone et autoradio, jamais la
 * tablette). La logique est dans `commun/degrade` (essayée sur la JVM) ; ici, Android :
 * - la clé, gardée chiffrée dans le coffre de l'appareil ([CoffreAppareil]), relue du site à chaque connexion réussie
 *   (au plus une fois par heure) et quand l'événement `cle_degradee` porte une autre version ;
 * - la conversation : seulement quand l'état de la maison dit « site injoignable » ([House.etat]) ;
 * - le plafond (60 appels par jour, préférences privées) ;
 * - la file des échanges (fichier privé `degrade/file.json`, 200 au plus, 7 jours au plus), versée au site à son retour
 *   (`POST /site/app/degrade/echanges`, [VerseEchanges]) dans le fil de l'appareil, avant toute nouvelle question au
 *   site ; tant qu'elle attend, elle est remontrée dans la conversation locale.
 * Tout s'efface à l'oubli de l'appairage. La clé n'est jamais journalisée ni montrée.
 */
object ModeDegrade {
    private const val PREFS = "igor-degrade"
    private val fond = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verrouFile = Mutex()

    /** La garde de la clé ; rien n'est écrit si l'appareil a été oublié pendant un appel au site. */
    fun garde(ctx: Context): GardeCleDegradee {
        val app = ctx.applicationContext
        return GardeCleDegradee(CoffreAppareil.de(app), estAppaire = { Store(app).saved != null })
    }

    /** L'état de la clé pour l'écran (déchiffrée hors du fil principal). */
    suspend fun apercu(ctx: Context): ApercuDegrade = withContext(Dispatchers.IO) {
        runCatching { garde(ctx).apercu() }.getOrDefault(ApercuDegrade(ApercuDegrade.Sorte.AUCUNE, null, false))
    }

    /** Le rôle de cet appareil y a droit (le dernier connu, sinon celui de la copie). */
    private fun roleOk(): Boolean = DeviceRules.modeDegrade(House.me.value?.role)

    /**
     * Le mode dégradé sert maintenant : le site injoignable depuis moins de 2 min ([House.injoignable]), le rôle, une
     * clé (déchiffrée hors du fil principal).
     */
    suspend fun actif(ctx: Context): Boolean =
        House.injoignable() && roleOk() && withContext(Dispatchers.IO) { runCatching { garde(ctx).cle() != null }.getOrDefault(false) }

    /**
     * Le site répond-il de nouveau ? `me` avec 4 s au plus ([SondeSite]) ; revenu, le suivi de la maison repasse en
     * direct (ce qui verse aussi la file des échanges).
     */
    private suspend fun sonde(ctx: Context): Boolean {
        val app = ctx.applicationContext
        return SondeSite.repond(fond) {
            val c = Site.client(app, SondeSite.DELAI_MS.toInt()) ?: throw work.igor.commun.SiteException(0, "Cet appareil n'est pas appairé.")
            try {
                c.me()
                House.reussi()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                House.panne(e)
                throw e
            } finally {
                Site.keep(app, c)
            }
        }
    }

    private fun porte(ctx: Context): Porte? = runCatching { Site.client(ctx.applicationContext, 20_000)?.porte() }.getOrNull()

    /** L'événement `cle_degradee` du flux : relire si la version diffère. */
    fun evenement(ctx: Context, version: String?) {
        if (!roleOk()) return
        val app = ctx.applicationContext
        fond.launch { porte(app)?.let { runCatching { garde(app).evenement(version, it) } } }
    }

    /** Une connexion réussie (le flux ouvert, la maison revenue) : la clé relue au plus une fois par heure, la file versée. */
    fun connexion(ctx: Context) {
        if (!roleOk()) return
        val app = ctx.applicationContext
        fond.launch {
            runCatching { verse(app) }
            porte(app)?.let { runCatching { garde(app).connexion(it) } }
        }
    }

    /** La maison revenue (dégradé → direct) : un refus (403) de la file est oublié, puis comme [connexion]. */
    fun retour(ctx: Context) {
        refusJusquAuRetour = false
        connexion(ctx)
    }

    private val verrouVerse = Mutex()
    /** Le site a refusé la file (403) : plus d'essai avant le prochain retour de la maison. */
    @Volatile private var refusJusquAuRetour = false

    /** Verse la file des échanges au site, par lots de 20 dans l'ordre ; retire ce que le site a traité. */
    private suspend fun verse(ctx: Context) = verrouVerse.withLock {
        if (refusJusquAuRetour || !roleOk()) return@withLock
        val echanges = file(ctx).echanges
        if (echanges.isEmpty()) return@withLock
        val p = porte(ctx) ?: return@withLock
        val r = VerseEchanges.verse(echanges, p)
        if (r.retires.isNotEmpty()) retire(ctx, r.retires)
        if (r.fin == VerseEchanges.Fin.REFUSE) refusJusquAuRetour = true
    }

    /** Réglages : remplacer la clé (téléphone administrateur) ; rend la phrase à montrer. */
    suspend fun remplace(ctx: Context, cle: String): String = withContext(Dispatchers.IO) {
        val p = porte(ctx) ?: return@withContext "Cet appareil n'est pas appairé."
        garde(ctx).remplace(cle, p)
    }

    suspend fun efface(ctx: Context): String = withContext(Dispatchers.IO) {
        val p = porte(ctx) ?: return@withContext "Cet appareil n'est pas appairé."
        garde(ctx).efface(p)
    }

    /** L'oubli de l'appairage : la clé (le coffre s'efface aussi), la file et le compteur. */
    fun oublie(ctx: Context) {
        val app = ctx.applicationContext
        runCatching { garde(app).oublie() }
        runCatching { File(app.filesDir, "degrade").deleteRecursively() }
        runCatching { app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    // La file des échanges (fichier privé).
    private fun fichier(ctx: Context) = File(File(ctx.filesDir, "degrade"), "file.json")

    private suspend fun file(ctx: Context): FileDegradee = withContext(Dispatchers.IO) {
        verrouFile.withLock { runCatching { fichier(ctx).takeIf { it.exists() }?.readText() }.getOrNull().let { FileDegradee.lis(it) } }
    }

    private suspend fun ajoute(ctx: Context, e: EchangeDegrade) = change(ctx) { it.ajoute(e) }

    private suspend fun retire(ctx: Context, ids: Set<String>) = change(ctx) { it.sans(ids) }

    /** Relit la file, la change et la réécrit sous le verrou ; rien n'est écrit si l'appareil n'est plus appairé. */
    private suspend fun change(ctx: Context, quoi: (FileDegradee) -> FileDegradee) = withContext(Dispatchers.IO) {
        verrouFile.withLock {
            if (Store(ctx).saved == null) return@withLock
            val f = fichier(ctx)
            val n = quoi(runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull().let { FileDegradee.lis(it) })
            runCatching {
                f.parentFile?.mkdirs()
                val t = File(f.parentFile, f.name + ".tmp")
                t.writeText(n.texte())
                if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
            }
        }
    }

    /** Les échanges gardés, à remontrer dans la conversation locale (ils attendent d'être versés au site). */
    suspend fun echangesLocaux(ctx: Context): List<Said> = file(ctx).echanges.takeLast(20).flatMap {
        listOf(Said(true, it.question, degrade = true), Said(false, it.reponse, degrade = true))
    }

    private val plafondSupport = { ctx: Context ->
        object : SupportPlafond {
            private val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            override fun lis(): String? = p.getString("plafond", null)
            override fun ecris(valeur: String) { p.edit().putString("plafond", valeur).commit() }
        }
    }

    /** Le secours de la conversation ([work.igor.commun.Talk]) : [contexte] rend l'application, une fois connue. */
    fun secours(contexte: () -> Context?): SecoursConversation = object : SecoursConversation {
        override suspend fun actif(): Boolean = contexte()?.let { actif(it) } == true
        override fun panne(e: Throwable) = House.panne(e)
        override suspend fun siteRevenu(): Boolean = contexte()?.let { sonde(it) } == true

        /** Avant une question au site : la file versée d'abord (4 s d'attente au plus ; le versement continue seul). */
        override suspend fun avantSite() {
            val ctx = contexte()?.applicationContext ?: return
            val d = fond.async { runCatching { verse(ctx) } }
            withTimeoutOrNull(SondeSite.DELAI_MS) { d.await() }
        }

        override suspend fun demande(question: String, voix: Boolean): Reply {
            val ctx = contexte() ?: throw work.igor.commun.degrade.MistralException("Cet appareil n'est pas appairé.")
            val zone = ZoneId.systemDefault()
            val conv = ConversationDegradee(mistral(ctx), OutilsDegrades(OutilsAndroid(ctx), zone, ciel = { c, j -> work.igor.telephone.meteo.Ciel.texte(c, j) }),
                PlafondDegrade(plafondSupport(ctx)), { ZonedDateTime.now(zone) })
            val avant = file(ctx).echanges
            val r = withContext(Dispatchers.IO) { conv.demande(question, voix, avant) }
            ajoute(ctx, EchangeDegrade.neuf(question, r.text, System.currentTimeMillis()))
            return r
        }

        override suspend fun transcrit(audio: ByteArray, mime: String): String {
            val ctx = contexte() ?: throw work.igor.commun.degrade.MistralException("Cet appareil n'est pas appairé.")
            if (!PlafondDegrade(plafondSupport(ctx)).prends(LocalDate.now())) throw work.igor.commun.degrade.MistralException(PlafondDegrade.MESSAGE)
            return withContext(Dispatchers.IO) { mistral(ctx).transcrit(audio, mime) }
        }
    }

    /**
     * La transcription de secours du micro en direct (le site injoignable) ; null : le mode dégradé ne sert pas.
     * [sonde] : le site est d'abord réessayé (4 s au plus) ; faux juste après une panne du site.
     */
    suspend fun transcritSiActif(ctx: Context, audio: ByteArray, mime: String, sonde: Boolean = true): String? {
        if (!actif(ctx)) return null
        if (sonde && sonde(ctx)) return null
        return secours { ctx.applicationContext }.transcrit(audio, mime)
    }

    /** HTTPS d'Android, aucune redirection suivie, 20 s de lecture ; la clé lue au dernier moment dans le coffre. */
    private fun mistral(ctx: Context) = ClientMistral(HttpTransport(20_000), { garde(ctx).cle() })
}

/** Les outils locaux du mode dégradé, avec Android : les copies et files existantes, l'horloge, Explorer. */
private class OutilsAndroid(ctx: Context) : OutilsLocaux {
    private val app = ctx.applicationContext

    override suspend fun notes(): List<Note> = withContext(Dispatchers.IO) {
        work.igor.telephone.coeur.RejeuNotes.verrou.withLock { work.igor.telephone.coeur.CopieNotes.lis(app).first ?: emptyList() }
    }

    /** Comme la page Notes hors ligne : appliqué à la copie tout de suite, et mis dans la file (rejouée au retour du site). */
    private suspend fun geste(a: Attente, local: (List<Note>) -> List<Note>): String? = withContext(Dispatchers.IO) {
        work.igor.telephone.coeur.RejeuNotes.verrou.withLock {
            if (Store(app).saved == null) return@withLock "Cet appareil n'est pas appairé."
            val (copie, file) = work.igor.telephone.coeur.CopieNotes.lis(app)
            work.igor.telephone.coeur.CopieNotes.ecris(app, local(copie ?: emptyList()), file.ajoute(a))
            null
        }
    }

    override suspend fun ajouteALaListe(id: String, texte: String): String? = geste(Attente.Ops(id, listOf(OpListe.Ajoute(texte)))) { l ->
        l.map { n -> if (n.id == id) n.copy(corps = LignesNote.applique(n.corps, OpListe.Ajoute(texte))) else n }
    }

    override suspend fun creeNote(texte: String): String? {
        val n = NouvelleNote(ClientNotes.nouvelId(), texte)
        val maintenant = System.currentTimeMillis()
        val titre = work.igor.telephone.coeur.TitreNote.provisoire(n.corps) ?: "Nouvelle note"
        val locale = Note(n.id, "", n.commune, n.sorte, titre, n.corps, emptyList(), false, n.igor, n.local, 1, maintenant, maintenant, "telephone", false)
        return geste(Attente.Cree(n)) { l -> l + locale }
    }

    override suspend fun agenda(): CopieAgenda = withContext(Dispatchers.IO) { work.igor.telephone.coeur.CopieAgendaTelephone.copie(app) }

    override suspend fun minuteur(secondes: Int, nom: String?): String? = horloge(PhoneAction.Timer(secondes, nom))

    override suspend fun reveil(heure: Int, minute: Int, nom: String?): String? = horloge(PhoneAction.SetAlarm(heure, minute, nom, emptyList()))

    private suspend fun horloge(a: PhoneAction): String? = withContext(Dispatchers.Main) {
        when (val r = work.igor.telephone.actions.ClockAbility.run(app, a)) {
            is ActionOutcome.Ok -> null
            is ActionOutcome.Err -> r.message ?: "L'horloge de l'appareil ne l'a pas fait."
        }
    }

    override suspend fun meteo(): Pair<MeteoComplete, Long>? = withContext(Dispatchers.IO) {
        work.igor.telephone.meteo.GardeMeteo.lis(app, LieuMeteo.ICI) ?: work.igor.telephone.meteo.GardeMeteo.lis(app, LieuMeteo.MAISON)
    }

    override suspend fun ouvreExplorer(): String? = withContext(Dispatchers.Main) {
        if (!work.igor.telephone.Explorer.present(app)) "Explorer n'est pas dans cette application."
        else { work.igor.telephone.Explorer.ouvre(app); null }
    }
}
