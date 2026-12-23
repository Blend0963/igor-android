package work.igor.telephone.widgets

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.explorer.Depart
import work.igor.commun.explorer.FavoriTransport
import work.igor.commun.explorer.Favoris
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.MagasinFavoris
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ZoneFavoris
import work.igor.telephone.Explorer
import work.igor.telephone.Site
import work.igor.telephone.position.LocationAccess
import work.igor.telephone.position.mock
import java.util.Locale

/*
 * Les transports favoris dans le widget (croquis 161) : près d'un arrêt favori, une bande au-dessus des cases avec
 * les prochains passages de ses favoris, en direct quand igor-geo l'a ; hors de la zone, rien. La position reste dans
 * le téléphone (en mémoire seulement) ; la liste des favoris part au site, pour le mur ([FavorisAuMur]) ; et seule la demande des passages de l'arrêt
 * part, par la porte des applications, comme la fiche d'Explorer.
 */

/** Les favoris et leurs réglages, gardés dans le téléphone. */
class MagasinFavorisApp(context: Context) : MagasinFavoris {
    private val app = context.applicationContext
    private val p get() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val etat = MutableStateFlow(Favoris.lis(p.getString(LISTE, null)))
    override val favoris: StateFlow<List<FavoriTransport>> = etat

    @Synchronized override fun bascule(f: FavoriTransport): Favoris.Bascule {
        val (l, r) = Favoris.bascule(etat.value, f)
        if (r != Favoris.Bascule.PLEIN) ecris(l)
        return r
    }

    @Synchronized fun retire(f: FavoriTransport) = ecris(etat.value.filterNot { it.cle == f.cle })

    var rayon: Int
        get() = ZoneFavoris.rayon(p.getInt(RAYON, ZoneFavoris.DEFAUT))
        set(v) { p.edit().putInt(RAYON, ZoneFavoris.rayon(v)).apply(); ProchesFavoris.change(app) }

    /** L'interrupteur « Montrer dans le widget » (allumé par défaut : sans favori, rien ne se montre de toute façon). */
    var actif: Boolean
        get() = p.getBoolean(ACTIF, true)
        set(v) { p.edit().putBoolean(ACTIF, v).apply(); ProchesFavoris.change(app) }

    private fun ecris(l: List<FavoriTransport>) {
        p.edit().putString(LISTE, Favoris.ecris(l)).apply()
        etat.value = l
        ProchesFavoris.change(app)
    }

    companion object {
        const val PREFS = "igor-favoris"
        private const val LISTE = "liste"
        private const val RAYON = "rayon"
        private const val ACTIF = "actif"

        @Volatile private var instance: MagasinFavorisApp? = null
        fun de(ctx: Context): MagasinFavorisApp = instance ?: synchronized(this) { instance ?: MagasinFavorisApp(ctx).also { instance = it } }
    }
}

/**
 * Les favoris envoyés au site d'Igor pour les « Prochains passages » du mur : au démarrage (s'il y en a) et à chaque
 * changement. Un échec du réseau se retente trois fois ; un refus (un site plus ancien, un autre rôle), jamais.
 */
object FavorisAuMur {
    internal val REPRISES_MS = longArrayOf(60_000L, 5 * 60_000L, 30 * 60_000L)

