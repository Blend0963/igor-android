package work.igor.explorer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.graphics.asAndroidPath
import com.mapbox.bindgen.Value
import com.mapbox.android.gestures.ShoveGestureDetector
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.ClickInteraction
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapLoadingErrorType
import com.mapbox.maps.MapboxExperimental
import com.mapbox.maps.MapView
import com.mapbox.maps.RenderedQueryGeometry
import com.mapbox.maps.RenderedQueryOptions
import com.mapbox.maps.ScreenCoordinate
import com.mapbox.maps.SourceQueryOptions
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.circleLayer
import com.mapbox.maps.extension.style.layers.generated.fillLayer
import com.mapbox.maps.extension.style.layers.generated.hillshadeLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.generated.symbolLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.extension.style.sources.generated.rasterDemSource
import com.mapbox.maps.extension.style.sources.generated.vectorSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.extension.style.terrain.generated.terrain
import com.mapbox.maps.extension.style.terrain.generated.setTerrain
import com.mapbox.maps.extension.style.terrain.generated.removeTerrain
import com.mapbox.maps.ImageHolder
import com.mapbox.maps.plugin.LocationPuck2D
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.animation.flyTo
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.OnShoveListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.maps.plugin.viewport.ViewportStatus
import com.mapbox.maps.plugin.viewport.ViewportStatusObserver
import com.mapbox.maps.plugin.viewport.data.DefaultViewportTransitionOptions
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateBearing
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateOptions
import com.mapbox.maps.plugin.viewport.viewport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import work.igor.commun.explorer.Calque
import work.igor.explorer.ecrans.carte.ZoomJonction
import work.igor.commun.explorer.CalquesPoints
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.ModeSport
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.LieuxEnRoute
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Inclinaison
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.guidage.RognageTrace
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.PoisMapbox
import work.igor.commun.explorer.StylesCarte
import work.igor.commun.explorer.guidage.DegradeTrafic
import work.igor.commun.explorer.guidage.LargeurTrace
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.FlechePosition
import work.igor.explorer.ecrans.carte.PointPosition
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.ui.DessinPlaque
import work.igor.commun.explorer.PlaqueArret
import work.igor.commun.explorer.PlaquesArrets
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.carte.ZoneCarte
import work.igor.explorer.ecrans.ui.ImagesCarte
import work.igor.explorer.ecrans.carte.VueDepartsSport
import work.igor.explorer.ecrans.ui.Pictos

/**
 * La Carte d'Explorer sur le moteur de Mapbox (Maps SDK v11). Le plus mince possible : les décisions (palette,
 * styles des autres fonds, éclairage, réglages) sont dans `commun` et `explorer-ecrans` ; ici, seulement les appels
 * au moteur.
 *
 * - Mapbox Standard seul (croquis 119, PaletteExplorer.configStandard) : sa lumière selon le soleil, le thème « faded »
 *   le jour et l'aube, le thème par défaut au crépuscule et la nuit ; changer de lumière ne recharge pas le style. Les
 *   lieux sont les épingles d'Igor ([fond]) : les étiquettes de lieux de Mapbox ne sont jamais montrées. La vue
 *   satellite (Calques) charge Mapbox Standard Satellite à la place (StylesCarte.mapbox), de la même famille : la même
 *   lumière, les mêmes réglages ; tout ce qu'Igor a posé est remis, comme à chaque chargement de style.
 * - La flèche du guidage est debout face à l'écran (croquis 120) : une image posée sur la carte au point de la position
 *   ([flecheDebout]), et non plus l'image du repère de Mapbox, couchée sur la route.
 * - Secours : si le style de Mapbox ne se charge pas (jeton refusé, Mapbox injoignable), la carte d'Igor servie par
 *   igor-geo (spare), par la porte signée du site (SignatureSite, posée seulement alors), jusqu'à la fermeture.
 * - Comme la carte du site : les lieux de Mapbox redessinés en épingles d'Igor ([fond], les calques décrits en JSON
 *   par `commun` : Epingles, CalquesPoints), la vue qui se penche seule selon le zoom ([Inclinaison]), les lieux des
 *   tuiles chargées pour « Autour de moi » ([lieuxAutour]).
 * - Points, lignes, zones : une source GeoJSON par couche et par sorte, et leurs calques, créés une fois par style
 *   (dans l'ordre de [Couche]), puis mis à jour par setData ; ce qui a été montré est gardé et remis après un
 *   changement de style.
 *
 * Écrit sans pouvoir être construit ici (le moteur ne se télécharge qu'avec le jeton de GitHub Actions) : à essayer
 * sur l'appareil.
 */
