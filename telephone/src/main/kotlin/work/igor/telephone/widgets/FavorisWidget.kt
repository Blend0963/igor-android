package work.igor.telephone.widgets

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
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
    /** Une position plus vieille ne compte plus. */
    const val POSITION_MS = 10 * 60_000L
    /** Les passages se relisent au plus toutes les 30 s (comme la fiche) ; plus vieux que 5 min, ils ne se montrent plus. */
    const val RELECTURE_MS = 30_000L
    const val PERIME_MS = 5 * 60_000L
    const val MINUTE_MS = 60_000L

    private class Lu(val cle: String, val departs: List<Depart>, val a: Long)

    @Volatile private var ici: Pair<PointGeo, Long>? = null
    @Volatile private var dernier: Lu? = null
    @Volatile private var stationVue: String? = null
    /** L'entrée dans la zone : où et quand ; immobile plus de [IMMOBILE_MS], la minute s'arrête jusqu'au prochain pas. */
    @Volatile private var entree: Pair<PointGeo, Long>? = null
    @Volatile private var dessineA = 0L
    /** Au-delà, sans bouger de plus de [BOUGE_M], plus de redessin à la minute (on habite peut-être à côté de l'arrêt). */
    const val IMMOBILE_MS = 30 * 60_000L
    const val BOUGE_M = 100.0
    /** Une position moins précise ne fait pas entrer dans la zone. */
    const val PRECISION_M = 150f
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
        val s = position?.let { ZoneFavoris.proche(it, favoris, m.rayon) }
        stationVue = s?.position?.let(::cle)
        if (s == null) { entree = null; arrete(app); return null }
        dessineA = maintenant
        val cle = cle(s.position)
        var lu = dernier?.takeIf { it.cle == cle }
        // Écran éteint : ni lecture ni minute (batterie, et le quota des passages en direct) ; on reprend à l'allumage.
        val allume = interactif(app)
        if (allume && (lu == null || maintenant - lu.a !in 0..RELECTURE_MS)) lis(app, s)?.let { lu = Lu(cle, it, maintenant); dernier = lu }
        val e = entree ?: ((position ?: s.position) to maintenant).also { entree = it }
        if (allume && maintenant - e.second < IMMOBILE_MS) planifie(app) else arrete(app)
        val d = lu?.takeIf { maintenant - it.a in 0..PERIME_MS } ?: return null
        return BandeFavoris.de(s, d.departs, maintenant)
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
        if (maintenant - l.time !in 0..POSITION_MS) return null
        return PointGeo(l.latitude, l.longitude)
    }

    private fun intention(app: Context) = android.app.PendingIntent.getBroadcast(app, 161, Intent(app, RafraichitFavoris::class.java),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)

    /** Dans la zone : le prochain dessin dans une minute (les minutes se recomptent), sans réveiller le téléphone. */
    private fun planifie(app: Context) {
        val am = app.getSystemService(android.app.AlarmManager::class.java) ?: return
        runCatching { am.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + MINUTE_MS, intention(app)) }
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

/** La place de la bande (dp) : sa tête, une ligne par favori, « + 1 autre », ses marges. */
object PlaceFavoris {
    const val TETE = 20f
    const val LIGNE = 24f
    const val AUTRE = 16f
    const val MARGES = 16f
    /** Ce qu'il faut laisser au reste du widget (en-tête, deux lignes de phrase au plus petit, marges). */
    const val RESTE_MIN = 100f

    /** Ce qui tient en [max] dp : les premières lignes, les autres comptées dans « + N autres » ; null si pas même une. */
    fun ajuste(b: BandeFavoris.Bande, max: Float): BandeFavoris.Bande? {
        if (hauteur(b) <= max) return b
        val n = ((max - MARGES - TETE - AUTRE) / LIGNE).toInt().coerceAtMost(b.lignes.size)
        if (n < 1) return null
        val gardees = b.lignes.take(n)
        val compte = b.autres + b.lignes.size - n
        val direct = gardees.any { it.premier.direct || it.suivant?.direct == true }
        return b.copy(lignes = gardees, autres = compte, autre = BandeFavoris.resume(b.lignes.drop(n), compte), direct = direct)
    }

