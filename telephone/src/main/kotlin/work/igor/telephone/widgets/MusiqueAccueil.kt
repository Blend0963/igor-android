package work.igor.telephone.widgets

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.PowerManager
import android.os.SystemClock
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.EntityState
import work.igor.telephone.House
import work.igor.telephone.Store
import work.igor.telephone.actions.Abilities
import work.igor.telephone.musique.EnceinteTelephone
import work.igor.telephone.musique.MusiqueActivity
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.musique.ReglesAppMusique
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ImagesGardees
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.TypeMusique
import java.io.File

/**
 * La musique des widgets (croquis 243) : ce qui joue, relu seulement quand quelque chose change (ce téléphone, ou un lecteur
 * de la maison poussé par la connexion permanente), jamais à intervalle. Écran éteint, rien n'est lu : une seule lecture au
 * rallumage. Sans widget posé, rien du tout. Pendant la lecture, écran allumé, la barre est redessinée toutes les 30 s
 * depuis ce qui est déjà su, sans réseau.
 */
@SuppressLint("StaticFieldLeak")
object MusiqueAccueil {
    const val PREFS = "igor-widget-musique"
    private const val CALME_MS = 700L
    private const val ECART_MS = 2_000L
    private const val VIEUX_MS = 10 * 60_000L
    private const val RACCOURCIS_MS = 60 * 60_000L
    private const val BARRE_MS = 30_000L
    private const val AVIS_MS = 6_000L
    /** Une pochette seule remplit le 2 × 2 ; les autres sont des vignettes. */
    private const val GRANDE = 480
    private const val VIGNETTE = 200
    private const val SUIVANTS = 5

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _etat = MutableStateFlow(EtatMusiqueWidget())
    val etat: StateFlow<EtatMusiqueWidget> = _etat.asStateFlow()
    private val _images = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val images: StateFlow<Map<String, Bitmap>> = _images.asStateFlow()
    /** L'heure du dernier dessin de la barre. */
    private val _pouls = MutableStateFlow(0L)
    val pouls: StateFlow<Long> = _pouls.asStateFlow()

    private lateinit var app: Context
    private val veille = VeilleLecteurs()
    private val demandes = Channel<Unit>(Channel.CONFLATED)
    private val uneLecture = Mutex()
    private var essaiA = 0L
    private var raccourcisA = 0L
    private var copieLue = false
    /** Un geste a changé ce qui est montré : une lecture partie avant lui ne le défait pas. */
    private var gestes = 0
    private var barre: Job? = null
    private var fin: Job? = null
    private var ecran = false
    /** Changé pendant que l'écran était éteint. */
    private var enRetard = false

    /** Une fois, au démarrage de l'application : rien n'est ouvert ici. */
    fun branche(ctx: Context) {
        app = ctx.applicationContext
        portee.launch {
            EnceinteTelephone.vue.map { listOf(it.enMain, it.joue, it.titre, it.artiste, it.lecteur) }.distinctUntilChanged().drop(1).collect { if (pose()) { locale(); demande() } }
        }
        portee.launch { for (x in demandes) { delay(CALME_MS); if (allume()) { lis(); delay(ECART_MS) } else enRetard = true } }
    }