class CarteMapbox(
    context: Context,
    private val geo: Geo?,
    private val scope: CoroutineScope,
    /** Faux pour Igor Sport : rien n'y est en verre, copier et flouter la carte huit fois par seconde ne servait à rien (23 décembre). */
    private val avecReflet: Boolean = true,
    /** Explorer sur le téléphone : la maquette de la ville (croquis 200), si un écran la demande et que l'appareil la dessine. */
    avecBloc: Boolean = false,
) : Carte {
    val vue: MapView = MapView(context, MapInitOptions(context, styleUri = null))
    private val carte get() = vue.mapboxMap
    private val densite = context.resources.displayMetrics.density

    /** Le flou derrière le verre posé sur la carte (croquis 175) : une copie réduite et floutée de la carte (RefletMapbox). */
    private val refletDeCarte = RefletMapbox(vue, densite)
    override val reflet: androidx.compose.runtime.State<work.igor.explorer.ecrans.carte.RefletCarte?> get() = refletDeCarte.reflet

    /**
     * La flèche du guidage, debout face à l'écran (croquis 120) : l'image du repère de Mapbox est couchée sur la route,
     * et la perspective de la carte penchée l'écrasait en fine virgule. Ici, une image posée sur la carte (une vue fille
     * du MapView, qui ne prend aucun toucher), placée à chaque image au point écran de la position
     * (pixelForCoordinate) et tournée du cap moins l'orientation de la carte (en route : droite). Le repère de Mapbox
     * reste là, transparent, pour que la caméra le suive.
     */
    private val coteFleche = FlechePosition.COTE_DP * densite
    private val flecheDebout = ImageView(context).apply {
        setImageBitmap(FlechePosition.image(densite))
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = View.GONE
    }
    /** Où la flèche est montrée (le point et le cap de la dernière image du repère). */
    private var pointFleche: PointGeo? = null
    private var capFleche: Double? = null

    private var ecouteur: EcouteurCarte? = null

    /** La maquette (BlocMapbox) ; tant qu'aucun écran ne l'écoute, cette carte est celle d'avant, en tout. */
    private val maquette: BlocMapbox? = if (!avecBloc) null else BlocMapbox(vue, densite, object : BlocMapbox.Hote {
        override fun blocChange() = changeDeMaquette()
        override fun enRouteChange() = changeDeRoute()
        override fun carreChange() = remontrePoints()
        override fun doigtPose() { suiviVoulu = false; ecouteur?.cameraBougee(camera(), true) }
    })
    override val bloc: work.igor.explorer.ecrans.bloc.MoteurBloc? get() = maquette
    /** Le bloc mène la caméra (hors guidage) : les cadrages demandés lui sont confiés. */
    private val confie get() = maquette?.confie == true
    /** Le suivi demandé pendant que le bloc mène : repris au départ du guidage. */
    private var suiviVoulu = false
    private var rotationVoulue = true
    /** Le style chargé est celui de la maquette. */
    private var enMaquette = false
    /** Les points posés sur le bloc, par couche : on ne les repose que s'ils changent. */
    private val poses = mutableMapOf<Couche, List<PointCarte>>()
    private var style: Style? = null
    /** Le style de Mapbox chargé (ou en train de l'être) : Standard ou Standard Satellite ; null : aucun encore. */
    private var styleMapbox: String? = null
    /** La vue satellite (Calques). */
    private var satellite = false
    /** Mapbox n'a pas chargé : la carte de secours d'Igor (spare), jusqu'à la fermeture ; et son éclairage chargé (clair ?). */
    private var secours = false
    private var secoursClair: Boolean? = null
    private var eclairage: Eclairage = Eclairage.NUIT
    private var calques: Set<Calque> = emptySet()
    /** 2D ou 3D selon le zoom, et ce que l'utilisateur tient lui-même (le bouton, deux doigts). */
    private val inclinaison = Inclinaison()
    /** Le zoom de jonction (croquis 86) : déclaré avant init, qui y branche les gestes. */
    private val jonction = CameraJonction(vue)
    /** Deux doigts penchent la carte en ce moment : la loi du zoom attend. */
    private var penchage = false
    private var enReglage = false
    private var dernierZoom = Double.NaN
    /** Les lieux du fond : les familles éteintes, un trajet en voiture, les pastilles des lignes dessinées. */
    private var eteintes: Set<Famille> = emptySet()
    private var enVoiture = false
    /** En route (LieuxEnRoute) : les lieux de la voiture seuls, à tout zoom, jamais cachés. */
    private var enRoute = false
    /** Les carreaux de zoom 11 où igor-geo dessine ses stations : les arrêts de Mapbox s'y effacent (croquis 159). */
    private var couverts: Set<String> = emptySet()
    /** La police des plaques d'arrêts (Barlow), lue une fois. */
    private val policePlaques by lazy { DessinPlaque.police(context) }
    private var suivi = false
    private var orientation = Orientation.ROUTE
    private val points = mutableMapOf<Couche, List<PointCarte>>()
    private val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    /** Le guidage pâli sous la flèche (Carte.avance) : où le guidage dit la flèche (m), où elle est montrée à cette image (m), et le tracé mesuré (RognageTrace), par couche. */
    private val avancees = mutableMapOf<Couche, Double>()
    private val vus = mutableMapOf<Couche, Double>()
    private val rognages = mutableMapOf<Couche, RognageTrace>()
    private val fractionsPosees = mutableMapOf<Couche, Double>()
    /** La dernière image où la flèche montrée a été portée sur le tracé. */
    private var imageVue = 0L
    private val zones = mutableMapOf<Couche, ZoneCarte?>()
    private val images = mutableSetOf<String>()
    private var dernierePosition = 0L
    /** La signature posée par cette carte (SignatureSite), tant que le fond ou les tuiles d'Igor Sport passent par le site. */
    private var signature: SignatureSite? = null
    private var signeFond = false
    private var signeSport = false
    /** Les départs de la carte Igor Sport (croquis 156), dans leur propre fichier. */
    private val departs = DepartsSportMapbox(densite)

    init {
        vue.addView(flecheDebout, FrameLayout.LayoutParams(coteFleche.toInt(), coteFleche.toInt()))
        // Avant la première position : la France entière.
        carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(2.4, 46.6)).zoom(5.0).build())
        // Ni marque Mapbox, ni « i », ni échelle, ni boussole de Mapbox (choix de l'utilisateur, comme sur le site).
        vue.logo.enabled = false
        vue.attribution.enabled = false
        vue.scalebar.enabled = false
        vue.compass.enabled = false
        vue.gestures.addOnMapClickListener { p -> touche(p, long = false); true }
        vue.gestures.addOnMapLongClickListener { p -> touche(p, long = true); true }
        // Le doigt sur la carte arrête le suivi (l'état le sait par cameraBougee).
        vue.viewport.addStatusObserver(ViewportStatusObserver { _, to, raison ->
            if (to == ViewportStatus.Idle && raison.toString().contains("USER", ignoreCase = true)) {
                suivi = false
                ecouteur?.cameraBougee(camera(), true)
            }
        })
        carte.subscribeMapIdle { ecouteur?.cameraBougee(camera(), false); maquette?.repos() }
        // Les épingles des groupes de départs (Igor Sport) : dessinées quand le moteur en demande une.
        carte.subscribeStyleImageMissing { e -> style?.let { departs.imageManquante(it, e.imageId) } }
        // Pendant le zoom de jonction, le viewport est au repos : le doigt se voit par les gestes (CameraJonction).
        jonction.ecouteDoigt { if (suivi) { suivi = false; ecouteur?.cameraBougee(camera(), true) } }
        // La vue se penche seule selon le zoom, comme sur le site (pitchLaw) ; ce que l'utilisateur penche à deux doigts est tenu.
        carte.subscribeCameraChanged { suisLeZoom(); ditLePalier(); maquette?.cameraBougee() }
        // La flèche debout est replacée une fois l'image de la carte dessinée, pas au changement de caméra : Mapbox dessine
        // sur son propre fil, un peu après ; replacée trop tôt, la flèche partait seule quand le doigt glissait la carte,
        // et la carte suivait ensuite (défaut du 18 décembre, écran déporté).
        carte.subscribeRenderFrameFinished { maquette?.imageDessinee(); placeFleche(); if (avecReflet) refletDeCarte.imageDessinee() }
        vue.gestures.addOnShoveListener(object : OnShoveListener {
            override fun onShoveBegin(detector: ShoveGestureDetector) { penchage = true }
            override fun onShove(detector: ShoveGestureDetector) {}
            override fun onShoveEnd(detector: ShoveGestureDetector) {
                penchage = false
                val c = carte.cameraState
                inclinaison.geste(c.pitch, c.zoom)
            }
        })
        // À deux doigts : tourner et pencher ensemble (GestesDeuxDoigts, partagé avec la carte Sport).
        vue.gestesDeuxDoigts()
        // Le style de Mapbox refusé ou injoignable : la carte de secours d'Igor, si igor-geo est là.
        carte.subscribeMapLoadingError { e ->
            if (e.type == MapLoadingErrorType.STYLE && !secours) vue.post {
                // Le style de la ville est déjà là : un raté du réseau en route ne l'enlève pas. Refusé dès le départ : une seconde
                // fois, puis la carte de Mapbox nue ; elle aussi refusée : celle de secours.
                if (enMaquette && style != null) return@post
                if (enMaquette && styleMapbox == null) return@post
                if (enMaquette) { if (villeRatee++ > 0) villeRefusee = true; styleMapbox = null; vue.postDelayed({ if (!fermee && !secours && style == null) chargeMapbox() }, 1500L) }
                else if (!secours && geo != null) passeAuSecours()
            }
        }
        ecouteLesLieux()
    }

    // --- la lumière (Mapbox Standard, ou Standard Satellite) ---
    override fun lumiere(eclairage: Eclairage) {
        this.eclairage = eclairage
        if (secours) { secoursEclaire(); return }
        signe(false)
        chargeMapbox()
    }

    /**
     * La vue satellite : Mapbox Standard Satellite à la place de Mapbox Standard, comme la carte Sport bascule de fond
     * (un nouveau style chargé, ce qu'Igor a posé remis par [charge]). Avant la première lumière, rien : le premier
     * chargement prendra le bon style. Sur la carte de secours : rien (elle n'a pas de photos).
     */
    override fun vueSatellite(oui: Boolean) {
        if (oui == satellite) return
        satellite = oui
        if (secours || styleMapbox == null) return
        chargeMapbox()
    }

    /** Le style de Mapbox voulu : déjà chargé, seulement recoloré à la lumière ; sinon chargé. */
    private fun chargeMapbox() {
        // Explorer sur le téléphone n'a qu'un fond : la ville du bloc, qu'un écran mène le bloc ou non (écran déporté, guidage).
        val enBloc = maquette != null && !villeRefusee && !satellite && !sport
        val voulu = if (enBloc) MAQUETTE else StylesCarte.mapbox(satellite)
        if (styleMapbox == voulu) { style?.let(::recolore); return }
        styleMapbox = voulu
        enMaquette = enBloc
        charge(if (enBloc) work.igor.commun.explorer.bloc.StyleBloc.JSON else voulu)
    }
    private var villeRatee = 0
    private var villeRefusee = false
    private var fermee = false

    /** La maquette prend la carte, la rend, ou est refusée : son style, ses gestes, son point de position. */
    private fun changeDeMaquette() {
        if (fermee) return
        val mene = maquette?.mene == true
        if (mene) { suiviVoulu = suiviVoulu || suivi; if (confie) { suivi = false; vue.viewport.idle() } }
        else {
            carte.setCamera(CameraOptions.Builder().padding(EdgeInsets(0.0, 0.0, 0.0, 0.0)).build())
            if (suiviVoulu && !suivi) { suivi = true; suiviVoulu = false; suis() }
        }
        regleLesGestes()
        if (!secours && styleMapbox != null) chargeMapbox()
        style?.let { s -> Couche.entries.forEach { remets(s, it) } }
    }

    /** Le guidage part (la caméra du suivi reprend, avec la place que l'écran lui laisse) ou finit (le bloc la reprend). */
    private fun changeDeRoute() {
        if (fermee) return
        if (confie) { suiviVoulu = suivi; suivi = false; vue.viewport.idle(); if (jonction.actif) jonction.lache() }
        else if (suivi || suiviVoulu) { suivi = true; suiviVoulu = false; suis() }
        regleLesGestes()
        remontrePoints()
    }

    private fun regleLesGestes() {
        // Sur la maquette, l'inclinaison est celle du bloc ; la tourner à deux doigts est permis, comme sur le croquis.
        vue.gestures.pitchEnabled = !confie
        vue.gestures.rotateEnabled = confie || rotationVoulue
        if (vue.location.enabled) vue.location.locationPuck = repere()
    }

    private fun remontrePoints() { style?.let { s -> for (c in points.keys.toList()) if (visibles(c) != poses[c]) runCatching { posePoints(s, c) } } }

    /** Bloc fermé, ce qui n'est pas sur son carré ne flotte pas à côté ; le lieu choisi et ceux d'igor-geo ont leur pastille. */
    private fun visibles(c: Couche): List<PointCarte> = points[c].orEmpty().let { l ->
        if (!confie || !enMaquette) l else if (c == Couche.LIEU_CHOISI || c == Couche.LIEUX) emptyList() else l.filter { maquette!!.surLeCarre(it.position) }
    }
    private fun posePoints(s: Style, c: Couche) {
        val l = visibles(c); poses[c] = l
        s.getSourceAs<GeoJsonSource>(src(c, "points"))?.featureCollection(FeatureCollection.fromFeatures(l.map { pointEnFeature(s, it) }))
    }

    private fun passeAuSecours() {
        secours = true
        styleMapbox = null
        enMaquette = false
        maquette?.refuse()
        signe(true)
        secoursEclaire()
    }

    /** La carte de secours, de jour ou de nuit (selon la lumière : l'aube et le jour de jour ; sinon de nuit). */
    private fun secoursEclaire() {
        val clair = eclairage.clair
        if (secoursClair == clair) return
        secoursClair = clair
        styleDuSite("spare/style.json", mapOf("t" to if (clair) "jour" else "nuit", "b3" to "1"))
    }

    /** La signature des requêtes du moteur : posée seulement pour la carte de secours (par le site), jamais pour Mapbox. */
    private fun signe(parLeSite: Boolean) { signeFond = parLeSite; signeOuRetire() }

    /** Posée tant que le fond (carte de secours) ou les tuiles d'Igor Sport passent par le site ; retirée sinon. */
    private fun signeOuRetire() {
        if (signeFond || signeSport) {
            if (signature == null) signature = SignatureSite.pose(geo)
        } else {
            SignatureSite.retire(signature)
            signature = null
        }
    }

    override fun departsSport(vue: VueDepartsSport?) {
        signeSport = vue != null && geo != null
        signeOuRetire()
        style?.let { departs.applique(it, vue, geo?.base, animationsReduites) } ?: run { departsEnAttente = vue }
    }
    /** La vue des départs demandée avant que le style soit prêt : posée à son chargement. */
    private var departsEnAttente: VueDepartsSport? = null

    /** La carte s'en va (l'écran quitte) : sa signature est retirée, si c'est encore elle qui est posée. */
    fun ferme() {
        fermee = true
        maquette?.ferme()
        refletDeCarte.ferme()
        SignatureSite.retire(signature)
        signature = null
        fournisseur?.eteins()
    }

    private fun styleDuSite(chemin: String, parametres: Map<String, String>) {
        val g = geo ?: return
        scope.launch {
            val texte = runCatching { g.get(chemin, parametres).toString() }.getOrNull() ?: return@launch
            charge(StylesCarte.absolu(texte, g.base))
        }
    }

    /** Une adresse de style ou un style en JSON. */
    private fun charge(styleOuAdresse: String) {
        style = null
        maquette?.stylePart()
        carte.loadStyle(styleOuAdresse) { s ->
            style = s
            images.clear()
            poses.clear()
            departs.nouveauStyle()
            if (!secours && !enMaquette) recolore(s)
            calquesDuMoteur(s)
            CoucheRandonnee.applique(s, randonnee, !secours, varianteClaire())
            fond(s)
            couches(s)
            // Le bloc du croquis 200, sous tout ce qu'Igor pose ; en satellite ou sur la carte d'avant, rien.
            if (enMaquette) maquette?.pose(s, src(Couche.entries.first(), "zone"))
            Couche.entries.forEach { remets(s, it) }
            // La carte Igor Sport reposée à chaque style (thème, satellite, carte de secours).
            departs.applique(s, departsEnAttente ?: departs.vue, geo?.base, animationsReduites)
            departsEnAttente = null
        }
    }

    /**
     * Le style Standard à la lumière montrée. Chaque propriété est posée pour elle-même : celle que ce style ne connaît pas
     * est refusée sans dommage (une erreur rendue, ou levée : dans les deux cas les suivantes sont posées quand même).
     */
    private fun recolore(s: Style) {
        if (enMaquette) { regleLeFond(s); return }
        // Le mode de la carte (Ville ou Sport).
        for ((nom, v) in ModeSport.config(sport, eclairage)) {
            runCatching {
                val valeur = when (v) { is Boolean -> Value.valueOf(v); else -> Value.valueOf(v.toString()) }
                s.setStyleImportConfigProperty("basemap", nom, valeur)
            }
        }
        regleLeFond(s)
    }

    // --- les lieux du fond de carte, comme sur le site (placesLayer, stopsLayer, placesApply, mbLookApply) ---
    override fun lieuxDuFond(eteintes: Set<Famille>, enVoiture: Boolean, couverts: Set<String>, enRoute: Boolean) {
        this.eteintes = eteintes
        this.enVoiture = enVoiture
        this.enRoute = enRoute
        this.couverts = couverts
        style?.let(::regleLeFond)
    }

    /** Un calque ou une expression de style écrits en JSON par `commun`, pour le moteur. */
    private fun valeur(json: String): Value? = Value.fromJson(json).value

    private fun pose(s: Style, calque: String) { valeur(calque)?.let { v -> runCatching { s.addStyleLayer(v, null) } } }

    private fun regle(s: Style, calque: String, propriete: String, v: Value?) {
        if (v != null && s.styleLayerExists(calque)) runCatching { s.setStyleLayerProperty(calque, propriete, v) }
    }

    /** Le sol est-il clair ? Le jour et l'aube, mais jamais sur les photos satellite, sombres à toute heure. */
    private val clair get() = eclairage.clair && !enMaquette && !(satellite && !secours)

    /**
     * Les sources et les calques des lieux du fond, une fois par style, sous les couches d'Igor : les lieux de Mapbox
     * en épingles (« poi_label »), ses arrêts (« transit_stop_label »), les points de vue et les sommets
     * d'OpenStreetMap ; et toutes les épingles, dessinées d'avance. Sur la carte de secours (sans Mapbox) : seulement
     * les points de vue et les sommets.
     */
    private fun fond(s: Style) {
        runCatching { s.addImage(CalquesPoints.IMAGE_ETIQUETTE, ImagesCarte.etiquette(densite)) }
        for (nom in Epingles.images()) {
            val (famille, picto) = Epingles.lis(nom) ?: continue
            runCatching { s.addImage(nom, ImagesCarte.epingle(famille, picto, Epingles.couleur(famille), densite)) }
        }
        // Les plaques des arrêts de Mapbox (croquis 159 B) : la lettre du mode seule (M, T, B, le train).
        for ((nom, plaque) in PlaquesArrets.mapbox()) runCatching { s.addImage(nom, DessinPlaque.image(plaque, densite, policePlaques)) }
        valeur(Epingles.source(Epingles.TUILES_OSM))?.let { v -> runCatching { s.addStyleSource(Epingles.SOURCE_OSM, v) } }
        if (!secours) {
            valeur(Epingles.source(Epingles.TUILES_MAPBOX))?.let { v -> runCatching { s.addStyleSource(Epingles.SOURCE_MAPBOX, v) } }
            // Un calque qui ne dessine rien : il garde chargées les tuiles des lieux, que « Autour de moi » lit ([lieuxAutour]).
            pose(s, VEILLE_JSON)
            pose(s, RoutesMapbox.VEILLE_JSON)
            pose(s, Epingles.calqueLieux(eteintes, enVoiture))
            pose(s, Epingles.calqueArrets(eteintes, couverts))
        }
        pose(s, Epingles.calqueVues(eteintes))
        pose(s, Epingles.calqueSommets(eteintes, clair))
        regleLeFond(s)
    }

    /**
     * Ce qui change sans recharger le style : les familles allumées, la taille en voiture, les arrêts sous les
     * pastilles des lignes. Les étiquettes de lieux et de transport de Mapbox ne sont jamais montrées, dans aucun
     * thème : les lieux sont les épingles d'Igor.
     */
    private fun regleLeFond(s: Style) {
        // La ville de la maquette est celle de Mapbox : en route, elle s'allège comme la carte d'avant.
        if (enMaquette) for ((nom, oui) in PaletteExplorer.config3d(enRoute) + if (enRoute) emptyList() else listOf("show3dFacades" to true))
            runCatching { s.setStyleImportConfigProperty(work.igor.commun.explorer.bloc.StyleBloc.IMPORT, nom, Value.valueOf(oui as Boolean)) }
        regleLesOmbres(s)
        // Sur la maquette, les lieux sont les pastilles et les lumières du bloc ; en route, les épingles de la voiture reviennent.
        val montreEpingles = !enMaquette || enRoute || maquette?.mene != true
        fun visible(oui: Boolean) = Value.valueOf(if (oui) "visible" else "none")
        if (!secours && !enMaquette) {
            runCatching { s.setStyleImportConfigProperty("basemap", "showPointOfInterestLabels", Value.valueOf(false)) }
            runCatching { s.setStyleImportConfigProperty("basemap", "showTransitLabels", Value.valueOf(false)) }
            // En route, la 3D allégée (arbres, façades), les bâtiments gardés : la flèche ne doit pas attendre la carte.
            for ((nom, oui) in PaletteExplorer.config3d(enRoute)) runCatching { s.setStyleImportConfigProperty("basemap", nom, Value.valueOf(oui as Boolean)) }
        }
        regle(s, Epingles.CALQUE_LIEUX, "visibility", visible(Epingles.lieuxVisibles(eteintes) && montreEpingles))
        // En route : les seuls lieux de la voiture (stations, bornes, parkings), dès le zoom 0, jamais cachés par une
        // collision ; sinon, les familles allumées dès le zoom 15, comme le site.
        val filtre = if (enRoute) "[\"all\",${Epingles.filtreMapbox(eteintes)},${LieuxEnRoute.filtreMapbox(eteintes)}]" else Epingles.filtreMapbox(eteintes).toString()
        regle(s, Epingles.CALQUE_LIEUX, "filter", valeur(filtre))
        regle(s, Epingles.CALQUE_LIEUX, "minzoom", Value.valueOf(LieuxEnRoute.zoomMapbox(enRoute)))
        regle(s, Epingles.CALQUE_LIEUX, "icon-allow-overlap", Value.valueOf(enRoute))
        regle(s, Epingles.CALQUE_LIEUX, "icon-size", valeur(Epingles.tailleMapbox(enVoiture).toString()))
        regle(s, Epingles.CALQUE_ARRETS, "visibility", visible(Epingles.arretsVisibles(eteintes) && montreEpingles))
        regle(s, Epingles.CALQUE_ARRETS, "icon-image", valeur(Epingles.imageArrets().toString()))
        regle(s, Epingles.CALQUE_ARRETS, "filter", valeur(Epingles.filtreArrets(couverts).toString()))
        regle(s, Epingles.CALQUE_VUES, "visibility", visible(Epingles.vuesVisibles(eteintes) && montreEpingles))
        regle(s, Epingles.CALQUE_SOMMETS, "visibility", visible(ModeSport.sommetsVisibles(eteintes, sport) && montreEpingles))
        val (zoomSommets, tailleSommets) = ModeSport.sommets(sport)
        regle(s, Epingles.CALQUE_SOMMETS, "minzoom", Value.valueOf(zoomSommets))
        regle(s, Epingles.CALQUE_SOMMETS, "text-size", Value.valueOf(tailleSommets))
        regle(s, Epingles.CALQUE_SOMMETS, "text-color", Value.valueOf(if (clair) "#28323d" else "#e9e4da"))
        regle(s, Epingles.CALQUE_SOMMETS, "text-halo-color", Value.valueOf(if (clair) "#ffffff" else "#07080a"))
        val taille = valeur(CalquesPoints.tailleEpingles(enVoiture))
        for (c in Couche.entries) regle(s, "${src(c, "points")}-epingle", "icon-size", taille)
        if (jonction.actif) jonction.masque(s, ::calquesDePoints)
    }

    /**
     * Les lieux de Mapbox des tuiles déjà chargées autour (« poi_label »), comme le site (aroundMbxPlaces) : nommés,
     * d'un genre connu, à [rayonM] mètres au plus, qui passent [filtre] (avant la coupe à 150). Rien sur la carte de
     * secours, ni avant le style.
     */
    override suspend fun lieuxAutour(centre: PointGeo, rayonM: Int, filtre: (Lieu) -> Boolean): List<Lieu> {
        if (secours || style == null) return emptyList()
        return suspendCancellableCoroutine { suite ->
            fun rends(l: List<Lieu>) { if (suite.isActive) suite.resume(l) }
            runCatching {
                carte.querySourceFeatures(Epingles.SOURCE_MAPBOX, SourceQueryOptions(listOf("poi_label"), Expression.literal(true))) { r ->
                    val vus = mutableSetOf<String>()
                    rends(runCatching {
                        r.value.orEmpty().mapNotNull { q ->
                            val f = q.queriedFeature.feature
                            val p = f.geometry() as? Point ?: return@mapNotNull null
                            val ou = PointGeo(p.latitude(), p.longitude())
                            if (Distance.metres(centre, ou) > rayonM) return@mapNotNull null
                            PoisMapbox.deSource(texte(f, "name_fr"), texte(f, "name"), texte(f, "maki"), texte(f, "class"), ou)
                                ?.takeIf { filtre(it) && vus.add(it.id) }
                        }.take(150)
                    }.getOrDefault(emptyList()))
                }
            }.onFailure { rends(emptyList()) }
        }
    }

    /** Une propriété de texte d'un élément de la carte, ou null (absente, ou pas un texte). */
    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()

    // --- la randonnée : sentiers de Waymarked Trails, courbes de niveau (CoucheRandonnee.kt) ---
    private var randonnee = work.igor.commun.explorer.VueRandonnee(sentiers = false, courbes = false)
    /** La variante montrée : claire à l'aube et le jour (jamais sur les photos satellite). */
    private fun varianteClaire(): Boolean = clair

    override fun randonnee(vue: work.igor.commun.explorer.VueRandonnee) {
        randonnee = vue
        style?.let { CoucheRandonnee.applique(it, vue, !secours, varianteClaire(), sous = src(Couche.entries.first(), "zone")) }
    }

    // --- les calques que le moteur dessine (trafic et relief : Mapbox seulement) ---
    override fun calques(actifs: Set<Calque>) {
        calques = actifs
        style?.let(::calquesDuMoteur)
    }

    private fun calquesDuMoteur(s: Style) {
        val mapbox = !secours
        runCatching {
            if (mapbox && Calque.TRAFIC in calques) {
                if (!s.styleSourceExists(TRAFIC)) {
                    s.addSource(vectorSource(TRAFIC) { url("mapbox://mapbox.mapbox-traffic-v1") })
                    s.addLayer(lineLayer(TRAFIC, TRAFIC) {
                        sourceLayer("traffic")
                        lineWidth(3.0); lineCap(LineCap.ROUND); lineEmissiveStrength(1.0)
                        lineColor(Expression.match(Expression.get("congestion"),
                            Expression.literal("moderate"), Expression.color(android.graphics.Color.parseColor(PaletteExplorer.AMBRE)),
                            Expression.literal("heavy"), Expression.color(android.graphics.Color.parseColor(PaletteExplorer.ROUGE)),
                            Expression.literal("severe"), Expression.color(android.graphics.Color.parseColor("#8E1F1A")),
                            Expression.color(android.graphics.Color.TRANSPARENT)))
                    })
                }
            } else if (s.styleLayerExists(TRAFIC)) {
                s.removeStyleLayer(TRAFIC); s.removeStyleSource(TRAFIC)
            }
        }
        runCatching {
            if (mapbox && Calque.RELIEF in calques) {
                if (!s.styleSourceExists(RELIEF)) {
                    s.addSource(rasterDemSource(RELIEF) { url("mapbox://mapbox.mapbox-terrain-dem-v1"); tileSize(514) })
                    s.addLayer(hillshadeLayer(OMBRAGE, RELIEF) { hillshadeExaggeration(0.35) })
                }
                // Sur la maquette, seulement l'ombrage : son sol reste plat, le carré du bloc est posé à zéro.
                if (!enMaquette) s.setTerrain(terrain(RELIEF) { exaggeration(1.3) })
            } else if (s.styleSourceExists(RELIEF)) {
                if (!enMaquette) s.removeTerrain()
                if (s.styleLayerExists(OMBRAGE)) s.removeStyleLayer(OMBRAGE)
                s.removeStyleSource(RELIEF)
            }
        }
    }

    /**
     * Ville ou Sport (croquis 148) : le style Standard réglé de nouveau sans le recharger (ModeSport.config), les
     * sommets, puis la caméra : penchée à 65° en Sport et tenue à tout zoom, rendue à la loi du zoom en Ville, en
     * [ModeSport.DUREE_BASCULE_MS]. Pas essayé ici (pas de jeton Mapbox) : à voir sur le vrai téléphone.
     */
    private var sport = false
    override fun modeSport(oui: Boolean) {
        if (sport == oui) return
        sport = oui
        style?.let { s -> if (!secours) recolore(s) else regleLeFond(s) }
        inclinaison.sport(oui, zoomCourant())
        if (suivi) suis()
        else carte.easeTo(CameraOptions.Builder().pitch(inclinaison.voulue(zoomCourant())).build(), mapAnimationOptions { duration(ModeSport.DUREE_BASCULE_MS) })
    }

    // --- la caméra ---
    /**
     * Le bouton 3D / 2D : « 2D » tient la carte à plat jusqu'à ce que l'on dézoome puis rezoome ; « 3D » a toujours
     * le dernier mot ([Inclinaison.bouton]).
     */
    override fun vue3d(oui: Boolean) {
        if (confie) { maquette?.vue3d(oui); return }
        val v = inclinaison.bouton(oui, zoomCourant())
        if (suivi) suis() else carte.easeTo(CameraOptions.Builder().pitch(v).build(), mapAnimationOptions { duration(600L) })
    }

    /** Le zoom qui compte pour l'inclinaison : celui du suivi quand la carte suit, sinon celui de la caméra. */
    private fun zoomCourant(): Double = if (suivi) zoomSuivi ?: ZOOM_SUIVI else carte.cameraState.zoom

    /**
     * La caméra a bougé : si le zoom a changé, la carte prend l'inclinaison de la loi (à plat vue de haut, penchée de
     * près), sauf ce que l'utilisateur tient. Pendant le suivi, c'est le suivi qui penche ([suis]) ; pendant que deux
     * doigts penchent la carte, rien.
     */
    private fun suisLeZoom() {
        if (enReglage || penchage || suivi || confie) return
        val c = carte.cameraState
        if (!dernierZoom.isNaN() && Math.abs(c.zoom - dernierZoom) < 0.01) return
        dernierZoom = c.zoom
        val v = inclinaison.zoom(c.zoom)
        if (Math.abs(v - c.pitch) < Inclinaison.ECART) return
        enReglage = true
        try { carte.setCamera(CameraOptions.Builder().pitch(v).build()) } finally { enReglage = false }
    }

    private var pointBas = false

    override fun rotationPermise(oui: Boolean) { rotationVoulue = oui; vue.gestures.rotateEnabled = confie || oui }

    override fun pointBas(oui: Boolean) {
        if (pointBas == oui) return
        pointBas = oui
        if (suivi) suis()
    }

    override fun suivi(actif: Boolean, orientation: Orientation) {
        // Le bloc mène : c'est lui qui rejoint la position (PiloteBloc.suis) ; le guidage retrouvera ce suivi en partant.
        if (confie) { suiviVoulu = actif; this.orientation = orientation; return }
        val suivait = suivi
        suivi = actif
        this.orientation = orientation
        // Déjà arrêtée (un geste, un cadre) : rien à couper, l'animation en cours continue.
        if (actif) suis(recentre = !suivait) else if (suivait) vue.viewport.idle()
    }

    /** [recentre] : la carte reprend après un geste (« Recentrer ») ; [retourMs] : la durée du retour au suivi. */
    private fun suis(recentre: Boolean = false, retourMs: Long? = null) {
        // Un zoom de jonction en cours : la carte s'y pose au lieu de suivre la voiture (CameraJonction).
        if (jonction.actif) { jonction.applique(force = recentre); return }
        val vp = vue.viewport
        val etat = vp.makeFollowPuckViewportState(
            FollowPuckViewportStateOptions.Builder()
                .bearing(if (orientation == Orientation.ROUTE) FollowPuckViewportStateBearing.SyncWithLocationPuck else FollowPuckViewportStateBearing.Constant(0.0))
                .pitch(inclinaison.zoom(zoomSuivi ?: ZOOM_SUIVI))
                .zoom(zoomSuivi ?: ZOOM_SUIVI)
                .padding(margeSuivi())
                .build(),
        )
        if (retourMs == null) vp.transitionTo(etat)
        else vp.transitionTo(etat, vp.makeDefaultViewportTransition(DefaultViewportTransitionOptions.Builder().maxDurationMs(retourMs).build()))
    }

    // --- le zoom de jonction (croquis 86 et 88 ; CameraJonction.kt) ---

    override fun zoomJonction(zoom: ZoomJonction?) {
        if (zoom == jonction.zoom) return
        val avant = jonction.zoom
        jonction.zoom = zoom
        style?.let { s -> if (zoom == null) regleLeFond(s); if ((avant == null) != (zoom == null)) jonction.masque(s, ::calquesDePoints) }
        if (!suivi) return
        if (zoom != null) jonction.applique(force = false)
        else { jonction.lache(); suis(retourMs = ZoomJonction.RETOUR_MS) }
    }

    /** Les calques de points d'une couche (pastilles, symboles, épingles, insignes, étiquettes). */
    private fun calquesDePoints(c: Couche): List<String> = src(c, "points").let { p -> listOf("$p-pastille", p, "$p-epingle", "$p-insigne", "$p-etiquette") }

    /**
     * En route (carte orientée dans le sens de la marche, un trajet en cours) : le point du véhicule n'est pas au milieu
     * mais aux trois quarts de la hauteur, pour voir la route à venir. Sinon, au centre.
     */
    private fun margeSuivi(): EdgeInsets {
        // Le téléphone du croquis 200 : la flèche dans la place que l'interface laisse, sous la consigne.
        maquette?.takeIf { it.mene }?.enRoute?.let { m -> return EdgeInsets(m.haut * densite, m.gauche * densite, m.bas * densite, m.droite * densite) }
        val h = vue.height.toDouble()
        if (!pointBas || orientation != Orientation.ROUTE || h <= 0) return EdgeInsets(0.0, 0.0, 0.0, 0.0)
        return EdgeInsets(h * (2 * POINT_EN_ROUTE - 1), 0.0, 0.0, 0.0)
    }

    override fun nord() {
        if (confie) { maquette?.nord(); return }
        carte.easeTo(CameraOptions.Builder().bearing(0.0).build(), mapAnimationOptions { duration(500L) })
    }

    override fun recentre(point: PointGeo, zoom: Double?) {
        if (confie) { suiviVoulu = false; ecouteur?.suiviCoupe(); maquette?.va(point, zoom); return }
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        carte.easeTo(CameraOptions.Builder().center(Point.fromLngLat(point.lon, point.lat)).apply { if (zoom != null) zoom(zoom) }.build(), mapAnimationOptions { duration(700L) })
    }

    override fun vueDuPied(c: work.igor.commun.explorer.CameraPied) {
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        // Tenue comme un geste : la loi du zoom ne la reprend pas.
        val penche = inclinaison.geste(c.inclinaison, c.zoom)
        carte.easeTo(
            CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(c.cap).pitch(penche).build(),
            mapAnimationOptions { duration(1400L) },
        )
    }

    private fun altitudeSol(p: PointGeo): Double? = runCatching { carte.getElevation(Point.fromLngLat(p.lon, p.lat)) }.getOrNull()

    /** Le survol en cours : chaque nouveau survol (ou un geste qui annule l'animation) arrête le précédent. */
    private var survolNo = 0

    override fun survol(etapes: List<work.igor.commun.explorer.EtapeSurvol>) {
        if (etapes.isEmpty()) return
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        val no = ++survolNo
        fun etape(i: Int) {
            if (no != survolNo || i >= etapes.size) return
            // Juste avant chaque étape (les tuiles du relief sont alors chargées près d'elle) : pas de montagne devant.
            val e = if (vue.height > 0) work.igor.commun.explorer.SurvolTrace.degage(etapes[i], ::altitudeSol, vue.height / densite.toDouble())
                else etapes[i]
            // La dernière étape est tenue comme un geste (vue du pied) : la loi du zoom ne la reprend pas.
            val penche = if (i == etapes.lastIndex) inclinaison.geste(e.camera.inclinaison, e.camera.zoom) else e.camera.inclinaison
            val cam = CameraOptions.Builder().center(Point.fromLngLat(e.camera.centre.lon, e.camera.centre.lat))
                .zoom(e.camera.zoom).bearing(e.camera.cap).pitch(penche).build()
            var coupee = false
            val suite = object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) { coupee = true; if (no == survolNo) survolNo++ }
                override fun onAnimationEnd(animation: android.animation.Animator) { if (!coupee) etape(i + 1) }
            }
            val options = mapAnimationOptions { duration(e.dureeMs) }
            if (e.vol) carte.flyTo(cam, options, suite) else carte.easeTo(cam, options, suite)
        }
        etape(0)
    }

    override fun cadre(points: List<PointGeo>, margeDp: Int) {
        if (points.isEmpty()) return
        if (confie) { suiviVoulu = false; ecouteur?.suiviCoupe(); maquette?.cadre(points); return }
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        val m = (margeDp * densite).toDouble()
        @Suppress("DEPRECATION")
        val c = carte.cameraForCoordinates(points.map { Point.fromLngLat(it.lon, it.lat) }, CameraOptions.Builder().build(), EdgeInsets(m, m, m, m), null, null)
        carte.easeTo(c, mapAnimationOptions { duration(700L) })
    }

    /**
     * Un tracé entier, sous les panneaux, nord en haut, penché si [en3d] : la caméra vient de
     * Cadrage (commun, essayé), calculée quand la carte a sa taille, avec l'inclinaison qu'elle aura.
     */
    /** Le numéro du dernier cadrage demandé : un cadrage qui attend la mesure de la vue ne part que s'il l'est encore. */
    private var demandeCadre = 0

    override fun cadreTrace(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, en3d: Boolean) {
        val valides = points.filter(work.igor.commun.explorer.Cadrage::valide)
        if (valides.isEmpty()) return
        if (confie) { suiviVoulu = false; ecouteur?.suiviCoupe(); maquette?.cadre(valides); return }
        val demande = ++demandeCadre
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        vue.quandMesuree {
            // La séance a été quittée, ou un autre cadrage demandé, ou le suivi repris, pendant l'attente : rien.
            if (demande != demandeCadre || suivi) return@quandMesuree
            val l = vue.width / densite.toDouble(); val h = vue.height / densite.toDouble()
            var penche = if (en3d) inclinaison.base else carte.cameraState.pitch
            var c = work.igor.commun.explorer.Cadrage.camera(valides, l, h, marges, penche) ?: return@quandMesuree
            if (en3d) {
                // Le bouton 3D (Inclinaison) décide de l'inclinaison à ce zoom ; si elle diffère, le cadre est refait avec elle.
                val v = inclinaison.bouton(true, c.zoom)
                if (Math.abs(v - penche) > 1.0) { penche = v; c = work.igor.commun.explorer.Cadrage.camera(valides, l, h, marges, penche) ?: c }
            }
            val cam = CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(0.0).pitch(penche)
                .padding(EdgeInsets(0.0, 0.0, 0.0, 0.0)).build() // le centre de Cadrage est celui de toute la vue
            // Posée d'un coup, sans animation : la loi de l'inclinaison (suisLeZoom) n'interrompt rien en route.
            enReglage = true
            try { carte.setCamera(cam) } finally { enReglage = false }
        }
    }

    /**
     * Une portion d'une séance, ou le tracé entier (croquis 164, planche C) : la caméra de Cadrage (commun, essayé),
     * avec l'inclinaison de la carte, au nord (Cadrage cadre carte au nord), rejointe en glissant ([dureeMs]) quand la
     * carte a sa taille.
     */
    override fun glisseVers(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, dureeMs: Long) {
        val valides = points.filter(work.igor.commun.explorer.Cadrage::valide)
        if (valides.isEmpty()) return
        val demande = ++demandeCadre
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        vue.quandMesuree {
            if (demande != demandeCadre || suivi) return@quandMesuree
            val l = vue.width / densite.toDouble(); val h = vue.height / densite.toDouble()
            val penche = carte.cameraState.pitch
            val c = work.igor.commun.explorer.Cadrage.camera(valides, l, h, marges, penche) ?: return@quandMesuree
            val cam = CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(0.0).pitch(penche)
                .padding(EdgeInsets(0.0, 0.0, 0.0, 0.0)).build()
            carte.easeTo(cam, mapAnimationOptions { duration(dureeMs) })
        }
    }

    /** La relecture d'une séance : la caméra posée à chaque image, tenue comme un geste (la loi du zoom ne la reprend pas). */
    override fun cameraImmediate(c: work.igor.commun.explorer.CameraPied) {
        if (suivi) { suivi = false; vue.viewport.idle(); ecouteur?.suiviCoupe() }
        val penche = inclinaison.geste(c.inclinaison, c.zoom)
        val cam = CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(c.cap).pitch(penche).build()
        // Un glissement en cours (l'ouverture, une portion) se battrait avec la relecture : il s'arrête, et tout cadrage
        // qui attendait la mesure de la vue ne part plus.
        ++demandeCadre
        vue.camera.cancelAllAnimators()
        enReglage = true
        try { carte.setCamera(cam) } finally { enReglage = false }
    }

    /* ----- Les transitions d'Igor Sport (croquis 164, planche D) : les décisions sont dans TransitionsSport (commun). ----- */

    override val animationsReduites: Boolean get() = !android.animation.ValueAnimator.areAnimatorsEnabled()

    override fun cameraActuelle(): CameraCarte = camera()

    override fun vaVers(point: PointGeo, zoom: Double?, a: work.igor.commun.explorer.AnimationCarte) {
        if (confie) { suiviVoulu = false; ecouteur?.suiviCoupe(); maquette?.va(point, zoom); return }
        ++demandeCadre // un cadrage qui attendait la mesure de la vue ne part plus
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        anime(CameraOptions.Builder().center(Point.fromLngLat(point.lon, point.lat)).apply { if (zoom != null) zoom(zoom) }.build(), a)
    }

    override fun rends(c: CameraCarte, a: work.igor.commun.explorer.AnimationCarte) {
        ++demandeCadre
        suivi = false
        vue.viewport.idle()
        ecouteur?.suiviCoupe()
        // Tenue comme un geste : la loi du zoom ne la reprend pas.
        val penche = inclinaison.geste(c.inclinaison, c.zoom)
        anime(CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(c.cap).pitch(penche).build(), a)
    }

    /** Vol (flyTo), glissement (easeTo), ou posée d'un coup (0 ms). */
    private fun anime(cam: CameraOptions, a: work.igor.commun.explorer.AnimationCarte) {
        val options = mapAnimationOptions { duration(a.dureeMs) }
        when {
            a.dureeMs <= 0 -> { vue.camera.cancelAllAnimators(); enReglage = true; try { carte.setCamera(cam) } finally { enReglage = false } }
            a.vol -> carte.flyTo(cam, options)
            else -> carte.easeTo(cam, options)
        }
    }

    override fun marges(hautDp: Int, basDp: Int) = if (maquette?.mene == true) Unit else
        carte.setCamera(CameraOptions.Builder().padding(EdgeInsets((hautDp * densite).toDouble(), 0.0, (basDp * densite).toDouble(), 0.0)).build())

    /**
     * Le zoom vient de passer un seuil où la carte change ce qu'elle dessine (stations, bus, noms, incidents :
     * Gares.PALIERS) : les écrans le savent tout de suite, sans attendre que la carte soit au repos (MapIdle peut
     * tarder, ou ne pas venir tant que la carte bouge) ; ce qu'ils avaient dessiné pour un zoom plus proche s'en va.
     */
    private var palier = -1

    private fun ditLePalier() {
        val p = Gares.palier(carte.cameraState.zoom)
        if (p == palier) return
        palier = p
        ecouteur?.cameraBougee(camera(), false)
    }

    private fun camera(): CameraCarte {
        val c = carte.cameraState
        return CameraCarte(PointGeo(c.center.latitude(), c.center.longitude()), c.zoom, c.bearing, c.pitch)
    }

    // --- le zoom du suivi (selon la vitesse, pendant le guidage) et le repère : point bleu, flèche bleue en voiture ---
    private var zoomSuivi: Double? = null
    private var fleche = false

    override fun zoomSuivi(zoom: Double?) {
        if (zoom == zoomSuivi) return
        zoomSuivi = zoom
        if (suivi) suis()
    }

    override fun repere(voiture: Boolean) {
        if (voiture == fleche) return
        fleche = voiture
        if (vue.location.enabled) vue.location.locationPuck = repere()
        placeFleche()
    }

    /**
     * Le repère de Mapbox : hors guidage, le point turquoise (croquis 121) ; en voiture, transparent : la flèche debout
     * ([flecheDebout]) est dessinée par-dessus la carte, le repère ne sert plus qu'à la caméra qui le suit.
     */
    private fun repere(): LocationPuck2D =
        LocationPuck2D(topImage = ImageHolder.from(if (fleche || confie) transparent else PointPosition.image(densite)))

    private val transparent: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }

    /**
     * La flèche debout au point écran de la position, tournée du cap moins l'orientation de la carte. Appelé à chaque
     * image du repère et à chaque mouvement de la caméra. Cachée hors guidage, sans position, ou loin hors de l'écran.
     */
    private fun placeFleche() {
        val p = pointFleche
        if (!fleche || p == null || !vue.location.enabled) { flecheDebout.visibility = View.GONE; return }
        val px = runCatching { carte.pixelForCoordinate(Point.fromLngLat(p.lon, p.lat)) }.getOrNull()
        val m = coteFleche.toDouble()
        if (px == null || (px.x == -1.0 && px.y == -1.0) || px.x < -m || px.y < -m || px.x > vue.width + m || px.y > vue.height + m) {
            flecheDebout.visibility = View.GONE; return
        }
        val cap = carte.cameraState.bearing
        flecheDebout.translationX = (px.x - m / 2).toFloat()
        flecheDebout.translationY = (px.y - m / 2).toFloat()
        flecheDebout.rotation = ((capFleche ?: cap) - cap).toFloat()
        flecheDebout.visibility = View.VISIBLE
    }

    // --- la position du téléphone : lue par notre fournisseur (PositionCalee.kt), le repère nourri par la position calée ---
    private var fournisseur: FournisseurPosition? = null

    fun allumePosition() {
        val f = fournisseur ?: FournisseurPosition(vue.context, surImage = ::repereMontre) { p ->
            // 800 ms : un relevé arrivé à 995 ms n'est pas jeté (le repère attendrait 2 s sa cible suivante).
            if (p.instant - dernierePosition >= 800) {
                dernierePosition = p.instant
                ecouteur?.position(p)
            }
        }.also { fournisseur = it; it.images(allure.images) }
        vue.location.apply {
            setLocationProvider(f)
            locationPuck = repere()
            puckBearingEnabled = true
            puckBearing = PuckBearing.COURSE
            enabled = true
        }
        f.allume()
    }

    /** L'écran déporté, allumé tout le trajet : 30 images par seconde au plus, et presque pas de flou à calculer. */
    private var allure = work.igor.explorer.ecrans.etat.Allure.PLEINE
    override fun allure(a: work.igor.explorer.ecrans.etat.Allure) {
        allure = a
        vue.setMaximumFps(a.images)
        fournisseur?.images(a.images)
        refletDeCarte.econome = a != work.igor.explorer.ecrans.etat.Allure.PLEINE
        style?.let(::regleLesOmbres)
    }

    /** Les ombres de la ville d'Igor (StyleBloc) : elles la font dessiner deux fois. Refusé par le moteur : sans effet. */
    private fun regleLesOmbres(s: Style) {
        if (enMaquette) runCatching { s.setStyleLightProperty(work.igor.commun.explorer.bloc.StyleBloc.SOLEIL, "cast-shadows", Value.valueOf(allure.ombres)) }
    }

    override fun positionCalee(p: PositionCarte?) { fournisseur?.cale(p) }

    /** L'activité s'arrête (arrière-plan) : le GPS du repère aussi ; il reprend au retour. */
    fun suspendsPosition() { fournisseur?.eteins() }
    fun reprendsPosition() { fournisseur?.allume() }

    /** Les routes de la voiture autour (calage) : rien sur la carte de secours, ni avant le style. */
    override suspend fun routesAutour(centre: PointGeo, rayonM: Int): List<work.igor.commun.explorer.guidage.RouteProche> =
        if (secours || style == null) emptyList() else RoutesMapbox.autour(carte, centre, rayonM)

    // --- points, lignes, zones ---
    override fun points(couche: Couche, points: List<PointCarte>) { this.points[couche] = points; style?.let { remets(it, couche) } }
    override fun lignes(couche: Couche, lignes: List<LigneCarte>) {
        this.lignes[couche] = lignes
        // Un nouveau tracé repart entier (Carte.avance).
        avancees.remove(couche); vus.remove(couche); rognages.remove(couche)
        style?.let { remets(it, couche) }
    }

    // --- le tracé du guidage pâli exactement sous la flèche (Carte.avance ; défaut du 11 décembre 2026) ---
    override fun avance(couche: Couche, metres: Double?) {
        if (!couche.degradee) return
        val avant = avancees[couche]
        if (metres == null) { avancees.remove(couche); vus.remove(couche) } else {
            avancees[couche] = metres
            rognages.getOrPut(couche) { RognageTrace(lignes[couche]?.firstOrNull()?.points.orEmpty()) }
            // Les images de la flèche ont le dernier mot : le guidage (une position par seconde) n'en est que le repère,
            // sauf sans image depuis 0,5 s (carte cachée, flèche immobile) ou après un saut (recalcul, retour sur la route).
            val vu = vus[couche]
            if (vu == null || System.currentTimeMillis() - imageVue > IMAGE_RECENTE_MS || kotlin.math.abs(metres - vu) > SAUT_AVANCE_M) vus[couche] = metres
        }
        style?.let { s ->
            // Le premier rognage d'un tracé : son dégradé posé (uni s'il n'y a pas de trafic), le rognage en dépend.
            if ((avant == null) != (metres == null)) degrade(s, src(couche, "lignes"), degradeDe(couche), degradeDe(couche, halo = true), lignes[couche]?.firstOrNull()?.lisere)
            rogne(s, couche)
        }
    }

    /** À chaque image où la flèche bouge (FournisseurPosition) : la flèche debout placée ; portée sur le tracé, le bleu rogné jusqu'à elle. */
    private fun repereMontre(point: PointGeo, cap: Double?) {
        pointFleche = point
        if (cap != null) capFleche = cap
        placeFleche()
        if (avancees.isEmpty()) return
        val s = style ?: return
        for ((c, m) in avancees) {
            val r = rognages[c] ?: continue
            val a = r.abscisse(point, vus[c] ?: m) ?: continue  // hors de l'itinéraire : le tracé ne bouge pas
            vus[c] = a
            imageVue = System.currentTimeMillis()
            rogne(s, c)
        }
    }

    /**
     * line-trim-offset [0, f] sur la ligne et son halo : de 0 à la flèche, le bleu n'est plus dessiné (le tracé pâle
     * dessous apparaît). Une seule propriété par calque, rien n'est redessiné. Refusé par le moteur : sans effet, le
     * tracé reste entier (il ne se redécoupe plus) ; à vérifier sur l'appareil.
     */
    private fun rogne(s: Style, c: Couche, force: Boolean = false) {
        val f = avancees[c]?.let { m -> rognages[c]?.fraction(vus[c] ?: m) } ?: 0.0
        if (!force && fractionsPosees[c] == f) return
        fractionsPosees[c] = f
        val v = valeur("[0.0,$f]") ?: return
        val l = src(c, "lignes")
        for (id in listOf(l, "$l-halo", "$l-lisere")) if (s.styleLayerExists(id)) runCatching { s.setStyleLayerProperty(id, "line-trim-offset", v) }
    }

    /**
     * Le dégradé de la couche : celui du trafic, sinon, rognée, la couleur de la ligne en dégradé uni (line-trim-offset
     * en a besoin). [halo] : celui de son halo (sa lueur : LigneCarte.degradeHalo, couleurHalo), sinon celui de la ligne.
     */
    private fun degradeDe(c: Couche, halo: Boolean = false): List<Pair<Double, String>>? {
        val l = lignes[c].orEmpty()
        val avec = l.firstOrNull { it.degrade.size >= 2 }
        if (avec != null) return if (halo && avec.degradeHalo.size >= 2) avec.degradeHalo else avec.degrade
        return if (c in avancees) l.firstOrNull()?.let { val k = if (halo) it.couleurHalo ?: it.couleur else it.couleur; listOf(0.0 to k, 1.0 to k) } else null
    }
    override fun zone(couche: Couche, zone: ZoneCarte?) { zones[couche] = zone; style?.let { remets(it, couche) } }
    override fun ecouteur(e: EcouteurCarte?) { ecouteur = e }

    private fun src(c: Couche, sorte: String) = "igor-${c.name.lowercase()}-$sorte"

    /** Les sources et calques d'Igor, une fois par style, dans l'ordre des couches (du dessous au-dessus). */
    private fun couches(s: Style) {
        for (c in Couche.entries) {
            val z = src(c, "zone"); val l = src(c, "lignes"); val p = src(c, "points")
            runCatching {
                s.addSource(geoJsonSource(z) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
                s.addLayer(fillLayer(z, z) { fillColor(Expression.get("couleur")); fillOpacity(Expression.get("opacite")); fillEmissiveStrength(1.0) })
                // Les hachures du voile d'Igor Sport (croquis 148), par-dessus sa couleur.
                if (hachures(s)) s.addLayer(fillLayer("$z-hachures", z) {
                    filter(Expression.eq(Expression.get("hachures"), Expression.literal(true)))
                    fillPattern(HACHURES); fillOpacity(0.5); fillEmissiveStrength(1.0)
                })
                // L'itinéraire : lineMetrics, pour les colorer selon le trafic en dégradé (line-gradient, DegradeTrafic).
                s.addSource(geoJsonSource(l) { featureCollection(FeatureCollection.fromFeatures(emptyList())); if (c.degradee) lineMetrics(true) })
                // Le liseré d'un sentier ou d'une ligne de transport, sous la ligne.
                pose(s, CalquesPoints.liseres("$l-lisere", l))
                s.addLayer(lineLayer("$l-halo", l) {
                    filter(Expression.eq(Expression.get("halo"), Expression.literal(true)))
                    lineColor(Expression.get("couleurHalo")); lineWidth(Expression.product(Expression.get("largeur"), Expression.literal(2.2)))
                    lineOpacity(0.28); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND); lineEmissiveStrength(1.0)
                })
                s.addLayer(lineLayer(l, l) {
                    filter(Expression.eq(Expression.get("pointillee"), Expression.literal(false)))
                    lineColor(Expression.get("couleur")); lineWidth(Expression.get("largeur")); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND)
                    lineEmissiveStrength(1.0)
                })
                s.addLayer(lineLayer("$l-tirets", l) {
                    filter(Expression.eq(Expression.get("pointillee"), Expression.literal(true)))
                    lineColor(Expression.get("couleur")); lineWidth(Expression.get("largeur")); lineDasharray(listOf(1.5, 1.5))
                    lineEmissiveStrength(1.0)
                })
                // L'itinéraire épouse la route : sa largeur et celle de son halo suivent le zoom (LargeurTrace).
                valeur(LargeurTrace.expression())?.let { s.setStyleLayerProperty(l, "line-width", it) }
                valeur(LargeurTrace.expression(2.2))?.let { s.setStyleLayerProperty("$l-halo", "line-width", it) }
                // Le numéro d'une ligne, le nom d'un sentier, écrits le long.
                pose(s, CalquesPoints.textes("$l-texte", l))
                s.addSource(geoJsonSource(p) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
                // Une couche bornée par le zoom (les stations, les incidents) : « minzoom » sur chacun de ses calques.
                val zmin = c.zoomMin
                s.addLayer(circleLayer("$p-pastille", p) {
                    filter(Expression.eq(Expression.get("image"), Expression.literal("")))
                    circleColor(Expression.get("couleur")); circleRadius(Expression.get("rayon"))
                    circleStrokeColor(Expression.get("bord")); circleStrokeWidth(2.0)
                    circleEmissiveStrength(1.0)
                })
                s.addLayer(symbolLayer(p, p) {
                    // Les épingles ont leur calque (la pointe sur le lieu) : ici, les pastilles rondes et les titres.
                    filter(Expression.eq(Expression.get("forme"), Expression.literal("")))
                    iconImage(Expression.get("image")); iconAllowOverlap(true)
                    textField(Expression.get("titre")); textSize(12.0); textOffset(listOf(0.0, 1.6)); textOptional(true)
                    textColor(android.graphics.Color.parseColor(PaletteExplorer.TEXTE))
                    textHaloColor(android.graphics.Color.parseColor(PaletteExplorer.FOND)); textHaloWidth(1.2)
                    iconEmissiveStrength(1.0); textEmissiveStrength(1.0)
                })
                // Les épingles d'Igor (les stations de transport en sont : pas de bulle), l'insigne d'une pastille, le prix au-dessus.
                pose(s, CalquesPoints.epingles("$p-epingle", p, enVoiture, zmin, sansTexte = c.sansTitres, trie = c.triee))
                pose(s, CalquesPoints.insignes("$p-insigne", p, gras = !secours, zoomMin = zmin))
                pose(s, CalquesPoints.etiquettes("$p-etiquette", p, zmin))
                // Les radars, les arrêts (déjà « allow-overlap » : jamais cachés par une collision) : quand ils se touchent,
                // le plus proche, la gare ou le métro devant par-dessus (la clé la plus haute est dessinée au-dessus,
                // symbol-z-order « auto ») ; le calque des épingles porte déjà sa clé ([CalquesPoints.epingles]).
                if (c.triee) regle(s, p, "symbol-sort-key", valeur("""["coalesce",["get","priorite"],0]"""))
                if (zmin != null) {
                    // Sous ce zoom, le moteur ne dessine plus rien de la couche, tout de suite (points, lignes, textes).
                    val borne = Value.valueOf(zmin)
                    for (id in listOf(z, "$l-lisere", "$l-halo", l, "$l-tirets", "$l-texte", "$p-pastille", p, "$p-epingle", "$p-insigne", "$p-etiquette"))
                        regle(s, id, "minzoom", borne)
                    // Et le zoom que demande chaque point (un arrêt de bus : 15), pour les pastilles rondes aussi.
                    regle(s, "$p-pastille", "filter", valeur(CalquesPoints.filtreAvecZoom("image", "")))
                    regle(s, p, "filter", valeur(CalquesPoints.filtreAvecZoom("forme", "")))
                }
            }
        }
    }

    private fun remets(s: Style, c: Couche) {
        runCatching {
            s.getSourceAs<GeoJsonSource>(src(c, "zone"))?.featureCollection(FeatureCollection.fromFeatures(listOfNotNull(zones[c]?.let(::zoneEnFeature))))
            s.getSourceAs<GeoJsonSource>(src(c, "lignes"))?.featureCollection(FeatureCollection.fromFeatures(lignes[c].orEmpty().map(::ligneEnFeature)))
            if (c.degradee) { degrade(s, src(c, "lignes"), degradeDe(c), degradeDe(c, halo = true), lignes[c]?.firstOrNull()?.lisere); rogne(s, c, force = true) }
            posePoints(s, c)
        }
    }

    /**
     * Le tracé de l'itinéraire selon le trafic (bleu, ambre, rouge, fondus : DegradeTrafic), sur la ligne et son halo ;
     * sans arrêts, la propriété est retirée et la couleur unie revient. line-gradient ne se règle que par calque : la
     * couche ITINERAIRE n'a qu'une ligne. Valable aussi sur la carte de secours (le même moteur, une autre feuille de style).
     */
    private fun degrade(s: Style, l: String, arrets: List<Pair<Double, String>>?, arretsHalo: List<Pair<Double, String>>? = arrets, lisere: String? = null) {
        // Le liseré du tracé (croquis 106 : blanc de jour, bleu nuit la nuit) : un dégradé uni, pour être rogné avec lui.
        if (s.styleLayerExists("$l-lisere")) runCatching {
            val uni = lisere?.takeIf { arrets != null && it.startsWith("#") }?.let { valeur(DegradeTrafic.expression(listOf(0.0 to it, 1.0 to it), lab = false)) }
            s.setStyleLayerProperty("$l-lisere", "line-gradient", uni ?: Value.nullValue())
        }
        // La ligne et son halo, chacun son dégradé (le halo du tracé de jour a sa lueur, croquis 120).
        for ((id, a) in listOf(l to arrets, "$l-halo" to arretsHalo)) {
            if (!s.styleLayerExists(id)) continue
            runCatching {
                if (a == null) { s.setStyleLayerProperty(id, "line-gradient", Value.nullValue()); return@runCatching }
                // Fondu dans l'espace Lab comme le site ; refusé par le moteur : en RVB.
                val lab = valeur(DegradeTrafic.expression(a))?.let { s.setStyleLayerProperty(id, "line-gradient", it) }
                if (lab == null || lab.isError) valeur(DegradeTrafic.expression(a, lab = false))?.let { s.setStyleLayerProperty(id, "line-gradient", it) }
            }
        }
    }

    private fun zoneEnFeature(z: ZoneCarte): Feature {
        fun anneau(l: List<PointGeo>) = (l + l.take(1)).map { Point.fromLngLat(it.lon, it.lat) }
        val anneaux = listOf(anneau(z.contour)) + z.trous.filter { it.size >= 3 }.map(::anneau)
        return Feature.fromGeometry(Polygon.fromLngLats(anneaux)).apply {
            addStringProperty("id", z.id); addStringProperty("couleur", z.couleur); addNumberProperty("opacite", z.opacite)
            addBooleanProperty("hachures", z.hachures)
        }
    }

    private fun ligneEnFeature(l: LigneCarte): Feature =
        Feature.fromGeometry(LineString.fromLngLats(l.points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
            addStringProperty("id", l.id); addStringProperty("couleur", l.couleur); addNumberProperty("largeur", l.largeurDp)
            addStringProperty("couleurHalo", l.couleurHalo ?: l.couleur)
            addBooleanProperty("pointillee", l.pointillee); addBooleanProperty("halo", l.halo); addBooleanProperty("echelle", l.echelle)
            addStringProperty("lisere", l.lisere.orEmpty()); addStringProperty("texte", l.texte.orEmpty())
        }

    private fun pointEnFeature(s: Style, p: PointCarte): Feature {
        val forme = p.forme
        // Une épingle (la forme de sa famille), sinon la pastille ronde d'un pictogramme, sinon une pastille seule.
        // Une station d'igor-geo : sa plaque (croquis 159 B), sinon, dessin refusé, sa pastille ronde.
        val plaque = p.plaque?.let { plaqueImage(s, it) } ?: p.jeton?.let { jetonImage(s, it) }
        val image = (plaque ?: if (forme != null) epingle(s, forme, p.picto, p.couleur) else p.picto?.let { image(s, it, p.couleur, p.grand, p.hexagone) }).orEmpty()
        return Feature.fromGeometry(Point.fromLngLat(p.position.lon, p.position.lat)).apply {
            addStringProperty("id", p.id); addStringProperty("couleur", p.couleur); addStringProperty("image", image)
            addStringProperty("titre", if (p.jeton != null) "" else p.titre.orEmpty()); addNumberProperty("rayon", p.rayonDp ?: if (p.grand) 9f else 6f)
            // Sans image d'épingle (dessin refusé) : la pastille ronde, pas rien.
            addStringProperty("forme", if (plaque == null && forme != null && image.isNotEmpty()) forme.cle else "")
            addStringProperty("insigne", p.insigne.orEmpty()); addStringProperty("encre", Gares.encre(p.couleur))
            addStringProperty("bord", if (p.insigne != null) "#FFFFFF" else PaletteExplorer.TEXTE)
            addStringProperty("etiquette", p.etiquette.orEmpty())
            // Le zoom sous lequel ce point ne se montre pas (0 : celui de sa couche seulement).
            addNumberProperty("zmin", p.zoomMin ?: 0.0)
            // L'ordre de dessin dans la couche (les radars : le plus proche devant au-dessus).
            addNumberProperty("priorite", p.priorite ?: 0.0)
        }
    }

    /** La plaque d'une station (lettre du mode, pastilles des lignes), faite une fois par style. */
    private fun plaqueImage(s: Style, p: PlaqueArret): String? {
        val nom = PlaquesArrets.nom(p)
        if (nom in images) return nom
        if (runCatching { s.addImage(nom, DessinPlaque.image(p, densite, policePlaques)) }.isFailure) return null
        images += nom
        return nom
    }

    /** Une pastille de la route et son mot (croquis 247), faite une fois par style. */
    private fun jetonImage(s: Style, j: work.igor.explorer.ecrans.carte.JetonRoute): String? {
        val nom = work.igor.explorer.ecrans.ui.DessinJeton.nom(j)
        if (nom in images) return nom
        if (runCatching { s.addImage(nom, work.igor.explorer.ecrans.ui.DessinJeton.image(j, densite, policePlaques)) }.isFailure) return null
        images += nom
        return nom
    }

    /** L'épingle d'une famille, de cette couleur (celle de la famille, sauf mention), faite une fois par style. */
    private fun epingle(s: Style, forme: Famille, picto: String?, couleur: String): String? {
        val nom = "igor-epingle-${forme.cle}-${picto.orEmpty()}-${couleur.removePrefix("#")}"
        if (nom in images) return nom
        if (runCatching { s.addImage(nom, ImagesCarte.epingle(forme, picto, couleur, densite)) }.isFailure) return null
        images += nom
        return nom
    }

    /** Le motif des hachures (rayures claires en biais), ajouté une fois par style ; false s'il est refusé. */
    private fun hachures(s: Style): Boolean {
        if (HACHURES in images) return true
        val cote = (12 * densite).toInt().coerceAtLeast(8)
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(150, 255, 255, 255); strokeWidth = 1.5f * densite; style = Paint.Style.STROKE }
        // Trois traits en biais : le motif se raccorde d'une tuile à l'autre.
        c.drawLine(0f, cote.toFloat(), cote.toFloat(), 0f, p)
        c.drawLine(-cote / 2f, cote / 2f, cote / 2f, -cote / 2f, p)
        c.drawLine(cote / 2f, cote * 1.5f, cote * 1.5f, cote / 2f, p)
        if (runCatching { s.addImage(HACHURES, b) }.isFailure) return false
        images += HACHURES
        return true
    }

    /** La pastille d'un pictogramme : un rond de la couleur, le dessin en clair, un filet clair (fait une fois). */
    private fun image(s: Style, picto: String, couleur: String, grand: Boolean, hexagone: Boolean = false): String? {
        val nom = "igor-$picto-${couleur.removePrefix("#")}-${if (grand) "g" else "p"}${if (hexagone) "-hex" else ""}"
        if (nom in images) return nom
        val chemin = Pictos.chemin(picto)?.asAndroidPath() ?: return null
        val cote = ((if (grand) 36 else 26) * densite).toInt()
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val pinceau = Paint(Paint.ANTI_ALIAS_FLAG)
        pinceau.color = android.graphics.Color.parseColor(PaletteExplorer.TEXTE)
        if (hexagone) c.drawPath(hexagone(cote / 2f, cote / 2f), pinceau) else c.drawCircle(cote / 2f, cote / 2f, cote / 2f, pinceau)
        pinceau.color = android.graphics.Color.parseColor(couleur)
        if (hexagone) c.drawPath(hexagone(cote / 2f, cote / 2f - 2 * densite), pinceau) else c.drawCircle(cote / 2f, cote / 2f, cote / 2f - 2 * densite, pinceau)
        val echelle = cote * 0.58f / 24f
        chemin.transform(Matrix().apply { setScale(echelle, echelle); postTranslate(cote * 0.21f, cote * 0.21f) })
        pinceau.color = android.graphics.Color.parseColor(PaletteExplorer.TEXTE)
        c.drawPath(chemin, pinceau)
        if (runCatching { s.addImage(nom, b) }.isFailure) return null
        images += nom
        return nom
    }

    /** Un hexagone pointe en haut, de centre (m, m) et de rayon [r] (la balise d'un départ, croquis 148). */
    private fun hexagone(m: Float, r: Float) = android.graphics.Path().apply {
        for (i in 0 until 6) {
            val a = Math.toRadians(-90.0 + 60.0 * i)
            val x = m + r * kotlin.math.cos(a).toFloat(); val y = m + r * kotlin.math.sin(a).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    // --- les touches ---
    /**
     * Les lieux de Mapbox (jeu « poi » de l'import « basemap » du style Standard) : leur toucher ouvre leur fiche, comme
     * sur le site (gps-core.js, addInteraction « igor-poi »). Depuis que leurs étiquettes ne sont plus montrées (les
     * épingles d'Igor dans les deux thèmes), cette interaction ne sert que si le style en montre malgré tout. Dans le moteur (v11.36), une interaction sur un jeu passe
     * avant le toucher de la carte (OnMapClickListener, une interaction « carte » appelée en dernier) et l'arrête si elle
     * rend true : les points d'Igor dessus sont donc cherchés ici aussi. Écrit d'après les sources du SDK, pas essayé
     * sur l'appareil ; si l'interaction est refusée (style sans ce jeu), la carte garde son toucher ordinaire.
     */
    @OptIn(MapboxExperimental::class)
    private fun ecouteLesLieux() {
        runCatching {
            carte.addInteraction(ClickInteraction.featureset("poi", "basemap") { f, contexte ->
                val p = f.geometry as? Point ?: return@featureset false
                val pr = f.properties
                val lieu = PoisMapbox.lieu(
                    pr.optString("name").ifBlank { pr.optString("name_fr") }, pr.optString("maki"), pr.optString("class"), pr.optString("group"),
                    PointGeo(p.latitude(), p.longitude()), null,
                ) ?: return@featureset false
                resous(contexte.screenCoordinate, lieu.position, long = false, lieu = lieu)
                true
            })
        }
    }

    private fun touche(p: Point, long: Boolean) {
        val pixel = carte.pixelForCoordinate(p)
        if (long || maquette?.touche(pixel) != true) resous(pixel, PointGeo(p.latitude(), p.longitude()), long, null)
    }

    /**
     * Ce que le doigt a touché, dans l'ordre : un point d'Igor, sinon le lieu de Mapbox (son épingle d'Igor, un point
     * de vue, un arrêt), sinon la carte (ou l'appui long).
     */
    private fun resous(pixel: ScreenCoordinate, ou: PointGeo, long: Boolean, lieu: Lieu?) {
        val e = ecouteur ?: return
        val calquesDePoints = Couche.entries.reversed().flatMap { listOf("${src(it, "points")}-epingle", src(it, "points"), "${src(it, "points")}-pastille") }
        val calquesDuFond = listOf(Epingles.CALQUE_LIEUX, Epingles.CALQUE_VUES, Epingles.CALQUE_ARRETS).filter { style?.styleLayerExists(it) == true }
        val calquesSport = departs.touchables.filter { style?.styleLayerExists(it) == true }
        carte.queryRenderedFeatures(RenderedQueryGeometry(pixel), RenderedQueryOptions(calquesDePoints + calquesSport + calquesDuFond, null)) { r ->
            val trouve = r.value?.firstNotNullOfOrNull { q ->
                val couche = Couche.entries.firstOrNull { q.queriedFeature.source == src(it, "points") } ?: return@firstNotNullOfOrNull null
                val id = texte(q.queriedFeature.feature, "id") ?: return@firstNotNullOfOrNull null
                couche to id
            }
            val duFond = lieu ?: r.value?.firstNotNullOfOrNull { q -> runCatching { lieuDuFond(q.queriedFeature.source, q.queriedFeature.sourceLayer, q.queriedFeature.feature) }.getOrNull() }
            val sport = r.value.orEmpty()
            vue.post {
                when {
                    trouve != null && !long -> e.pointTouche(trouve.first, trouve.second)
                    !long && departs.touche(sport, carte.cameraState.zoom, e) -> {}
                    long -> e.appuiLong(ou)
                    duFond != null -> e.lieuTouche(duFond)
                    else -> e.carteTouchee(ou)
                }
            }
        }
    }

    /** Une épingle du fond touchée (un lieu de Mapbox, un arrêt, un point de vue), lue comme un lieu d'Igor. */
    private fun lieuDuFond(source: String, calque: String?, f: Feature): Lieu? {
        if (source != Epingles.SOURCE_MAPBOX && source != Epingles.SOURCE_OSM) return null
        val p = f.geometry() as? Point ?: return null
        val ou = PointGeo(p.latitude(), p.longitude())
        val nom = texte(f, "name_fr")?.takeIf { it.isNotBlank() } ?: texte(f, "name")
        return when (calque) {
            "poi_label" -> PoisMapbox.lieu(nom, texte(f, "maki"), texte(f, "class"), null, ou, null)
            "transit_stop_label" -> Epingles.arret(nom, texte(f, "mode"), ou)
            "poi" -> PoisMapbox.lieu(nom?.takeIf { it.isNotBlank() } ?: "Point de vue", null, null, null, ou, null)?.copy(classe = "viewpoint", sousClasse = "viewpoint")
            else -> null
        }
    }

    private companion object {
        const val TRAFIC = "igor-trafic"
        const val HACHURES = "igor-hachures"
        /** Le point du véhicule en route : à 75 % de la hauteur de la carte, en partant du haut. */
        const val POINT_EN_ROUTE = 0.75
        const val RELIEF = "igor-relief"
        const val OMBRAGE = "igor-ombrage"
        /** Le zoom du suivi quand le guidage n'en donne pas. */
        const val ZOOM_SUIVI = 16.0
        /** Sans image de la flèche depuis 0,5 s, la position du guidage fait le rognage (Carte.avance). */
        const val IMAGE_RECENTE_MS = 500L
        /** Un écart plus grand entre le guidage et la flèche montrée : un saut, le guidage a raison. */
        const val SAUT_AVANCE_M = 100.0
        /** Le calque qui garde chargées les tuiles des lieux de Mapbox (il ne dessine rien), dès le zoom 14. */
        /** Le nom du style de la maquette, à la place d'une adresse. */
        private const val MAQUETTE = "igor-maquette"
        val VEILLE_JSON = """{"id":"igor-mbx-veille","type":"circle","source":"${Epingles.SOURCE_MAPBOX}","source-layer":"poi_label","minzoom":14,"paint":{"circle-radius":1,"circle-opacity":0}}"""
    }
}