    fun branche(portee: CoroutineScope, favoris: kotlinx.coroutines.flow.StateFlow<List<FavoriTransport>>, envoi: suspend (List<FavoriTransport>) -> work.igor.commun.Delivery?) {
        portee.launch {
            var premiere = true
            favoris.collectLatest { l ->
                // Un appareil sans favori n'efface pas, en démarrant, ceux d'un autre téléphone.
                val rien = premiere && l.isEmpty()
                premiere = false
                if (rien) return@collectLatest
                for (attente in longArrayOf(0L) + REPRISES_MS) {
                    delay(attente)
                    val d = try { envoi(l) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                    if (d == work.igor.commun.Delivery.Done || d == work.igor.commun.Delivery.NotAllowed) break
                }
            }
        }
    }
}

/**
 * Où est le téléphone, quelle station de favoris est proche, ses passages. La position vient de « Position du
 * téléphone » quand elle tourne (toutes les 30 s), sinon de la dernière connue d'Android à chaque dessin du widget.
 * Dans la zone, le widget se redessine chaque minute (alarme qui ne réveille pas le téléphone), coupée dehors.
 */
object ProchesFavoris {
    /** Une position suivie plus vieille laisse la place à la dernière connue d'Android, elle-même bonne [CONNUE_MS] : un téléphone posé n'en donne plus. */
    const val POSITION_MS = 10 * 60_000L
    const val CONNUE_MS = 2 * 3_600_000L
    /** Les passages se relisent au plus toutes les 30 s (comme la fiche) ; au-delà de 5 min, rien n'est plus dit « en direct » ; de 30, ils s'effacent. */
    const val RELECTURE_MS = 30_000L
    const val DIRECT_MS = 5 * 60_000L
    const val PERIME_MS = 30 * 60_000L
    const val MINUTE_MS = 60_000L

    private class Lu(val cle: String, val departs: List<Depart>, val a: Long)

    @Volatile private var ici: Pair<PointGeo, Long>? = null
    @Volatile private var dernier: Lu? = null
    @Volatile private var stationVue: String? = null
    /** L'entrée dans la zone : où et quand ; immobile plus de [IMMOBILE_MS], on redessine moins souvent. */
    @Volatile private var entree: Pair<PointGeo, Long>? = null
    @Volatile private var dessineA = 0L
    /** Au-delà, sans bouger de plus de [BOUGE_M], un redessin toutes les deux minutes (on habite peut-être à côté de l'arrêt). */
    const val IMMOBILE_MS = 30 * 60_000L
    const val BOUGE_M = 100.0
    /** Une position moins précise ne fait pas entrer dans la zone. */
    const val PRECISION_M = 400f
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Une position de « Position du téléphone » : gardée en mémoire ; à l'entrée, à la sortie ou d'une station à l'autre, le widget se redessine. */
    fun position(ctx: Context, l: Location) {
        val app = ctx.applicationContext
        if (l.hasAccuracy() && l.accuracy > PRECISION_M) return
        val maintenant = System.currentTimeMillis()
        val p = PointGeo(l.latitude, l.longitude)
        ici = p to maintenant
        val m = MagasinFavorisApp.de(app)
        val s = if (m.actif) ZoneFavoris.proche(p, m.favoris.value, m.rayon)?.position?.let(::cle) else null
        val e = entree
        if (s != null && (e == null || distance(e.first, p) > BOUGE_M)) entree = p to maintenant
        if (s != stationVue) { stationVue = s; if (s == null) entree = null; redessine(app); return }
        // Dans la zone, écran allumé, et plus redessiné depuis une minute (l'écran vient de s'allumer) : on relance.
        if (s != null && interactif(app) && maintenant - dessineA > MINUTE_MS) redessine(app)
    }

    private fun distance(a: PointGeo, b: PointGeo) = work.igor.commun.Geo.distanceM(a.lat, a.lon, b.lat, b.lon)

