package work.igor.explorer

import android.content.Context
import android.view.View
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.mapbox.android.gestures.MoveGestureDetector
import com.mapbox.android.gestures.RotateGestureDetector
import com.mapbox.android.gestures.StandardScaleGestureDetector
import com.mapbox.common.MapboxOptions
import com.mapbox.geojson.Feature
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.CustomLayerHost
import com.mapbox.maps.CustomLayerRenderParameters
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.ScreenCoordinate
import com.mapbox.maps.SourceQueryOptions
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.CustomLayer
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.addLayerBelow
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.OnMoveListener
import com.mapbox.maps.plugin.gestures.OnRotateListener
import com.mapbox.maps.plugin.gestures.OnScaleListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.PoisMapbox
import work.igor.commun.explorer.bloc.CameraBloc
import work.igor.commun.explorer.bloc.CleTuile
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.MargesVue
import work.igor.commun.explorer.bloc.Mercator
import work.igor.commun.explorer.bloc.NomCarte
import work.igor.commun.explorer.bloc.StyleBloc
import work.igor.commun.explorer.bloc.VueBloc
import work.igor.explorer.ecrans.bloc.AspectBloc
import work.igor.explorer.ecrans.bloc.CameraCouche
import work.igor.explorer.ecrans.bloc.DessinBloc
import work.igor.explorer.ecrans.bloc.DoigtBloc
import work.igor.explorer.ecrans.bloc.EcouteurBloc
import work.igor.explorer.ecrans.bloc.EtatMaquette
import work.igor.explorer.ecrans.bloc.GlAndroid
import work.igor.explorer.ecrans.bloc.MagasinBatiments
import work.igor.explorer.ecrans.bloc.MiniBloc
import work.igor.explorer.ecrans.bloc.MoteurBloc

/*
 * La maquette de la ville (croquis 200) dans la carte de Mapbox. Ici, le moins possible : la couche dessinée, la caméra lue et
 * posée, les gestes, les tuiles. Les règles sont dans PiloteBloc et CameraBloc, le dessin dans DessinBloc, tous essayés.
 *
 * Tout échec (le moteur refuse la couche, le pilote graphique refuse un programme) rend la carte plein écran d'avant
 * (EtatMaquette.REFUSEE). Écrit sans pouvoir être construit ici, contre la documentation du SDK 11.36.0 : à essayer sur
 * l'appareil.
 */

/** La couche du bloc : Mapbox l'appelle sur son fil de dessin. Rien ne sort jamais en exception vers lui. */
internal class CoucheBloc(
    private val magasin: MagasinBatiments, private val coteFerme: Double, private val epaisseur: Double, private val transparent: Boolean,
    private val redessine: () -> Unit, private val refuse: () -> Unit,
) : CustomLayerHost {
    @Volatile var aspect = AspectBloc(FormeBloc(0.0, 0.0, 1.0))
    private val guichet = magasin.guichet(redessine)
    private var dessin: DessinBloc? = null
    private var casse = false

    private inline fun essaie(quoi: () -> Unit) {
        if (casse) return
        try { quoi() } catch (_: Exception) { casse = true; refuse() }
    }

    override fun initialize() = essaie { dessin = DessinBloc(GlAndroid, guichet, coteFerme, epaisseur, transparent).also { it.prepare() } }

    override fun render(parameters: CustomLayerRenderParameters) = essaie {
        val d = dessin ?: return@essaie
        val c = CameraCouche(DoubleArray(16).also { m -> parameters.projectionMatrixArray.forEachIndexed { i, v -> if (i < 16) m[i] = v } },
            parameters.latitude, parameters.longitude, parameters.zoom, parameters.bearing, parameters.pitch, parameters.width, parameters.height)
        if (d.dessine(c, aspect)) redessine()
    }

    override fun contextLost() { dessin?.perdu(); dessin = null; guichet.recommence() }
    override fun deinitialize() { runCatching { dessin?.libere() }; dessin = null; guichet.recommence() }
    /** La couche ne servira plus : ses tuiles ne sont plus demandées. */
    fun ferme() = guichet.ferme()
}

internal class BlocMapbox(private val carteVue: MapView, private val densite: Float, portee: CoroutineScope, private val hote: Hote) : MoteurBloc {
    /** Ce que la carte d'Explorer fait quand le bloc change. */
    interface Hote {
        /** Un écran mène le bloc, ou plus aucun ; ou la maquette est refusée : le bon style, les bons gestes. */
        fun blocChange()
        /** Le guidage prend ou rend la caméra ; ses marges ont changé. */
        fun enRouteChange()
        /** Le carré s'est ouvert ou fermé, ou la carte s'est posée : les points d'Igor à montrer ont changé. */
        fun carreChange()
        /** Le doigt a pris la carte. */
        fun doigtPose()
    }

