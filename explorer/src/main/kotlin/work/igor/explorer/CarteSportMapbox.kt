package work.igor.explorer

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.snapshotFlow
import com.mapbox.android.gestures.RotateGestureDetector
import com.mapbox.android.gestures.ShoveGestureDetector
import com.mapbox.android.gestures.StandardScaleGestureDetector
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapLoadingErrorType
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.circleLayer
import com.mapbox.maps.extension.style.layers.generated.fillLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.generated.symbolLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.extension.style.sources.generated.rasterDemSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.extension.style.terrain.generated.removeTerrain
import com.mapbox.maps.extension.style.terrain.generated.setTerrain
import com.mapbox.maps.extension.style.terrain.generated.terrain
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.OnRotateListener
import com.mapbox.maps.plugin.gestures.OnScaleListener
import com.mapbox.maps.plugin.gestures.OnShoveListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.Cadrage
import work.igor.commun.explorer.MargesCadre
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.montre.Arret
import work.igor.commun.montre.Coloration
import work.igor.commun.sport.CameraDegagee
import work.igor.commun.sport.Degagement
import work.igor.commun.sport.DoigtSurvol
import work.igor.commun.sport.FondSport
import work.igor.commun.sport.Geo
import work.igor.commun.sport.MesuresSport
import work.igor.commun.sport.SortePortion
import work.igor.explorer.ecrans.sport.EtatCarteSport
import kotlin.coroutines.resume

/**
 * La carte Sport (croquis 95) sur le vrai moteur de Mapbox : le fond choisi (Mapbox Standard ou Satellite), le relief
 * 3D et son exagération, le tracé en dégradé (« line-gradient », comme SeanceCarte), les bornes, les portions, les
 * photos, le repère relié au profil, la chaleur de « Tous mes passages », et la caméra du survol. Tout ce qui se
 * calcule vient de commun (work.igor.commun.sport) par l'état (EtatCarteSport) ; ici, seulement le moteur.
 *
 * Ni marque, ni « i », ni échelle, ni boussole de Mapbox (choix de l'utilisateur, comme dans Explorer). Le style refusé
 * ou injoignable (pas de réseau) : un fond uni, et le tracé reste lisible.
 */
internal class CarteSportMapbox(context: Context, private val etat: EtatCarteSport) {
    val vue: MapView = MapView(context, MapInitOptions(context, styleUri = null))
    private val carte get() = vue.mapboxMap
    private val densite = context.resources.displayMetrics.density
    private var style: Style? = null
    private var fondCharge: FondSport? = null
    private var uni = false
    /** Attend que la carte ait fini de dessiner (une image de la vidéo). */
    private var inactif: CompletableDeferred<Unit>? = null
    private val ligne: LineString? = etat.profil?.points?.takeIf { it.size >= 2 }?.let { l -> LineString.fromLngLats(l.map { Point.fromLngLat(it.lon, it.lat) }) }
    private var degradePose: String? = null
    private var capture: Bitmap? = null