    private fun interactif(app: Context) =
        (app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isInteractive ?: true

    /** Un favori ou un réglage changé. */
    fun change(ctx: Context) { stationVue = null; redessine(ctx.applicationContext) }

    private fun redessine(app: Context) { portee.launch { runCatching { VivantWidget().updateAll(app) } } }

    private fun cle(p: PointGeo) = "%.4f,%.4f".format(Locale.ROOT, p.lat, p.lon)

    /** La bande à montrer maintenant, ou null (hors zone, rien à montrer, passages illisibles : jamais une erreur). */
    suspend fun bande(ctx: Context, maintenant: Long = System.currentTimeMillis()): BandeFavoris.Bande? {
        val app = ctx.applicationContext
        val m = MagasinFavorisApp.de(app)
        val favoris = m.favoris.value
        if (!m.actif || favoris.isEmpty() || Site.client(app) == null) { arrete(app); return null }
        val position = ici?.takeIf { maintenant - it.second in 0..POSITION_MS }?.first ?: derniereConnue(app, maintenant)
        val s = ZoneFavoris.proche(position, favoris, m.rayon)
        stationVue = s?.position?.let(::cle)
        if (s == null) { entree = null; arrete(app); return null }
        dessineA = maintenant
        val cle = cle(s.position)
        var lu = dernier?.takeIf { it.cle == cle }
        // Écran éteint : on ne relit que s'il n'y a plus rien à montrer (batterie, quota du direct). L'alarme reste posée : elle
        // ne réveille pas le téléphone, et sonne dès qu'il se rallume ; la bande est donc là, à jour, quand on le regarde.
        val allume = interactif(app)
        if (lu == null || maintenant - lu.a !in 0..(if (allume) RELECTURE_MS else PERIME_MS)) lis(app, s)?.let { lu = Lu(cle, it, maintenant); dernier = lu }
        val e = entree ?: ((position ?: s.position) to maintenant).also { entree = it }
        planifie(app, if (!allume) 5 * MINUTE_MS else if (maintenant - e.second < IMMOBILE_MS) MINUTE_MS else 2 * MINUTE_MS)
        val d = lu?.takeIf { maintenant - it.a in 0..PERIME_MS } ?: return null
        return BandeFavoris.de(s, d.departs, maintenant, frais = maintenant - d.a in 0..DIRECT_MS)
    }

    /** Les passages de l'arrêt (transit, comme la fiche) ; null s'ils ne viennent pas. */
    private suspend fun lis(app: Context, s: ZoneFavoris.StationProche): List<Depart>? = withTimeoutOrNull(8_000) {
        runCatching {
            val c = Site.client(app) ?: return@runCatching null
            try {
                // Le mode de l'arrêt quand tous ses favoris en ont un seul : igor-geo lit alors le poteau du bon côté.
                // Comme la fiche les a demandés (même mode, ou aucun) : le même poteau ou la même zone d'arrêt.
                val q = mapOf("lat" to "%.6f".format(Locale.ROOT, s.position.lat), "lon" to "%.6f".format(Locale.ROOT, s.position.lon),
                    "name" to s.arret.take(80)) + (Favoris.demande(s.favoris)?.let { mapOf("mode" to it) } ?: emptyMap())
                Lecture.departs(c.geo().get("transit", q)).takeIf { it.ok }?.departs
            } finally { Site.keep(app, c) }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun derniereConnue(app: Context, maintenant: Long): PointGeo? {
        if (!LocationAccess.any(app)) return null
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val l = runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .filter { it in lm.allProviders }.mapNotNull { lm.getLastKnownLocation(it) }
                .filter { !it.mock() && (!it.hasAccuracy() || it.accuracy <= PRECISION_M) }.maxByOrNull { it.time }
        }.getOrNull() ?: return null
        if (maintenant - l.time !in 0..CONNUE_MS) return null
        return PointGeo(l.latitude, l.longitude)
    }

    private fun intention(app: Context) = android.app.PendingIntent.getBroadcast(app, 161, Intent(app, RafraichitFavoris::class.java),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)

    /** Dans la zone : le prochain dessin [dans] tant (les minutes se recomptent), sans réveiller le téléphone. */
    private fun planifie(app: Context, dans: Long) {
        val am = app.getSystemService(android.app.AlarmManager::class.java) ?: return
        runCatching { am.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + dans, intention(app)) }
    }

    private fun arrete(app: Context) {
        val am = app.getSystemService(android.app.AlarmManager::class.java) ?: return
        runCatching { am.cancel(intention(app)) }
    }
}

/** L'alarme d'une minute, dans la zone : le widget se redessine (et relit les passages au besoin). */
class RafraichitFavoris : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val r = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { runCatching { VivantWidget().updateAll(context.applicationContext) } } finally { r.finish() }
        }
    }
}

/** Toucher les transports : Explorer (s'il est dans l'application), sinon l'application. */
internal fun ouvreExplorer(ctx: Context): Action =
    if (Explorer.present(ctx)) actionStartActivity(Intent().setComponent(ComponentName(ctx.packageName, Explorer.ACTIVITE))) else OuvreWidget.application()