    private fun poses(c: Class<*>): Boolean = runCatching { AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, c)).isNotEmpty() }.getOrDefault(false)
    private fun pose() = poses(MusiqueReceiver::class.java) || poses(VivantReceiver::class.java)
    private fun allume() = app.getSystemService(PowerManager::class.java)?.isInteractive != false
    /** Un téléphone appairé, et lui seul. */
    private fun permis(): Boolean { val s = Store(app); return ReglesAppMusique.ici(s.saved != null, s.role, s.vues) && Abilities.phone(app) }
    private fun client() = ClientMusique(ImagesGardees(File(app.cacheDir, "pochettes")), { _etat.value.musique?.lecteur }) { House.client(app)?.porte() }

    // ── Ce qui pousse ──

    /** Un état de la maison, par la connexion permanente. */
    fun etatMaison(e: EntityState) {
        if (!e.entityId.startsWith("media_player.") || !::app.isInitialized) return
        fun mot(k: String) = (e.attributes[k] as? JsonPrimitive)?.contentOrNull
        if (veille.change(e.entityId, e.state, mot("media_title"), mot("media_artist"), _etat.value.musique?.lecteur)) demande()
    }

    /** La connexion s'est rouverte : ce qui a changé entre-temps n'a pas été dit. */
    fun connexion() { if (SystemClock.elapsedRealtime() - essaiA > 60_000) demande() }

    private fun demande() { if (::app.isInitialized && pose()) { suisEcran(); demandes.trySend(Unit) } }

    private fun suisEcran() {
        if (ecran) return
        ecran = true
        runCatching {
            app.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    if (i.action == Intent.ACTION_SCREEN_OFF) { barre?.cancel(); return }
                    if (enRetard) { enRetard = false; demande() } else if (_etat.value.musique?.joue == true && pose()) portee.launch { bat(); redessine() }
                    avance()
                }
            }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        }
    }

    /** La barre avance tant que la musique joue et que l'écran est allumé ; une pause sort du widget Igor le moment venu. */
    private fun avance() {
        barre?.cancel(); fin?.cancel()
        val m = _etat.value.musique ?: return
        if (m.joue) { if (m.dureeS != null && allume()) barre = portee.launch { while (true) { delay(BARRE_MS); if (!pose()) return@launch; bat(); portee.launch { redessine() } } } }
        else if (m.pauseA > 0) {
            // À part : un dessin rappelle [prepare], qui relance ces attentes et arrêterait le dessin lui-même.
            val reste = m.pauseA + ReglesMusiqueWidget.PAUSE_MS - System.currentTimeMillis()
            if (reste > 0) fin = portee.launch { delay(reste + 500); bat(); portee.launch { redessine() } }
        }
    }

    private fun bat() { _pouls.value = System.currentTimeMillis() }

    // ── Lire ──

    /** Pour un widget qui se dessine : la copie gardée, puis une lecture si la dernière est vieille. */
    suspend fun prepare(ctx: Context) {
        if (!::app.isInitialized) app = ctx.applicationContext
        withContext(Dispatchers.Main.immediate) {
            if (!permis()) { vide(); return@withContext }
            if (!copieLue) {
                copieLue = true
                ReglesMusiqueWidget.lis(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("etat", null))?.let { if (_etat.value.musique == null) _etat.value = it.copy(permis = true) }
            }
            suisEcran()
            if (essaiA == 0L || SystemClock.elapsedRealtime() - essaiA > VIEUX_MS) {
                // Rien à montrer : on attend la réponse. Sinon, ce qu'on a d'abord, la lecture poussera la suite.
                essaiA = SystemClock.elapsedRealtime()
                val lecture = portee.launch { lis() }
                if (_etat.value.let { it.musique == null && it.raccourcis.isEmpty() }) withTimeoutOrNull(12_000) { lecture.join() }
            }
            withTimeoutOrNull(4_000) { litImages() }
            avance()
        }
    }

    private fun vide() { barre?.cancel(); fin?.cancel(); _etat.value = EtatMusiqueWidget(permis = false); _images.value = emptyMap(); raccourcisA = 0; essaiA = 0 }

    /** L'oubli de l'appairage. */
    fun oublie() { if (::app.isInitialized) portee.launch { gestes++; vide(); copieLue = false; redessine() } }

    private fun ici(): MusiqueLocaleVue? {
        val v = EnceinteTelephone.vue.value.takeIf { it.enMain } ?: return null
        return MusiqueLocaleVue(v.joue, v.titre ?: return null, v.artiste, v.dureeMs?.let { (it / 1000).toInt() }, (v.position() / 1000).toInt(), v.lecteur)
    }

    /** Ce téléphone a changé : montré tout de suite, Igor complétera. */
    private suspend fun locale() {
        if (!permis()) return
        val t = System.currentTimeMillis(); val avant = _etat.value.musique
        val m = ReglesMusiqueWidget.suite(avant, ReglesMusiqueWidget.avecLocal(avant, ici(), t), t)
        if (m != avant) { gestes++; montre(_etat.value.copy(permis = true, musique = m)) }
    }

    private suspend fun lis() = uneLecture.withLock {
        essaiA = SystemClock.elapsedRealtime()
        if (!permis()) { vide(); redessine(); return@withLock }
        val rang = gestes
        val vu = when (val r = EnceinteTelephone.partout.vue()) {
            // Hors ligne : ce qui est montré reste. Non autorisé, ou un Igor trop ancien : aucune musique.
            is ReponseMusique.Refus -> if (r.code == 403 || r.code == 404) null else return@withLock
            is ReponseMusique.Ok -> ReglesMusiqueWidget.de(r.valeur, System.currentTimeMillis())
        }
        val t = System.currentTimeMillis()
        var m = ReglesMusiqueWidget.suite(_etat.value.musique, ReglesMusiqueWidget.avecLocal(vu, ici(), t), t)
        val grand = poses(MusiqueReceiver::class.java)
        // La file et le favori : seulement pour le widget Musique, qui les montre.
        if (grand) m?.lecteur?.let { id -> (client().lecture(id) as? ReponseMusique.Ok)?.valeur?.takeIf { it.titre == m?.titre } }?.let { l -> m = m?.copy(courant = l.courant, suite = l.suivants.take(SUIVANTS), pochette = l.pochette ?: m?.pochette) }
        var raccourcis = _etat.value.raccourcis
        if (grand && m == null && (raccourcis.isEmpty() || raccourcisA == 0L || SystemClock.elapsedRealtime() - raccourcisA > RACCOURCIS_MS)) litRaccourcis()?.let { raccourcis = it; raccourcisA = SystemClock.elapsedRealtime() }
        // L'oubli, ou un geste, a pu passer pendant la lecture.
        if (!permis() || rang != gestes) { if (permis()) demandes.trySend(Unit); return@withLock }
        montre(_etat.value.copy(permis = true, musique = m, raccourcis = raccourcis))
    }

    private suspend fun litRaccourcis(): List<RaccourciMusique>? {
        val c = client()
        fun <T> ok(r: ReponseMusique<T>): T? = (r as? ReponseMusique.Ok)?.valeur
        val p = ok(c.recents(TypeMusique.Playlist))?.ifEmpty { null } ?: ok(c.bibliotheque(TypeMusique.Playlist))
        val s = ok(EnceinteTelephone.partout.selections()); val r = ok(c.recents(TypeMusique.Titre))
        if (p == null && s == null && r == null) return null
        return ReglesMusiqueWidget.raccourcis(p.orEmpty(), s.orEmpty(), r.orEmpty())
    }

    /** Ce qui change à l'écran : les mots d'abord, les images ensuite. */
    private suspend fun montre(e: EtatMusiqueWidget) {
        if (!permis()) return
        _etat.value = e; bat(); avance()
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("etat", ReglesMusiqueWidget.ecris(e)).apply()
        // Jamais attendu ici : cette lecture peut servir un widget en train de se dessiner.
        portee.launch { redessine() }
        if (litImages()) portee.launch { redessine() }
    }

    /** Les images de ce qui est montré, réduites ; vrai : il y en a de nouvelles. */
    private suspend fun litImages(): Boolean {
        val e = _etat.value; val c = client(); val m = e.musique
        val voulues = buildList<Triple<String, Int, suspend () -> ByteArray?>> {
            m?.pochette?.let { v -> m.lecteur?.let { id -> add(Triple(v, GRANDE) { c.pochette(LectureVue(id, EtatLecture.Lecture, pochette = v)) }) } }
            for (x in if (m == null) e.raccourcis.mapNotNull { it.image } else m.suite.mapNotNull { it.image }) add(Triple(x, VIGNETTE) { c.image(x) })
        }
        val avant = _images.value; val la = LinkedHashMap<String, Bitmap>()
        for ((cle, cote, lit) in voulues.distinctBy { it.first }) {
            val maintenant = SystemClock.elapsedRealtime()
            val b = avant[cle] ?: if (manquees[cle]?.let { maintenant - it < VIEUX_MS } == true) null else lit()?.let { o -> withContext(Dispatchers.Default) { reduite(o, cote) } }.also { if (it == null) manquees[cle] = maintenant else manquees -= cle }
            if (b != null) la[cle] = b
        }
        manquees.keys.retainAll(voulues.map { it.first }.toSet())
        // Une musique plus récente est arrivée entre-temps : la sienne suivra.
        if (_etat.value.musique?.pochette != m?.pochette) return false
        if (la.keys == avant.keys) return false
        _images.value = la
        return !avant.keys.containsAll(la.keys)
    }

    /** Jamais une grande image en mémoire. */
    internal fun reduite(o: ByteArray, cote: Int): Bitmap? = runCatching {
        val t = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(o, 0, o.size, t)
        var n = 1
        while (minOf(t.outWidth, t.outHeight) / (n * 2) >= cote) n *= 2
        val b = BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n }) ?: return null
        val k = cote.toFloat() / minOf(b.width, b.height)
        if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
    }.getOrNull()

    /** Les images introuvables, et depuis quand : pas redemandées à chaque dessin. */
    private val manquees = HashMap<String, Long>()
    private var dansIgor: List<Any?>? = null

    private suspend fun redessine() {
        if (poses(MusiqueReceiver::class.java)) runCatching { MusiqueWidget().updateAll(app) }
        // Le widget Igor : seulement si sa carte est là, ou vient de s'en aller.
        val m = ReglesMusiqueWidget.dansIgor(_etat.value.musique, System.currentTimeMillis())
        val vu = m?.let { listOf(it.titre, it.joue, it.lieu, _images.value.containsKey(it.pochette), _pouls.value / BARRE_MS) }
        if (vu != dansIgor && poses(VivantReceiver::class.java)) runCatching { VivantWidget().updateAll(app); dansIgor = vu }
    }

    // ── Les gestes ──

    private fun avis(a: String?) {
        _etat.value = _etat.value.copy(avis = a)
        portee.launch { redessine() }
        if (a != null) portee.launch { delay(AVIS_MS); if (_etat.value.avis == a) { _etat.value = _etat.value.copy(avis = null); redessine() } }
    }

    internal suspend fun geste(ctx: Context, action: String?, id: String?) {
        if (!::app.isInitialized) app = ctx.applicationContext
        withContext(Dispatchers.Main.immediate) {
            if (!permis()) { vide(); redessine(); return@withContext }
            if (action == GestesMusiqueAccueil.JOUER) { lance(id); return@withContext }
            val m = _etat.value.musique ?: return@withContext
            val enMain = m.ici && EnceinteTelephone.enMain
            when (action) {
                GestesMusiqueAccueil.BASCULER ->
                    if (enMain) { if (m.joue) EnceinteTelephone.pause() else EnceinteTelephone.lecture() }
                    else {
                        val t = System.currentTimeMillis()
                        essaie(m, m.copy(joue = !m.joue, positionS = m.position(t), recueA = t, pauseA = if (m.joue) t else 0)) { c ->
                            if (m.ici && !m.joue) reveille(c, m.lecteur) else c.commande(if (m.joue) "pause" else "lecture", a = m.lecteur)
                        }
                    }
                GestesMusiqueAccueil.SUIVANT, GestesMusiqueAccueil.PRECEDENT -> {
                    val suivant = action == GestesMusiqueAccueil.SUIVANT
                    if (enMain) EnceinteTelephone.commande(if (suivant) CommandeMusique.Suivant else CommandeMusique.Precedent)
                    else essaie(m, null) { it.commande(if (suivant) "suivant" else "precedent", a = m.lecteur) }
                }
                GestesMusiqueAccueil.AIMER -> if (m.aimable && m.courant?.favori == false) essaie(m, m.copy(courant = m.courant.copy(favori = true)), relire = false) { it.favori() }
                GestesMusiqueAccueil.MIX -> if (m.mixable) essaie(m, null) { it.mix(m.courant!!) }
            }
        }
    }

    /** À l'écran d'abord, Igor ensuite ; un refus le défait et se dit. Puis une seule relecture. */
    private suspend fun essaie(avant: MusiqueAffichee, attendu: MusiqueAffichee?, relire: Boolean = true, f: suspend (ClientMusique) -> ReponseMusique<*>) {
        val rang = ++gestes
        if (attendu != null) montre(_etat.value.copy(musique = attendu, avis = null))
        val r = f(client())
        if (r is ReponseMusique.Refus) { if (attendu != null && rang == gestes) montre(_etat.value.copy(musique = avant)); avis(r.phrase.removeSuffix(".")); return }
        gestes++
        if (relire) { delay(1_000); demande() }
    }

    /** La musique de ce téléphone, l'application ayant été fermée : l'enceinte se rallume, Music Assistant reprend sa file. */
    private suspend fun reveille(c: ClientMusique, lecteur: String?): ReponseMusique<Unit> {
        EnceinteTelephone.allume(this, prendre = true)
        try {
            var r = c.commande("lecture", a = lecteur)
            repeat(6) { if (r is ReponseMusique.Ok) return r; delay(1_500); r = c.commande("lecture", a = lecteur) }
            return r
        } finally { EnceinteTelephone.pageFermee(this) }
    }

    /** Un raccourci : par le même chemin que la page Musique (ce téléphone, ou l'appareil qui a déjà la musique). */
    private suspend fun lance(id: String?) {
        val x = _etat.value.raccourcis.firstOrNull { it.id == id } ?: return
        avis("Préparation de la musique")
        val m = MusiqueTelephone.duSite(app); val c = m.client ?: return; val p = m.partout ?: return; val e = m.etat
        try {
            p.litVue(e)
            if (p.ancien || p.avantDeJouer(e)) { e.avis = null; if (x.cle != null) p.joueSelection(e, SelectionVue(x.cle, x.nom, null, 0)) else x.element?.let { e.joue(c, it) } }
        } finally { p.telephone.pageFermee() }
        avis(e.avis?.removeSuffix("."))
        delay(1_500); demande()
    }

    // ── Ce qu'ouvrent les touchers : des intentions explicites et immuables ──

    internal fun intentions(ctx: Context) = IntentionsMusique({ action, id -> GestesMusiqueAccueil.intention(ctx, action, id) }, MusiqueActivity.ouvre(ctx), MusiqueActivity.cherche(ctx))
}