    init {
        vue.logo.enabled = false
        vue.attribution.enabled = false
        vue.scalebar.enabled = false
        vue.compass.enabled = false
        // En attendant le style et la taille : déjà sur le tracé.
        etat.profil?.points?.firstOrNull()?.let { carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(it.lon, it.lat)).zoom(13.0).build()) }
        vue.gestures.addOnMapClickListener { p -> touche(p); true }
        // À deux doigts : tourner et pencher ensemble, comme dans Explorer (GestesDeuxDoigts), y compris pendant le survol.
        vue.gestesDeuxDoigts()
        ecouteDoigt()
        carte.subscribeMapIdle { inactif?.complete(Unit) }
        carte.subscribeMapLoadingError { e ->
            if (e.type == MapLoadingErrorType.STYLE && !uni) vue.post { fondUni() }
        }
        charge(etat.options.fond)
        vue.quandMesuree { recentre(anime = false) }
    }

    /** Suit l'état tant que l'écran est là. */
    suspend fun suis() = coroutineScope {
        launch { snapshotFlow { etat.options.fond }.distinctUntilChanged().collect { if (!uni && it != fondCharge) charge(it) } }
        launch {
            snapshotFlow { Trace(etat.arrets, etat.passages != null, etat.survolActif, if (etat.survolActif) Math.round(etat.avanceSurvol * 400) / 400.0 else 0.0) }
                .distinctUntilChanged().collect { style?.let { s -> degrade(s) } }
        }
        launch {
            snapshotFlow { Reperes(etat.options.bornesKm, etat.options.portions, etat.photos.size, etat.portionChoisie?.debutM, etat.casesVisibles.size, etat.passages != null) }
                .distinctUntilChanged().collect { style?.let { s -> reperes(s) } }
        }
        launch { snapshotFlow { etat.pointRepere }.distinctUntilChanged().collect { style?.let { s -> repere(s, it) } } }
        launch { snapshotFlow { etat.options.relief3d to etat.options.exageration }.distinctUntilChanged().collect { style?.let { s -> relief(s) } } }
        launch { snapshotFlow { etat.options.relief3d }.distinctUntilChanged().drop(1).collect { if (!etat.survolActif) incline(it) } }
        launch { snapshotFlow { etat.portionChoisie }.collect { if (it != null) cadre(etat.pointsPortion, anime = true) } }
        launch {
            snapshotFlow { etat.survolActif to etat.avanceSurvol }.distinctUntilChanged().collect { (actif, f) ->
                if (actif) camera(f) else if (survolVu) { survolVu = false; recentre(anime = true) }
            }
        }
    }

    private data class Trace(val arrets: List<Arret>, val passages: Boolean, val survol: Boolean, val f: Double)
    private data class Reperes(val bornes: Int, val portions: Boolean, val photos: Int, val choisie: Double?, val cases: Int, val passages: Boolean)

    private var survolVu = false

    // --- le style ---
    private fun charge(fond: FondSport) {
        fondCharge = fond
        style = null
        degradePose = null
        carte.loadStyle(fond.style) { s -> prepare(s) }
    }

    /** Pas de fond (pas de réseau, style refusé) : un fond uni de la palette d'Igor, le tracé par-dessus. */
    private fun fondUni() {
        uni = true
        etat.sansFond = true
        style = null
        degradePose = null
        carte.loadStyle(STYLE_UNI) { s -> prepare(s) }
    }

    private fun prepare(s: Style) {
        style = s
        runCatching {
            s.addSource(geoJsonSource(CHALEUR) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
            s.addLayer(fillLayer(CHALEUR, CHALEUR) { fillColor(Expression.get("couleur")); fillOpacity(Expression.get("opacite")); fillEmissiveStrength(1.0) })
            // lineMetrics : line-progress existe, le dégradé suit la longueur de la ligne.
            s.addSource(geoJsonSource(TRACE) { if (ligne != null) geometry(ligne); lineMetrics(true) })
            s.addLayer(lineLayer(HALO, TRACE) {
                lineColor("#000000"); lineOpacity(0.45); lineWidth(9.0); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND)
            })
            s.addLayer(lineLayer(LIGNE, TRACE) {
                lineColor(PaletteExplorer.CYAN); lineWidth(5.0); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND); lineEmissiveStrength(1.0)
            })
            s.addSource(geoJsonSource(CHOISIE) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
            s.addLayer(lineLayer(CHOISIE, CHOISIE) {
                lineColor(PaletteExplorer.TEXTE); lineOpacity(0.55); lineWidth(10.0); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND); lineEmissiveStrength(1.0)
            })
            s.addSource(geoJsonSource(PORTIONS) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
            s.addLayer(lineLayer(PORTIONS, PORTIONS) {
                lineColor(PaletteExplorer.TEXTE); lineWidth(2.0); lineDasharray(listOf(1.5, 1.5)); lineEmissiveStrength(1.0)
            })
            s.addSource(geoJsonSource(POINTS) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
            s.addLayer(circleLayer(POINTS, POINTS) {
                circleColor(Expression.get("couleur")); circleRadius(Expression.get("rayon"))
                circleStrokeColor(Expression.get("bord")); circleStrokeWidth(2.0); circleEmissiveStrength(1.0)
            })
            s.addLayer(symbolLayer(TEXTES, POINTS) {
                textField(Expression.get("titre")); textSize(10.0)
                textColor(android.graphics.Color.parseColor(PaletteExplorer.FOND)); textEmissiveStrength(1.0)
            })
            s.addSource(geoJsonSource(REPERE) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
            s.addLayer(circleLayer(REPERE, REPERE) {
                circleColor(Expression.get("couleur")); circleRadius(Expression.get("rayon"))
                circleStrokeColor(Expression.get("bord")); circleStrokeWidth(3.0); circleEmissiveStrength(1.0)
            })
        }
        relief(s)
        degrade(s)
        reperes(s)
        repere(s, etat.pointRepere)
    }

    /** Le relief 3D et son exagération (1 à 3) ; jamais sur le fond uni (pas de réseau, pas de relief). */
    private fun relief(s: Style) {
        runCatching {
            if (!uni && etat.options.relief3d) {
                if (!s.styleSourceExists(RELIEF)) s.addSource(rasterDemSource(RELIEF) { url("mapbox://mapbox.mapbox-terrain-dem-v1"); tileSize(514) })
                s.setTerrain(terrain(RELIEF) { exaggeration(etat.options.exageration) })
            } else if (s.styleSourceExists(RELIEF)) {
                s.removeTerrain()
                s.removeStyleSource(RELIEF)
            }
        }
    }

    /** Le dégradé du tracé : la mesure choisie ; pendant le survol, la suite pâle ; dans « Tous mes passages », l'ambre. */
    private fun degrade(s: Style, survolA: Double? = null) {
        val a = etat.arrets
        val e = when {
            etat.passages != null -> Coloration.expression(listOf(Arret(0.0, Coloration.CHAUD), Arret(1.0, Coloration.CHAUD)))
            survolA != null -> Coloration.expression(MesuresSport.parcourus(a, survolA))
            etat.survolActif -> Coloration.expression(MesuresSport.parcourus(a, etat.avanceSurvol))
            a.size >= 2 -> Coloration.expression(a)
            else -> ""
        }
        if (e == degradePose || !s.styleLayerExists(LIGNE)) return
        degradePose = e
        runCatching {
            if (e.isBlank()) s.setStyleLayerProperty(LIGNE, "line-gradient", Value.nullValue())
            else Value.fromJson(e).value?.let { s.setStyleLayerProperty(LIGNE, "line-gradient", it) }
        }
    }

    /** Le départ, les bornes, les photos, les portions, la portion choisie, la chaleur. */
    private fun reperes(s: Style) {
        val p = etat.profil
        val points = ArrayList<Feature>()
        if (etat.passages == null) {
            p?.points?.firstOrNull()?.let { points += point(it.lat, it.lon, PaletteExplorer.VERT, PaletteExplorer.TEXTE, 6.0, "") }
            etat.bornes.forEach { b -> points += point(b.lat, b.lon, PaletteExplorer.TEXTE, PaletteExplorer.FOND, 8.0, b.km.toString()) }
            etat.photos.forEach { ph -> points += point(ph.lat, ph.lon, PaletteExplorer.AMBRE, PaletteExplorer.TEXTE, 7.0, "") }
        }
        val portions = if (p != null && etat.options.portions && etat.passages == null)
            etat.portions.filter { it.sorte == SortePortion.Montee }.map { q -> ligneDe(p.entre(q.debutM, q.finM)) } else emptyList()
        val choisie = etat.pointsPortion.takeIf { it.size >= 2 }?.let { listOf(ligneDe(it)) }.orEmpty()
        val fort = etat.passages != null
        val cases = etat.casesVisibles.map { c ->
            val anneau = listOf(Point.fromLngLat(c.ouest, c.sud), Point.fromLngLat(c.est, c.sud), Point.fromLngLat(c.est, c.nord),
                Point.fromLngLat(c.ouest, c.nord), Point.fromLngLat(c.ouest, c.sud))
            Feature.fromGeometry(Polygon.fromLngLats(listOf(anneau))).apply {
                addStringProperty("couleur", Coloration.hex(c.couleur))
                addNumberProperty("opacite", if (fort) 0.25 + 0.6 * c.intensite else 0.12 + 0.3 * c.intensite)
            }
        }
        runCatching {
            s.getSourceAs<GeoJsonSource>(POINTS)?.featureCollection(FeatureCollection.fromFeatures(points))
            s.getSourceAs<GeoJsonSource>(PORTIONS)?.featureCollection(FeatureCollection.fromFeatures(portions))
            s.getSourceAs<GeoJsonSource>(CHOISIE)?.featureCollection(FeatureCollection.fromFeatures(choisie))
            s.getSourceAs<GeoJsonSource>(CHALEUR)?.featureCollection(FeatureCollection.fromFeatures(cases))
        }
    }

    private fun repere(s: Style, ou: PointGeo?) {
        val f = ou?.let { listOf(point(it.lat, it.lon, PaletteExplorer.ROUGE, PaletteExplorer.TEXTE, 6.0, "")) }.orEmpty()
        runCatching { s.getSourceAs<GeoJsonSource>(REPERE)?.featureCollection(FeatureCollection.fromFeatures(f)) }
    }

    private fun point(lat: Double, lon: Double, couleur: String, bord: String, rayon: Double, titre: String): Feature =
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
            addStringProperty("couleur", couleur); addStringProperty("bord", bord)
            addNumberProperty("rayon", rayon); addStringProperty("titre", titre)
        }

    private fun ligneDe(l: List<PointGeo>): Feature = Feature.fromGeometry(LineString.fromLngLats(l.map { Point.fromLngLat(it.lon, it.lat) }))

    // --- la caméra ---
    private val inclinaison get() = if (etat.options.relief3d) PENCHE else 0.0

    /** Toute la sortie (ou tous les passages), sous le titre et au-dessus du panneau du bas. */
    fun recentre(anime: Boolean = true) {
        val pts = etat.passages?.traces?.flatten()?.takeIf { it.isNotEmpty() } ?: etat.profil?.points?.map { PointGeo(it.lat, it.lon) }.orEmpty()
        cadre(pts, anime)
    }

    private fun cadre(points: List<PointGeo>, anime: Boolean) {
        if (points.isEmpty()) return
        vue.quandMesuree {
            val l = vue.width / densite.toDouble(); val h = vue.height / densite.toDouble()
            val c = Cadrage.camera(points, l, h, MARGES, inclinaison) ?: return@quandMesuree
            val cam = CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(0.0).pitch(inclinaison).build()
            if (anime) carte.easeTo(cam, mapAnimationOptions { duration(700L) }) else carte.setCamera(cam)
        }
    }

    private fun incline(en3d: Boolean) {
        carte.easeTo(CameraOptions.Builder().pitch(if (en3d) PENCHE else 0.0).build(), mapAnimationOptions { duration(600L) })
    }

    // Le survol qui ne reste pas derrière une montagne (CameraDegagee, commun) et le doigt qui y est tenu (DoigtSurvol).
    private var degagee: CameraDegagee? = null
    private val doigt = DoigtSurvol()
    private var doigtPose = false
    /** Un geste vient de finir : l'élan de Mapbox a pu tourner la carte après le lâcher ; relu à l'image suivante. */
    private var relire = false
    private var voulu = Degagement.AUCUN
    private var ecartLisse = 0.0
    /** L'écart d'inclinaison dû au dégagement, lissé (l'inclinaison du survol et du doigt, elle, passe telle quelle). */
    private var ecartInclinaison = 0.0
    private var derniereImage = 0L
    private var derniereVerif = 0L

    /** L'altitude du relief affiché (exagération comprise), null si la tuile n'est pas là ou sans relief. */
    private fun altitude(p: PointGeo): Double? = runCatching { carte.getElevation(Point.fromLngLat(p.lon, p.lat)) }.getOrNull()

    /**
     * La caméra du survol à la fraction [f] de la distance (images clés de commun : Survol). Toutes les [VERIF_MS], on
     * regarde si le relief cache le point ; l'écart de cap ou l'inclinaison voulus sont rejoints en douceur (lissage
     * de commun). Ce que le doigt a tourné, penché ou pincé pendant la lecture est gardé.
     */
    private fun camera(f: Double) {
        val c = etat.survol?.camera(f) ?: return
        val maintenant = SystemClock.uptimeMillis()
        if (!survolVu) {
            // Une nouvelle lecture : on repart du cap du survol, sans geste.
            degagee = null // faite à la première vérification, quand la vue a sa taille
            doigt.oublie()
            voulu = Degagement.AUCUN
            ecartLisse = 0.0
            ecartInclinaison = 0.0
            derniereImage = maintenant
            derniereVerif = 0L
        }
        survolVu = true
        if (doigtPose || relire) carte.cameraState.let { doigt.lit(it.bearing, it.pitch, it.zoom) }
        relire = false
        val (cap, inc, zoom) = doigt.applique(c.cap, c.inclinaison, c.zoom)
        if (etat.options.relief3d && !uni && maintenant - derniereVerif >= VERIF_MS && vue.height > 0) {
            derniereVerif = maintenant
            val d = degagee ?: CameraDegagee(vue.height / densite.toDouble()).also { degagee = it }
            voulu = d.verifie(::altitude, c.copy(cap = cap, inclinaison = inc, zoom = zoom))
        }
        val dt = (maintenant - derniereImage).coerceIn(0L, 500L)
        derniereImage = maintenant
        ecartLisse = CameraDegagee.lisseCap(ecartLisse, voulu.ecartCap, dt)
        ecartInclinaison = CameraDegagee.lisse(ecartInclinaison, voulu.inclinaison?.let { minOf(it, inc) - inc } ?: 0.0, dt)
        val capPose = cap + ecartLisse
        val incPose = (inc + ecartInclinaison).coerceIn(0.0, 85.0)
        carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(c.lon, c.lat)).zoom(zoom).bearing(capPose).pitch(incPose).build())
        doigt.pose(capPose, incPose, zoom)
    }

    /**
     * Le doigt pendant le survol : tant qu'il tourne, penche ou pince, chaque image lit ce qu'il a changé ; à la fin du
     * geste aussi (en pause, aucune image ne passe). Hors geste, rien n'est lu : la carte qui retouche d'elle-même la
     * caméra (le relief) ne dérive pas.
     */
    private fun ecouteDoigt() {
        fun debut() { doigtPose = true }
        fun fin() {
            // DoigtSurvol.lit garde ce qui est lu comme référence : un second geste de la même pause compte aussi.
            if (survolVu) { carte.cameraState.let { doigt.lit(it.bearing, it.pitch, it.zoom) }; relire = true }
            doigtPose = false
        }
        vue.gestures.addOnRotateListener(object : OnRotateListener {
            override fun onRotateBegin(detector: RotateGestureDetector) = debut()
            override fun onRotate(detector: RotateGestureDetector) {}
            override fun onRotateEnd(detector: RotateGestureDetector) = fin()
        })
        vue.gestures.addOnShoveListener(object : OnShoveListener {
            override fun onShoveBegin(detector: ShoveGestureDetector) = debut()
            override fun onShove(detector: ShoveGestureDetector) {}
            override fun onShoveEnd(detector: ShoveGestureDetector) = fin()
        })
        vue.gestures.addOnScaleListener(object : OnScaleListener {
            override fun onScaleBegin(detector: StandardScaleGestureDetector) = debut()
            override fun onScale(detector: StandardScaleGestureDetector) {}
            override fun onScaleEnd(detector: StandardScaleGestureDetector) = fin()
        })
    }

    // --- le doigt ---
    /**
     * Toucher la carte : une photo l'ouvre ; le tracé place le repère sur le profil ; ailleurs, le repère s'efface.
     * Pendant le survol, toucher met en pause (ou reprend). Le seuil suit le zoom (Geo.metresParPixel, commun).
     */
    private fun touche(p: Point) {
        if (etat.survolActif) { etat.survolPause = !etat.survolPause; return }
        val lat = p.latitude(); val lon = p.longitude()
        val seuil = DOIGT_DP * densite * Geo.metresParPixel(lat, carte.cameraState.zoom)
        val photo = etat.photos.minByOrNull { Geodesie.distance(PointGeo(lat, lon), PointGeo(it.lat, it.lon)) }
            ?.takeIf { Geodesie.distance(PointGeo(lat, lon), PointGeo(it.lat, it.lon)) <= seuil }
        if (photo != null && etat.passages == null) { etat.photoOuverte = photo.photo.id; return }
        val q = etat.profil?.touche(lat, lon, seuil)
        if (q != null && etat.passages == null) etat.toucheCarte(q.lat, q.lon) else etat.effaceRepere()
    }

    // --- la vidéo du survol ---
    /**
     * L'image de la vidéo à la fraction [f] : la caméra du survol posée, la suite du tracé pâle, le point au bon endroit ;
     * on attend que la carte ait fini de dessiner (2 s au plus), puis on copie la surface de la carte.
     */
    suspend fun imageSurvol(f: Double): Bitmap? {
        val s = style ?: return null
        val c = etat.survol?.camera(f) ?: return null
        degrade(s, f)
        repere(s, PointGeo(c.lat, c.lon))
        val attente = CompletableDeferred<Unit>()
        inactif = attente
        carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(c.lon, c.lat)).zoom(c.zoom).bearing(c.cap).pitch(c.inclinaison).build())
        withTimeoutOrNull(2_000) { attente.await() }
        inactif = null
        delay(20)
        return copie()
    }

    /** La vidéo est finie : le tracé, le repère et la caméra reviennent à l'état de l'écran. */
    fun finVideo() {
        style?.let { s -> degradePose = null; degrade(s); repere(s, etat.pointRepere) }
        recentre(anime = false)
    }

    private suspend fun copie(): Bitmap? {
        cherche(vue, TextureView::class.java)?.let { return it.bitmap }
        val sv = cherche(vue, SurfaceView::class.java) ?: return null
        if (sv.width <= 0 || sv.height <= 0) return null
        val b = capture?.takeIf { it.width == sv.width && it.height == sv.height }
            ?: Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888).also { capture = it }
        return suspendCancellableCoroutine { k ->
            PixelCopy.request(sv, b, { r -> if (k.isActive) k.resume(if (r == PixelCopy.SUCCESS) b else null) }, Handler(Looper.getMainLooper()))
        }
    }

    /** La vue de dessin de la carte (une SurfaceView, ou une TextureView), cherchée parmi les enfants de la MapView. */
    private fun <T : View> cherche(v: View, sorte: Class<T>): T? {
        if (sorte.isInstance(v)) return sorte.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) cherche(v.getChildAt(i), sorte)?.let { return it }
        return null
    }

    fun ferme() {
        capture = null
    }

    private companion object {
        const val CHALEUR = "igor-sport-chaleur"
        const val TRACE = "igor-sport-trace"
        const val HALO = "igor-sport-halo"
        const val LIGNE = "igor-sport-ligne"
        const val CHOISIE = "igor-sport-choisie"
        const val PORTIONS = "igor-sport-portions"
        const val POINTS = "igor-sport-points"
        const val TEXTES = "igor-sport-textes"
        const val REPERE = "igor-sport-repere"
        const val RELIEF = "igor-sport-relief"
        /** L'inclinaison en 3D (la carte s'ouvre en 3D, croquis 95). */
        const val PENCHE = 55.0
        /** Tous les combien (ms) le survol regarde si le relief cache le point. */
        const val VERIF_MS = 500L
        /** La place du doigt, en dp. */
        const val DOIGT_DP = 28.0
        /** La place de l'interface : le titre en haut, les boutons à droite, le panneau en bas (dp). */
        val MARGES = MargesCadre(haut = 110, droite = 72, bas = 300, gauche = 24)
        /** Le fond uni, sans réseau : la couleur du fond d'Igor. */
        val STYLE_UNI = """{"version":8,"name":"Igor uni","sources":{},"layers":[{"id":"fond","type":"background","paint":{"background-color":"${PaletteExplorer.FOND}"}}]}"""
    }
}
