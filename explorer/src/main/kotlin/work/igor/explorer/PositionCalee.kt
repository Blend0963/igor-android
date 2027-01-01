package work.igor.explorer

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.view.Choreographer
import com.mapbox.geojson.Feature
import com.mapbox.geojson.LineString
import com.mapbox.geojson.MultiLineString
import com.mapbox.geojson.Point
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.SourceQueryOptions
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.plugin.locationcomponent.LocationConsumer
import com.mapbox.maps.plugin.locationcomponent.LocationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.CalageRoute
import work.igor.commun.explorer.guidage.Cible
import work.igor.commun.explorer.guidage.Glisse
import work.igor.commun.explorer.guidage.Glisseur
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.RouteProche
import work.igor.explorer.ecrans.carte.PositionCarte
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.coroutines.resume

/*
 * Le calage sur la route côté Mapbox (conception GPS du 10 décembre 2026, § 3) : la lecture des routes autour de la
 * voiture dans les tuiles chargées, et le fournisseur de position du repère, nourri par la position calée.
 *
 * Écrit sans pouvoir être construit ici (le moteur ne se télécharge qu'avec le jeton de GitHub Actions) : à essayer
 * sur l'appareil. Les appels au moteur sont ceux déjà employés par CarteMapbox (querySourceFeatures), plus l'interface
 * LocationProvider du composant de position (registerLocationConsumer / unRegisterLocationConsumer) et deux
 * méthodes de LocationConsumer (onLocationUpdated, onBearingUpdated) : c'est la part à vérifier d'abord.
 */

/** Les routes de la voiture autour d'un point, lues dans la source Mapbox Streets d'Igor (couche « road »). */
internal object RoutesMapbox {
    /**
     * Un calque qui ne dessine rien : il garde chargées les tuiles des routes dès le zoom 11 (la carte suivie en
     * voiture descend jusqu'à 13,7), comme le calque de veille des lieux.
     */
    val VEILLE_JSON = """{"id":"igor-mbx-veille-routes","type":"line","source":"${Epingles.SOURCE_MAPBOX}","source-layer":"road","minzoom":11,"paint":{"line-opacity":0,"line-width":1}}"""

    /** Le filtre des classes de la voiture (CalageRoute) ; illisible par le moteur : toutes les routes, comme avant. */
    private val filtreVoiture: com.mapbox.bindgen.Value by lazy {
        com.mapbox.bindgen.Value.fromJson(CalageRoute.FILTRE_VOITURE_JSON).value ?: Expression.literal(true)
    }

    suspend fun autour(carte: MapboxMap, centre: PointGeo, rayonM: Int): List<RouteProche> {
        // Le moteur rend les éléments sur le fil principal : on les prend tels quels, le tri se fait à côté.
        // Seulement les classes de la voiture, triées par le moteur : la conversion se fait sur le fil principal, celui
        // qui anime aussi la flèche ; en ville et en 3D, les chemins et trottoirs de toutes les tuiles la figeaient.
        val debut = android.os.SystemClock.elapsedRealtime()
        val brutes = suspendCancellableCoroutine<List<Feature>> { suite ->
            fun rends(l: List<Feature>) { if (suite.isActive) suite.resume(l) }
            runCatching {
                carte.querySourceFeatures(Epingles.SOURCE_MAPBOX, SourceQueryOptions(listOf("road"), filtreVoiture)) { r ->
                    rends(runCatching { r.value.orEmpty().map { it.queriedFeature.feature } }.getOrDefault(emptyList()))
                }
            }.onFailure { rends(emptyList()) }
        }
        // Seules les lectures lentes sont notées : c'est ce qui ferait attendre la flèche.
        val duree = android.os.SystemClock.elapsedRealtime() - debut
        if (duree > 50) android.util.Log.d("IgorCalage", "routes lues : ${brutes.size} en $duree ms")
        return withContext(Dispatchers.Default) {
            runCatching { brutes.asSequence().flatMap { lis(it, centre, rayonM).asSequence() }.take(400).toList() }.getOrDefault(emptyList())
        }
    }