/** Les boutons des widgets de musique ; privé. */
class GestesMusiqueAccueil : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fini = goAsync()
        val geste = PORTEE.launch { runCatching { MusiqueAccueil.geste(context.applicationContext, intent.action, intent.getStringExtra(ID)) } }
        // Android n'attend pas longtemps un récepteur ; un geste plus long (réveiller le téléphone) finit de lui-même.
        PORTEE.launch { withTimeoutOrNull(8_000) { geste.join() }; fini.finish() }
    }

    companion object {
        const val BASCULER = "work.igor.telephone.WIDGET_MUSIQUE_BASCULER"
        const val SUIVANT = "work.igor.telephone.WIDGET_MUSIQUE_SUIVANT"
        const val PRECEDENT = "work.igor.telephone.WIDGET_MUSIQUE_PRECEDENT"
        const val AIMER = "work.igor.telephone.WIDGET_MUSIQUE_AIMER"
        const val MIX = "work.igor.telephone.WIDGET_MUSIQUE_MIX"
        const val JOUER = "work.igor.telephone.WIDGET_MUSIQUE_JOUER"
        private const val ID = "id"
        private val PORTEE = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Le numéro distingue deux raccourcis : leurs intentions ne diffèrent que par un extra, qu'Android ne compare pas. */
        fun intention(ctx: Context, action: String, id: String?): PendingIntent = PendingIntent.getBroadcast(ctx, id?.hashCode() ?: 0,
            Intent(ctx, GestesMusiqueAccueil::class.java).setAction(action).putExtra(ID, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
