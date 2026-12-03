package work.igor.explorer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import com.mapbox.bindgen.Value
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
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.maps.plugin.viewport.ViewportStatus
import com.mapbox.maps.plugin.viewport.ViewportStatusObserver
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateBearing
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateOptions
import com.mapbox.maps.plugin.viewport.viewport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.PoisMapbox
import work.igor.commun.explorer.StylesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.carte.ZoneCarte
import work.igor.explorer.ecrans.ui.Pictos

/**
 * La Carte d'Explorer sur le moteur de Mapbox (Maps SDK v11). Le plus mince possible : les décisions (palette,
 * styles des autres fonds, éclairage, réglages) sont dans `commun` et `explorer-ecrans` ; ici, seulement les appels
 * au moteur.
 *
 * - Deux thèmes, tous deux sur Mapbox Standard (PaletteExplorer.configStandard) : IGOR (le style donné par igor-geo
 *   ou Standard, recoloré en noir) et MAPBOX (Standard tel quel, éclairé au choix). Changer de thème recharge le style
 *   (aucune couleur d'Igor ne reste) ; changer d'éclairage, non. Les lieux de Mapbox sont montrés dans les deux, et
 *   leur toucher (interaction sur le jeu « poi » de l'import « basemap », comme la carte du site) ouvre leur fiche.
 * - Secours : si le style de Mapbox ne se charge pas (jeton refusé, Mapbox injoignable), la carte d'Igor servie par
 *   igor-geo (spare), par la porte signée du site (SignatureSite, posée seulement alors), jusqu'à la fermeture.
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
    /** Le style Mapbox donné par igor-geo (« mapbox://styles/… »), ou null pour Standard. */
    private val styleMapbox: String?,
    private val scope: CoroutineScope,
) : Carte {
    val vue: MapView = MapView(context, MapInitOptions(context, styleUri = null))
    private val carte get() = vue.mapboxMap
    private val densite = context.resources.displayMetrics.density

    private var ecouteur: EcouteurCarte? = null
    private var style: Style? = null
    /** Le thème demandé, et celui dont le style est chargé (ou en train de l'être). */
    private var theme: ThemeCarte = ThemeCarte.IGOR
    private var themeCharge: ThemeCarte? = null
    /** Mapbox n'a pas chargé : la carte de secours d'Igor (spare), jusqu'à la fermeture ; et son éclairage chargé (clair ?). */
    private var secours = false
    private var secoursClair: Boolean? = null
    private var eclairage: Eclairage = Eclairage.NUIT
    private var calques: Set<Calque> = emptySet()
    private var penche = true
    private var suivi = false
    private var orientation = Orientation.ROUTE
    private val points = mutableMapOf<Couche, List<PointCarte>>()
    private val lignes = mutableMapOf<Couche, List<LigneCarte>>()
    private val zones = mutableMapOf<Couche, ZoneCarte?>()
    private val images = mutableSetOf<String>()
    private var dernierePosition = 0L
    /** La signature posée par cette carte (SignatureSite), tant que le fond passe par le site. */
    private var signature: SignatureSite? = null

    init {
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
        carte.subscribeMapIdle { ecouteur?.cameraBougee(camera(), false) }
        // Le style de Mapbox refusé ou injoignable : la carte de secours d'Igor, si igor-geo est là.
        carte.subscribeMapLoadingError { e ->
            if (e.type == MapLoadingErrorType.STYLE && !secours && geo != null) vue.post { passeAuSecours() }
        }
        ecouteLesLieux()
    }

    // --- le thème ---
    override fun theme(theme: ThemeCarte, eclairage: Eclairage) {
        this.theme = theme
        this.eclairage = eclairage
        if (secours) { secoursEclaire(); return }
        val s = style
        if (themeCharge == theme) { s?.let(::recolore); return }
        themeCharge = theme
        // Le thème Mapbox : Standard tel quel ; le thème Igor : le style d'igor-geo s'il en donne un, sinon Standard.
        charge(if (theme == ThemeCarte.MAPBOX) Style.STANDARD else styleMapbox ?: Style.STANDARD)
    }

    private fun passeAuSecours() {
        secours = true
        themeCharge = null
        signe(true)
        secoursEclaire()
    }

    /** La carte de secours, de jour ou de nuit (le thème Mapbox éclairé clair : de jour ; sinon de nuit). */
    private fun secoursEclaire() {
        val clair = theme == ThemeCarte.MAPBOX && eclairage.clair
        if (secoursClair == clair) return
        secoursClair = clair
        styleDuSite("spare/style.json", mapOf("t" to if (clair) "jour" else "nuit", "b3" to "1"))
    }

    /** La signature des requêtes du moteur : posée seulement pour la carte de secours (par le site), jamais pour Mapbox. */
    private fun signe(parLeSite: Boolean) {
        if (parLeSite) {
            if (signature == null) signature = SignatureSite.pose(geo)
        } else {
            SignatureSite.retire(signature)
            signature = null
        }
    }

    /** La carte s'en va (l'écran quitte) : sa signature est retirée, si c'est encore elle qui est posée. */
    fun ferme() {
        SignatureSite.retire(signature)
        signature = null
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
        carte.loadStyle(styleOuAdresse) { s ->
            style = s
            images.clear()
            if (!secours) recolore(s)
            calquesDuMoteur(s)
            couches(s)
            Couche.entries.forEach { remets(s, it) }
        }
    }

    /** Le style Standard au thème choisi : une propriété que ce style ne connaît pas est refusée sans dommage. */
    private fun recolore(s: Style) {
        for ((nom, v) in PaletteExplorer.configStandard(theme, eclairage)) {
            val valeur = when (v) { is Boolean -> Value.valueOf(v); else -> Value.valueOf(v.toString()) }
            runCatching { s.setStyleImportConfigProperty("basemap", nom, valeur) }
        }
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
                s.setTerrain(terrain(RELIEF) { exaggeration(1.3) })
            } else if (s.styleSourceExists(RELIEF)) {
                s.removeTerrain()
                if (s.styleLayerExists(OMBRAGE)) s.removeStyleLayer(OMBRAGE)
                s.removeStyleSource(RELIEF)
            }
        }
    }

    // --- la caméra ---
    override fun vue3d(oui: Boolean) {
        penche = oui
        if (suivi) suis() else carte.easeTo(CameraOptions.Builder().pitch(if (oui) 60.0 else 0.0).build(), mapAnimationOptions { duration(600L) })
    }

    override fun suivi(actif: Boolean, orientation: Orientation) {
        suivi = actif
        this.orientation = orientation
        if (actif) suis() else vue.viewport.idle()
    }

    private fun suis() {
        val vp = vue.viewport
        vp.transitionTo(vp.makeFollowPuckViewportState(
            FollowPuckViewportStateOptions.Builder()
                .bearing(if (orientation == Orientation.ROUTE) FollowPuckViewportStateBearing.SyncWithLocationPuck else FollowPuckViewportStateBearing.Constant(0.0))
                .pitch(if (penche) 60.0 else 0.0)
                .zoom(zoomSuivi ?: 16.0)
                .build(),
        ))
    }

    override fun nord() {
        carte.easeTo(CameraOptions.Builder().bearing(0.0).build(), mapAnimationOptions { duration(500L) })
    }

    override fun recentre(point: PointGeo, zoom: Double?) {
        suivi = false
        vue.viewport.idle()
        carte.easeTo(CameraOptions.Builder().center(Point.fromLngLat(point.lon, point.lat)).apply { if (zoom != null) zoom(zoom) }.build(), mapAnimationOptions { duration(700L) })
    }

    override fun cadre(points: List<PointGeo>, margeDp: Int) {
        if (points.isEmpty()) return
        suivi = false
        vue.viewport.idle()
        val m = (margeDp * densite).toDouble()
        @Suppress("DEPRECATION")
        val c = carte.cameraForCoordinates(points.map { Point.fromLngLat(it.lon, it.lat) }, CameraOptions.Builder().build(), EdgeInsets(m, m, m, m), null, null)
        carte.easeTo(c, mapAnimationOptions { duration(700L) })
    }

    override fun marges(hautDp: Int, basDp: Int) =
        carte.setCamera(CameraOptions.Builder().padding(EdgeInsets((hautDp * densite).toDouble(), 0.0, (basDp * densite).toDouble(), 0.0)).build())

    private fun camera(): CameraCarte {
        val c = carte.cameraState
        return CameraCarte(PointGeo(c.center.latitude(), c.center.longitude()), c.zoom, c.bearing, c.pitch)
    }

    // --- le zoom du suivi (selon la vitesse, pendant le guidage) et le repère : point rouge, flèche rouge en voiture ---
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
    }

    /** Le repère du croquis 59/60 : la flèche rouge liserée (52 dp, son ombre), ou le point rouge et son halo. */
    private fun repere(): LocationPuck2D {
        val d = densite
        val rouge = android.graphics.Color.parseColor(PaletteExplorer.ROUGE)
        val clair = android.graphics.Color.parseColor(PaletteExplorer.TEXTE)
        val pinceau = Paint(Paint.ANTI_ALIAS_FLAG)
        val image = if (fleche) {
            val b = Bitmap.createBitmap((52 * d).toInt(), (52 * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(d, d)
            pinceau.color = android.graphics.Color.argb(115, 0, 0, 0)
            c.drawOval(9f, 34f, 43f, 46f, pinceau)
            val chemin = android.graphics.Path().apply { moveTo(26f, 4f); lineTo(44f, 42f); lineTo(26f, 33f); lineTo(8f, 42f); close() }
            pinceau.color = rouge; pinceau.style = Paint.Style.FILL
            c.drawPath(chemin, pinceau)
            pinceau.color = clair; pinceau.style = Paint.Style.STROKE; pinceau.strokeWidth = 3f; pinceau.strokeJoin = Paint.Join.ROUND
            c.drawPath(chemin, pinceau)
            b
        } else {
            val b = Bitmap.createBitmap((42 * d).toInt(), (42 * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(d, d)
            pinceau.color = android.graphics.Color.argb(77, android.graphics.Color.red(rouge), android.graphics.Color.green(rouge), android.graphics.Color.blue(rouge))
            c.drawCircle(21f, 21f, 21f, pinceau)
            pinceau.color = clair; c.drawCircle(21f, 21f, 12f, pinceau)
            pinceau.color = rouge; c.drawCircle(21f, 21f, 9f, pinceau)
            b
        }
        return LocationPuck2D(topImage = ImageHolder.from(image))
    }

    // --- la position du téléphone ---
    fun allumePosition() {
        vue.location.apply {
            locationPuck = repere()
            puckBearingEnabled = true
            puckBearing = PuckBearing.COURSE
            enabled = true
            var cap: Double? = null
            addOnIndicatorBearingChangedListener { cap = it }
            addOnIndicatorPositionChangedListener { p ->
                val t = System.currentTimeMillis()
                if (t - dernierePosition < 1000) return@addOnIndicatorPositionChangedListener
                dernierePosition = t
                ecouteur?.position(PositionCarte(PointGeo(p.latitude(), p.longitude()), cap, null, null, t))
            }
        }
    }

    // --- points, lignes, zones ---
    override fun points(couche: Couche, points: List<PointCarte>) { this.points[couche] = points; style?.let { remets(it, couche) } }
    override fun lignes(couche: Couche, lignes: List<LigneCarte>) { this.lignes[couche] = lignes; style?.let { remets(it, couche) } }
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
                s.addSource(geoJsonSource(l) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
                s.addLayer(lineLayer("$l-halo", l) {
                    filter(Expression.eq(Expression.get("halo"), Expression.literal(true)))
                    lineColor(Expression.get("couleur")); lineWidth(Expression.product(Expression.get("largeur"), Expression.literal(2.2)))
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
                s.addSource(geoJsonSource(p) { featureCollection(FeatureCollection.fromFeatures(emptyList())) })
                s.addLayer(circleLayer("$p-pastille", p) {
                    filter(Expression.eq(Expression.get("image"), Expression.literal("")))
                    circleColor(Expression.get("couleur")); circleRadius(Expression.get("rayon"))
                    circleStrokeColor(android.graphics.Color.parseColor(PaletteExplorer.TEXTE)); circleStrokeWidth(2.0)
                    circleEmissiveStrength(1.0)
                })
                s.addLayer(symbolLayer(p, p) {
                    iconImage(Expression.get("image")); iconAllowOverlap(true)
                    textField(Expression.get("titre")); textSize(12.0); textOffset(listOf(0.0, 1.6)); textOptional(true)
                    textColor(android.graphics.Color.parseColor(PaletteExplorer.TEXTE))
                    textHaloColor(android.graphics.Color.parseColor(PaletteExplorer.FOND)); textHaloWidth(1.2)
                    iconEmissiveStrength(1.0); textEmissiveStrength(1.0)
                })
            }
        }
    }

    private fun remets(s: Style, c: Couche) {
        runCatching {
            s.getSourceAs<GeoJsonSource>(src(c, "zone"))?.featureCollection(FeatureCollection.fromFeatures(listOfNotNull(zones[c]?.let(::zoneEnFeature))))
            s.getSourceAs<GeoJsonSource>(src(c, "lignes"))?.featureCollection(FeatureCollection.fromFeatures(lignes[c].orEmpty().map(::ligneEnFeature)))
            s.getSourceAs<GeoJsonSource>(src(c, "points"))?.featureCollection(FeatureCollection.fromFeatures(points[c].orEmpty().map { pointEnFeature(s, it) }))
        }
    }

    private fun zoneEnFeature(z: ZoneCarte): Feature {
        val anneau = (z.contour + z.contour.take(1)).map { Point.fromLngLat(it.lon, it.lat) }
        return Feature.fromGeometry(Polygon.fromLngLats(listOf(anneau))).apply {
            addStringProperty("id", z.id); addStringProperty("couleur", z.couleur); addNumberProperty("opacite", z.opacite)
        }
    }

    private fun ligneEnFeature(l: LigneCarte): Feature =
        Feature.fromGeometry(LineString.fromLngLats(l.points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
            addStringProperty("id", l.id); addStringProperty("couleur", l.couleur); addNumberProperty("largeur", l.largeurDp)
            addBooleanProperty("pointillee", l.pointillee); addBooleanProperty("halo", l.halo)
        }

    private fun pointEnFeature(s: Style, p: PointCarte): Feature {
        val image = p.picto?.let { image(s, it, p.couleur, p.grand) }.orEmpty()
        return Feature.fromGeometry(Point.fromLngLat(p.position.lon, p.position.lat)).apply {
            addStringProperty("id", p.id); addStringProperty("couleur", p.couleur); addStringProperty("image", image)
            addStringProperty("titre", p.titre.orEmpty()); addNumberProperty("rayon", if (p.grand) 9 else 6)
        }
    }

    /** La pastille d'un pictogramme : un rond de la couleur, le dessin en clair, un filet clair (fait une fois). */
    private fun image(s: Style, picto: String, couleur: String, grand: Boolean): String? {
        val nom = "igor-$picto-${couleur.removePrefix("#")}-${if (grand) "g" else "p"}"
        if (nom in images) return nom
        val chemin = Pictos.chemin(picto)?.asAndroidPath() ?: return null
        val cote = ((if (grand) 36 else 26) * densite).toInt()
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val pinceau = Paint(Paint.ANTI_ALIAS_FLAG)
        pinceau.color = android.graphics.Color.parseColor(PaletteExplorer.TEXTE)
        c.drawCircle(cote / 2f, cote / 2f, cote / 2f, pinceau)
        pinceau.color = android.graphics.Color.parseColor(couleur)
        c.drawCircle(cote / 2f, cote / 2f, cote / 2f - 2 * densite, pinceau)
        val echelle = cote * 0.58f / 24f
        chemin.transform(Matrix().apply { setScale(echelle, echelle); postTranslate(cote * 0.21f, cote * 0.21f) })
        pinceau.color = android.graphics.Color.parseColor(PaletteExplorer.TEXTE)
        c.drawPath(chemin, pinceau)
        if (runCatching { s.addImage(nom, b) }.isFailure) return null
        images += nom
        return nom
    }

    // --- les touches ---
    /**
     * Les lieux de Mapbox (jeu « poi » de l'import « basemap » du style Standard) : leur toucher ouvre leur fiche, comme
     * sur le site (gps-core.js, addInteraction « igor-poi »). Dans le moteur (v11.36), une interaction sur un jeu passe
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

    private fun touche(p: Point, long: Boolean) = resous(carte.pixelForCoordinate(p), PointGeo(p.latitude(), p.longitude()), long, null)

    /** Ce que le doigt a touché, dans l'ordre : un point d'Igor, sinon le lieu de Mapbox, sinon la carte (ou l'appui long). */
    private fun resous(pixel: ScreenCoordinate, ou: PointGeo, long: Boolean, lieu: Lieu?) {
        val e = ecouteur ?: return
        val calquesDePoints = Couche.entries.reversed().flatMap { listOf(src(it, "points"), "${src(it, "points")}-pastille") }
        carte.queryRenderedFeatures(RenderedQueryGeometry(pixel), RenderedQueryOptions(calquesDePoints, null)) { r ->
            val trouve = r.value?.firstNotNullOfOrNull { q ->
                val id = q.queriedFeature.feature.getStringProperty("id") ?: return@firstNotNullOfOrNull null
                val couche = Couche.entries.firstOrNull { q.queriedFeature.source == src(it, "points") } ?: return@firstNotNullOfOrNull null
                couche to id
            }
            vue.post {
                when {
                    trouve != null && !long -> e.pointTouche(trouve.first, trouve.second)
                    long -> e.appuiLong(ou)
                    lieu != null -> e.lieuTouche(lieu)
                    else -> e.carteTouchee(ou)
                }
            }
        }
    }

    private companion object {
        const val TRAFIC = "igor-trafic"
        const val RELIEF = "igor-relief"
        const val OMBRAGE = "igor-ombrage"
    }
}