    /** Un élément « road » : ses lignes proches, s'il est d'une classe où roule une voiture. */
    private fun lis(f: Feature, centre: PointGeo, rayonM: Int): List<RouteProche> {
        val classe = texte(f, "class")
        if (!CalageRoute.pourLaVoiture(classe)) return emptyList()
        val lignes: List<List<Point>> = when (val g = f.geometry()) {
            is LineString -> listOf(g.coordinates())
            is MultiLineString -> g.coordinates()
            else -> return emptyList()
        }
        // Le même identifiant d'un morceau de tuile à l'autre ; sinon le nom et la classe.
        val id = f.id() ?: "${texte(f, "name").orEmpty()}|$classe|${lignes.firstOrNull()?.firstOrNull()?.let { "%.4f,%.4f".format(java.util.Locale.ROOT, it.latitude(), it.longitude()) }}"
        val sens = texte(f, "oneway") == "true" || runCatching { f.getBooleanProperty("oneway") }.getOrNull() == true
        // Hors de l'emprise de la ligne élargie du rayon : trop loin, sans calcul de distance.
        val dLat = rayonM / 111_000.0
        val dLon = dLat / kotlin.math.cos(Math.toRadians(centre.lat)).coerceAtLeast(0.1)
        return lignes.mapNotNull { l ->
            if (l.size < 2) return@mapNotNull null
            if (centre.lat < l.minOf { it.latitude() } - dLat || centre.lat > l.maxOf { it.latitude() } + dLat ||
                centre.lon < l.minOf { it.longitude() } - dLon || centre.lon > l.maxOf { it.longitude() } + dLon) return@mapNotNull null
            val pts = l.map { PointGeo(it.latitude(), it.longitude()) }
            val d = Geodesie.surLigne(centre, pts)?.distance ?: return@mapNotNull null
            if (d > rayonM) null else RouteProche(id, pts, sens)
        }
    }

    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()
}

/**
 * Le fournisseur de position du repère : il lit lui-même le GPS du téléphone (et le réseau, faute de GPS récent),
 * donne chaque position brute à [surBrut] (les écrans, qui calent), et vise la position calée ([cale]) tant qu'elle
 * est fraîche, sinon la brute.
 *
 * Le repère n'est plus posé une fois par seconde (il avançait par à-coups et coupait les ronds-points : défaut du
 * 11 décembre 2026) : le [Glisseur] le recalcule 30 fois par seconde au plus ([Cadence][work.igor.explorer.ecrans.etat.Cadence]), le long de la
 * route calée, et il est donné au composant de Mapbox sans animation propre.
 */