    /** Ce que lit TalkBack : la station, puis chaque ligne avec ses heures et si elles sont en direct. */
    fun description(b: BandeFavoris.Bande): String = buildString {
        append("Transports favoris, ${b.station}, ${b.distance}. ")
        b.lignes.forEach { l ->
            fun dit(p: BandeFavoris.Passage) = p.texte + if (p.direct) " en direct" else " prévu"
            append("${l.favori.ligne} vers ${l.favori.direction}, ${dit(l.premier)}")
            l.suivant?.let { append(", puis ${dit(it)}") }
            append(". ")
        }
        b.autre?.let { append(it) }
    }.trim()

    fun hauteur(b: BandeFavoris.Bande?): Float =
        if (b == null) 0f else MARGES + TETE + b.lignes.size * LIGNE + (if (b.autre != null) AUTRE else 0f)
}

private fun couleurHex(s: String, defaut: Color): Color = runCatching {
    val h = s.trim().removePrefix("#")
    if (h.length != 6 || !h.all { it in "0123456789abcdefABCDEF" }) defaut else Color(0xFF000000 or h.toLong(16))
}.getOrDefault(defaut)

/** Toucher la bande : Explorer (s'il est dans l'application), sinon l'application. */
private fun ouvreExplorer(ctx: Context): Action =
    if (Explorer.present(ctx)) actionStartActivity(Intent().setComponent(ComponentName(ctx.packageName, Explorer.ACTIVITE))) else OuvreWidget.application()

/**
 * La bande : la station et sa distance, « ● direct » quand une heure montrée est en temps réel ; une ligne par favori,
 * sa pastille (ronde pour le métro, carrée pour le tram et le train), son sens, ses deux passages : en vert les heures
 * du direct, en blanc cassé les heures prévues ; un départ à 2 min ou moins en gras.
 */
@Composable
/** [hauteur] : celle de la boîte, les marges du relief comprises (8 de plus que la bande d'avant). */
internal fun BandeTransports(b: BandeFavoris.Bande, hauteur: Float) {
    val ctx = androidx.glance.LocalContext.current
    Column(S.relief(GlanceModifier.fillMaxWidth().height(hauteur.dp))
        .padding(horizontal = 6.dp, vertical = 3.dp).clickable(ouvreExplorer(ctx))
        .semantics { contentDescription = PlaceFavoris.description(b) }) {
        Row(GlanceModifier.fillMaxWidth().height(PlaceFavoris.TETE.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(b.station, style = S.t(13, S.texte, FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(b.distance, style = S.t(11, S.pale), maxLines = 1)
            Spacer(GlanceModifier.width(8.dp))
            if (b.direct) Text("● direct", style = S.t(11, S.vert, FontWeight.Medium), maxLines = 1)
            else Text("horaires prévus", style = S.t(11, S.sourd), maxLines = 1)
        }
        b.lignes.forEach { l ->
            Row(GlanceModifier.fillMaxWidth().height(PlaceFavoris.LIGNE.dp), verticalAlignment = Alignment.CenterVertically) {
                val p = l.pastille
                Box(GlanceModifier.height(20.dp).width(if (p.texte.length <= 2) 20.dp else (12 + 7 * p.texte.length).dp)
                    .background(ColorProvider(couleurHex(p.couleur, Color(0xFF6E8494)))).cornerRadius(if (p.carree) 5.dp else 10.dp),
                    contentAlignment = Alignment.Center) {
                    Text(p.texte, style = S.t(11, ColorProvider(couleurHex(p.couleurTexte, Color.White)), FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.width(7.dp))
                Text(l.favori.direction, style = S.t(13, S.texte), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                Heure(l.premier, 15)
                l.suivant?.let { Spacer(GlanceModifier.width(6.dp)); Heure(it, 12) }
            }
        }
        b.autre?.let { Text(it, style = S.t(11, S.pale), maxLines = 1, modifier = GlanceModifier.height(PlaceFavoris.AUTRE.dp)) }
    }
}

/** Une heure : verte quand elle vient du direct, blanc cassé quand elle est prévue ; grasse quand le départ est tout proche. */
@Composable
private fun Heure(p: BandeFavoris.Passage, taille: Int) {
    val couleur = if (p.direct) S.vert else S.texte
    Text(p.texte, style = S.t(taille, couleur, if (p.proche || taille >= 15) FontWeight.Medium else FontWeight.Normal), maxLines = 1,
        modifier = GlanceModifier.semantics { contentDescription = p.texte + if (p.direct) ", en direct" else ", horaire prévu" })
}