    private val carte get() = carteVue.mapboxMap
    override val etat = mutableStateOf(EtatMaquette.ATTENTE)
    private val vueDessinee = mutableStateOf<VueBloc?>(null)
    override val vue: State<VueBloc?> get() = vueDessinee
    private var ecouteur: EcouteurBloc? = null
    override val mene get() = ecouteur != null && etat.value != EtatMaquette.REFUSEE
    /** En route : la place de l'interface autour de la flèche, en dp ; null : le bloc mène la caméra. */
    var enRoute: MargesVue? = null; private set
    /** Le bloc mène la caméra : hors guidage. */
    val confie get() = mene && enRoute == null
    private var enPose = false
    private var tenus = 0
    private var fermee = false
    private var couche: CoucheBloc? = null
    private var aspect = AspectBloc(FormeBloc(0.0, 0.0, 1.0))
    private val magasin = MagasinBatiments(portee, ::telecharge, File(carteVue.context.cacheDir, "bloc-batiments"))
    private val repeins = Runnable { if (!fermee) runCatching { carte.triggerRepaint() } }

    init {
        carteVue.gestures.addOnMoveListener(object : OnMoveListener {
            override fun onMoveBegin(detector: MoveGestureDetector) = tient(DoigtBloc.GLISSE)
            override fun onMove(detector: MoveGestureDetector) = false
            override fun onMoveEnd(detector: MoveGestureDetector) = lache()
        })
        carteVue.gestures.addOnScaleListener(object : OnScaleListener {
            override fun onScaleBegin(detector: StandardScaleGestureDetector) = tient(DoigtBloc.PINCE)
            override fun onScale(detector: StandardScaleGestureDetector) {}
            override fun onScaleEnd(detector: StandardScaleGestureDetector) = lache()
        })
        carteVue.gestures.addOnRotateListener(object : OnRotateListener {
            override fun onRotateBegin(detector: RotateGestureDetector) = tient(DoigtBloc.GLISSE)
            override fun onRotate(detector: RotateGestureDetector) {}
            override fun onRotateEnd(detector: RotateGestureDetector) = lache()
        })
    }

    private fun tient(d: DoigtBloc) { tenus++; if (confie) { hote.doigtPose(); ecouteur?.doigt(d) } }
    private fun lache() { tenus = (tenus - 1).coerceAtLeast(0); if (tenus == 0 && confie) ecouteur?.doigt(DoigtBloc.LACHE) }

    // --- ce que CarteMapbox raconte ---
    fun cameraBougee() { if (confie && !enPose) ecouteur?.cameraBougee() }
    fun imageDessinee() { if (mene) lis()?.let { if (it != vueDessinee.value) vueDessinee.value = it } }
    fun repos() { if (confie) { ecouteur?.repos(); hote.carreChange() } }
    fun nord() { ecouteur?.nord() }
    fun vue3d(oui: Boolean) { ecouteur?.vue3d(oui) }
    /** Un toucher sur la carte ; vrai : un nom du bloc était dessous. */
    fun touche(p: ScreenCoordinate) = confie && ecouteur?.touche(p.x / densite, p.y / densite) == true
    fun va(p: PointGeo, zoom: Double?) { ecouteur?.va(p, zoom) }
    fun cadre(l: List<PointGeo>) { ecouteur?.cadre(l) }
    /** Ce point d'Igor est-il sur le bloc ? Toujours vrai quand le carré dépasse de l'écran. */
    fun surLeCarre(p: PointGeo): Boolean {
        if (!confie || aspect.forme.part > .5) return true
        val v = lis() ?: return true
        val demi = aspect.forme.cote(v.largeur, v.hauteur) / 2 * Mercator.point(v.zoom) / Mercator.metre(v.centre.lat)
        val (e, n) = v.ecart(p)
        return kotlin.math.abs(e) < demi && kotlin.math.abs(n) < demi
    }

    /** Le style de la maquette est chargé : la couche des bâtiments, sous tout ce qu'Igor pose. */
    fun pose(s: Style, sous: String?) {
        couche?.ferme()
        val c = CoucheBloc(magasin, FormeBloc.COTE, FormeBloc.EPAISSEUR, false, ::redessine) { carteVue.post { refuse() } }
        c.aspect = aspect
        try {
            // Les noms de la carte (quartiers, villes) gardés chargés, sans rien dessiner, comme les lieux.
            for (v in listOf(VEILLE_NOMS, VEILLE_LIEUX)) com.mapbox.bindgen.Value.fromJson(v).value?.let { s.addStyleLayer(it, null) }
            val l = CustomLayer(COUCHE, c)
            if (sous != null && s.styleLayerExists(sous)) s.addLayerBelow(l, sous) else s.addLayer(l)
            couche = c
            etat.value = EtatMaquette.PRETE
        } catch (_: Exception) { carteVue.post { refuse() } }
    }