internal class FournisseurPosition(
    context: Context,
    /**
     * Chaque image où la flèche bouge : son point et son cap (null : inconnu) ; la flèche debout y est posée et le tracé
     * du guidage pâli sous elle (CarteMapbox.avance).
     */
    private val surImage: (PointGeo, Double?) -> Unit = { _, _ -> },
    private val surBrut: (PositionCarte) -> Unit,
) : LocationProvider {
    private val gestionnaire = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val consommateurs = CopyOnWriteArraySet<LocationConsumer>()
    private var derniere: PositionCarte? = null
    private var calee: PositionCarte? = null
    private var dernierGps = 0L
    private var allume = false
    /** La carte veut la position ([allume]) ; le GPS ne tourne que si le repère a un consommateur (carte visible). */
    private var voulu = false
    private val ecoute = LocationListener { l -> recois(l) }
    private val glisseur = Glisseur()
    private val principal = android.os.Handler(Looper.getMainLooper())
    private var images = false
    /** Les images de la flèche par seconde : elle emmène la carte, qui se redessine autant de fois. */
    private var parSeconde = work.igor.explorer.ecrans.etat.Cadence.IMAGES
    private var dernierPas = 0L
    private var dernierMontre: Glisse? = null
    private val image = object : Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            if (!images) return
            // 30 par seconde quel que soit l'écran : « une image sur deux » en faisait 60 sur un écran à 120 Hz, et la carte
            // entière redessinée autant de fois (la batterie, 31 décembre 2026).
            val pas = work.igor.explorer.ecrans.etat.Cadence.passe(dernierPas, nanos, parSeconde)
            if (pas) dernierPas = nanos
            if (pas) glisseur.position(System.currentTimeMillis())?.let { g ->
                // Immobile (voiture garée) : rien n'est renvoyé, la carte n'est pas redessinée pour rien.
                val m = dernierMontre
                if (m == null || Geodesie.distance(m.point, g.point) > 0.03 || kotlin.math.abs((g.cap ?: 0.0) - (m.cap ?: 0.0)) > 0.1 || (g.cap == null) != (m.cap == null)) {
                    dernierMontre = g
                    consommateurs.forEach { montre(g.point.lon, g.point.lat, g.cap, it) }
                    surImage(g.point, g.cap)
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun registerLocationConsumer(locationConsumer: LocationConsumer) {
        consommateurs += locationConsumer
        if (voulu) demarre()
        glisseur.position(System.currentTimeMillis())?.let { dernierMontre = it; montre(it.point.lon, it.point.lat, it.cap, locationConsumer) }
        images()
    }

    override fun unRegisterLocationConsumer(locationConsumer: LocationConsumer) {
        consommateurs -= locationConsumer
        // Le moteur retire son consommateur quand la carte s'arrête (application en arrière-plan) : comme le
        // fournisseur de Mapbox, on coupe alors le GPS.
        if (consommateurs.isEmpty()) { arrete(); images = false; Choreographer.getInstance().removeFrameCallback(image) }
    }

    fun images(n: Int) { parSeconde = minOf(n, work.igor.explorer.ecrans.etat.Cadence.IMAGES) }

    /** Les images tournent tant que le repère a un consommateur (la carte est visible). Fil principal. */
    private fun images() {
        if (images || consommateurs.isEmpty()) return
        images = true
        // Jamais deux boucles : un rappel encore en attente (désinscription puis réinscription rapides) est retiré.
        Choreographer.getInstance().removeFrameCallback(image)
        Choreographer.getInstance().postFrameCallback(image)
    }

    /** Le GPS une fois par seconde, le réseau toutes les 10 s (il ne sert que sans GPS, et fait chercher le Wi-Fi et les antennes), sur le fil principal. Sans permission : rien (la carte la demande). */
    @SuppressLint("MissingPermission")
    fun allume() {
        voulu = true
        if (consommateurs.isNotEmpty()) demarre()
    }

    @SuppressLint("MissingPermission")
    private fun demarre() {
        val g = gestionnaire ?: return
        if (allume) return
        allume = true
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) runCatching {
            if (g.isProviderEnabled(p)) g.requestLocationUpdates(p, if (p == LocationManager.GPS_PROVIDER) 1000L else GPS_RECENT_MS, 0f, ecoute, Looper.getMainLooper())
        }
        runCatching { g.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: g.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::recois)
    }

    fun eteins() {
        voulu = false
        arrete()
    }

    private fun arrete() {
        if (!allume) return
        allume = false
        runCatching { gestionnaire?.removeUpdates(ecoute) }
    }

    /** La position calée par les écrans (null : la brute reprend la main). */
    fun cale(p: PositionCarte?) {
        // Le glisseur et les images vivent sur le fil principal.
        if (Looper.myLooper() != Looper.getMainLooper()) { principal.post { cale(p) }; return }
        calee = p
        (p ?: derniere)?.let(::vise)
    }

    private fun recois(l: Location) {
        val t = System.currentTimeMillis()
        if (l.provider == LocationManager.GPS_PROVIDER) dernierGps = t
        else if (t - dernierGps < GPS_RECENT_MS) return
        val p = PositionCarte(
            PointGeo(l.latitude, l.longitude),
            if (l.hasBearing()) l.bearing.toDouble() else null,
            if (l.hasSpeed()) l.speed.toDouble() else null,
            if (l.hasAccuracy()) l.accuracy.toDouble() else null,
            t,
        )
        derniere = p
        surBrut(p)
        // Calée et fraîche : le repère attend la position calée de ce relevé (elle suit aussitôt).
        if (calee?.let(::fraiche) != true) vise(p)
    }

    private fun fraiche(p: PositionCarte) = System.currentTimeMillis() - p.instant < CALEE_FRAICHE_MS

    /** La position que le repère doit rejoindre ; il y va image par image. */
    private fun vise(p: PositionCarte) {
        glisseur.recoit(Cible(p.point, p.cap, p.vitesse ?: 0.0, p.instant, p.ligne))
        images()
    }

    /** Posé tel quel : le glisseur a déjà fait le mouvement, l'animation de Mapbox n'ajouterait que du retard. */
    private fun montre(lon: Double, lat: Double, cap: Double?, c: LocationConsumer) {
        c.onLocationUpdated(Point.fromLngLat(lon, lat)) { duration = 0L }
        cap?.let { c.onBearingUpdated(it) { duration = 0L } }
    }

    companion object {
        /** Une position réseau n'est prise que sans GPS depuis 10 s. */
        const val GPS_RECENT_MS = 10_000L
        /** Au-delà de 3 s sans position calée, le repère reprend la brute. */
        const val CALEE_FRAICHE_MS = 3_000L
    }
}