    /** La maquette ne se fera pas ici : la carte d'avant, jusqu'à la prochaine ouverture d'Explorer. */
    fun refuse() {
        if (etat.value == EtatMaquette.REFUSEE || fermee) return
        etat.value = EtatMaquette.REFUSEE
        runCatching { carte.style?.removeStyleLayer(COUCHE) }
        couche?.ferme(); couche = null; enRoute = null
        hote.blocChange()
    }

    fun ferme() { fermee = true; couche?.ferme(); couche = null }
    private fun redessine() { carteVue.removeCallbacks(repeins); carteVue.post(repeins) }

    // --- ce que le pilote demande ---
    override fun lis(): VueBloc? {
        if (carteVue.width <= 0 || carteVue.height <= 0) return null
        val c = carte.cameraState; val p = c.padding
        return VueBloc(PointGeo(c.center.latitude(), c.center.longitude()), c.zoom, c.bearing, c.pitch, carteVue.width / densite.toDouble(), carteVue.height / densite.toDouble(),
            MargesVue(p.top / densite, p.bottom / densite, p.left / densite, p.right / densite))
    }

    override fun aspect(a: AspectBloc) {
        val avant = aspect.forme.part > .5
        aspect = a; couche?.aspect = a
        redessine()
        if (avant != (a.forme.part > .5)) hote.carreChange()
    }

    override fun pose(centre: PointGeo?, zoom: Double?, cap: Double?, pente: Double?, marges: MargesVue?) {
        val o = CameraOptions.Builder()
        centre?.let { o.center(Point.fromLngLat(it.lon, it.lat)) }
        zoom?.let { o.zoom(it) }; cap?.let { o.bearing(it) }; pente?.let { o.pitch(it) }
        marges?.let { o.padding(EdgeInsets(it.haut * densite, it.gauche * densite, it.bas * densite, it.droite * densite)) }
        enPose = true
        try { carte.setCamera(o.build()) } finally { enPose = false }
    }

    override fun margesEnRoute(m: MargesVue?) { if (enRoute != m) { enRoute = m; hote.enRouteChange() } }

    override fun ecouteur(e: EcouteurBloc?) {
        ecouteur = e
        // L'écran peut partir et revenir aussitôt (pli, retour du mode Sport) : le style ne change que si cela dure.
        if (e == null) carteVue.postDelayed({ if (!fermee && ecouteur == null) { enRoute = null; hote.blocChange() } }, 300L) else hote.blocChange()
    }

    // --- les lieux et les noms des tuiles chargées ---
    private suspend fun <T> cherche(source: String, lit: (Feature, PointGeo) -> T?): List<T> = suspendCancellableCoroutine { suite ->
        fun rends(l: List<T>) { if (suite.isActive) suite.resume(l) }
        runCatching {
            carte.querySourceFeatures(Epingles.SOURCE_MAPBOX, SourceQueryOptions(listOf(source), Expression.literal(true))) { r ->
                rends(runCatching {
                    r.value.orEmpty().mapNotNull { q ->
                        val f = q.queriedFeature.feature
                        (f.geometry() as? Point)?.let { lit(f, PointGeo(it.latitude(), it.longitude())) }
                    }
                }.getOrDefault(emptyList()))
            }
        }.onFailure { rends(emptyList()) }
    }

    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()
    private fun nombre(f: Feature, nom: String): Int = runCatching { f.getNumberProperty(nom)?.toInt() }.getOrNull() ?: 9

    override suspend fun lieux(): List<Lieu> {
        val vus = HashSet<String>()
        return cherche("poi_label") { f, p -> PoisMapbox.deSource(texte(f, "name_fr"), texte(f, "name"), texte(f, "maki"), texte(f, "class"), p)?.copy(rang = nombre(f, "filterrank"))?.takeIf { vus.add(it.id) } }
    }

    override suspend fun noms(): List<NomCarte> {
        val vus = HashSet<Pair<String, Int>>()
        return cherche("place_label") { f, p ->
            val nom = texte(f, "name_fr")?.takeIf { it.isNotBlank() } ?: texte(f, "name")?.takeIf { it.isNotBlank() } ?: return@cherche null
            NomCarte(nom, p, texte(f, "class").orEmpty(), texte(f, "type").orEmpty(), nombre(f, "symbolrank"), texte(f, "iso_3166_1").orEmpty()).takeIf { vus.add(nom to (p.lat * 20).toInt()) }
        }
    }

    override fun mini(contexte: Context): MiniBloc? = runCatching { MiniMapbox(contexte, magasin) }.getOrNull()

    /**
     * Une tuile de bâtiments, lue chez Mapbox avec le jeton public que le SDK a déjà en mémoire (jamais écrit, ni dans un
     * journal ni dans une erreur). Vide : la mer, un désert ; null : pas de réponse.
     */
    private suspend fun telecharge(k: CleTuile): ByteArray? {
        val jeton = MapboxOptions.accessToken.takeIf { it.startsWith("pk.") } ?: return null
        val c = try { URL("https://api.mapbox.com/v4/mapbox.mapbox-streets-v8/15/${k.x}/${k.y}.mvt?access_token=$jeton").openConnection() as HttpURLConnection } catch (_: Exception) { return null }
        return try {
            c.connectTimeout = 8_000; c.readTimeout = 12_000; c.instanceFollowRedirects = false; c.useCaches = false
            when (c.responseCode) {
                200 -> c.inputStream.use { i ->
                    val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16_384)
                    while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > OCTETS_MAX) return null }
                    o.toByteArray()
                }
                204, 404 -> ByteArray(0)
                else -> null
            }
        } catch (_: Exception) { null } finally { c.disconnect() }
    }

    companion object {
        const val COUCHE = "bloc-batiments"
        private const val OCTETS_MAX = 4 * 1024 * 1024
        private const val VEILLE_NOMS = """{"id":"bloc-veille-noms","type":"circle","source":"${Epingles.SOURCE_MAPBOX}","source-layer":"place_label","paint":{"circle-radius":1,"circle-opacity":0}}"""
        private const val VEILLE_LIEUX = """{"id":"bloc-veille-lieux","type":"circle","source":"${Epingles.SOURCE_MAPBOX}","source-layer":"poi_label","minzoom":13,"paint":{"circle-radius":1,"circle-opacity":0}}"""
    }
}

/**
 * Le petit bloc d'une fiche : une seconde carte, minuscule et sans gestes, sur une TextureView (la fiche se voit autour du
 * bloc : DessinBloc y efface la carte). Elle partage les bâtiments déjà montés.
 */
private class MiniMapbox(contexte: Context, magasin: MagasinBatiments) : MiniBloc {
    private val densite = contexte.resources.displayMetrics.density
    private val carteVue = MapView(contexte, MapInitOptions(contexte, textureView = true, styleUri = null))
    override val vue: View get() = carteVue
    private var fermee = false
    private val repeins = Runnable { if (!fermee) runCatching { carteVue.mapboxMap.triggerRepaint() } }
    private val couche = CoucheBloc(magasin, 122.0, 26.0, true, { carteVue.removeCallbacks(repeins); carteVue.post(repeins) }) { carteVue.post { carteVue.visibility = View.INVISIBLE } }

    init {
        carteVue.logo.enabled = false; carteVue.attribution.enabled = false; carteVue.scalebar.enabled = false; carteVue.compass.enabled = false
        carteVue.gestures.let { g -> g.scrollEnabled = false; g.pinchToZoomEnabled = false; g.rotateEnabled = false; g.pitchEnabled = false; g.doubleTapToZoomInEnabled = false; g.doubleTouchToZoomOutEnabled = false; g.quickZoomEnabled = false }
        carteVue.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // Rien ne se voit avant que le bloc soit dessiné.
        carteVue.alpha = 0f
        carteVue.mapboxMap.loadStyle(StyleBloc.JSON) { s ->
            runCatching { s.addLayer(CustomLayer(BlocMapbox.COUCHE, couche)) }.onSuccess { carteVue.animate().alpha(1f).setDuration(250L).start() }
        }
    }

    override fun montre(p: PointGeo, rouge: Int, vert: Int, bleu: Int) {
        couche.aspect = AspectBloc(FormeBloc(0.0, 0.0, 1.0), listOf(p), rouge, vert, bleu)
        carteVue.mapboxMap.setCamera(CameraOptions.Builder().center(Point.fromLngLat(p.lon, p.lat)).zoom(15.1).pitch(54.0).build())
        // Il se présente en tournant (croquis 200), sauf animations coupées.
        arrivee?.cancel()
        val anime = android.animation.ValueAnimator.areAnimatorsEnabled()
        arrivee = android.animation.ValueAnimator.ofFloat(if (anime) -95f else CameraBloc.CAP.toFloat(), CameraBloc.CAP.toFloat()).apply {
            duration = 1_400L; interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { v -> if (!fermee) cap((v.animatedValue as Float).toDouble()) }
            start()
        }
    }
    private var arrivee: android.animation.ValueAnimator? = null
    private fun cap(degres: Double) = carteVue.mapboxMap.setCamera(CameraOptions.Builder().bearing(degres).build())

    override fun tourne(degres: Double) { arrivee?.cancel(); carteVue.mapboxMap.let { it.setCamera(CameraOptions.Builder().bearing(it.cameraState.bearing + degres).build()) } }

    override fun ferme() { fermee = true; arrivee?.cancel(); couche.ferme() }
}
