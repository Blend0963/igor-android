package work.igor.explorer

import android.content.Context
import android.view.View
import com.mapbox.bindgen.Value
import com.mapbox.common.MapboxOptions
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineCap
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import work.igor.commun.explorer.Cadrage
import work.igor.commun.explorer.MargesCadre
import work.igor.commun.montre.pointsDeLigne

/**
 * La carte d'une séance de la montre (page Sport du téléphone), avec le vrai moteur de Mapbox : le tracé coloré en
 * dégradé (line-gradient, comme l'itinéraire selon le trafic dans CarteMapbox), cadré sur la séance.
 *
 * Appelée par le téléphone par réflexion (le module explorer n'est pas toujours construit) : des méthodes statiques
 * qui ne prennent que des types d'Android et des chaînes. La ligne (GeoJSON) et l'expression du dégradé sont faites
 * dans commun (`ligneGeoJson`, `Coloration.expression`). Sans jeton Mapbox en mémoire (Explorer pas encore ouvert),
 * [pret] rend faux : le téléphone dessine le tracé lui-même, demande le jeton au site et le donne par [prepare].
 */
object SeanceCarte {
    private const val SOURCE = "igor-seance"
    private const val CALQUE = "igor-seance-ligne"
    private const val HALO = "igor-seance-halo"

    /** La marge autour du tracé dans l'aperçu (dp). */
    private const val MARGE = 28

    @JvmStatic
    fun pret(): Boolean = runCatching { MapboxOptions.accessToken.isNotBlank() }.getOrDefault(false)

    /**
     * Le jeton public de Mapbox, demandé au site par le téléphone quand Explorer n'a pas encore été ouvert (comme
     * ExplorerActivity : gardé en mémoire seulement, jamais écrit). Un jeton déjà là n'est pas remplacé.
     */
    @JvmStatic
    fun prepare(jeton: String) {
        if (!jeton.startsWith("pk.")) return
        runCatching { if (MapboxOptions.accessToken.isBlank()) MapboxOptions.accessToken = jeton }
    }

    /**
     * [geojson] : la ligne que le téléphone fait avec `ligneGeoJson` (une Feature). Elle était lue comme une LineString
     * seule, ce qui échouait : ni tracé, et la caméra de repli sur la France entière (défaut du 11 décembre 2026). Les
     * points sont maintenant lus par commun (`pointsDeLigne`, essayé avec ce que le téléphone envoie).
     *
     * L'ordre : style chargé → tracé ajouté → cadrage (Cadrage, commun) quand la carte a sa taille.
     */
    @JvmStatic
    fun vue(context: Context, geojson: String, expression: String): View {
        val vue = MapView(context)
        // Ni marque, ni « i », ni échelle, ni boussole (choix de l'utilisateur, comme dans Explorer).
        vue.logo.enabled = false
        vue.attribution.enabled = false
        vue.scalebar.enabled = false
        vue.compass.enabled = false
        val carte = vue.mapboxMap
        val points = pointsDeLigne(geojson)
        val ligne = points.takeIf { it.size >= 2 }?.let { l -> LineString.fromLngLats(l.map { Point.fromLngLat(it.lon, it.lat) }) }
        // En attendant le style et la taille : déjà sur le tracé (jamais la France entière).
        points.firstOrNull()?.let { carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(it.lon, it.lat)).zoom(13.0).build()) }
        carte.loadStyle(Style.DARK) { s ->
            runCatching {
                // lineMetrics : line-progress existe, le dégradé suit la longueur de la ligne.
                s.addSource(geoJsonSource(SOURCE) { if (ligne != null) geometry(ligne); lineMetrics(true) })
                s.addLayer(lineLayer(HALO, SOURCE) {
                    lineColor("#000000"); lineOpacity(0.45); lineWidth(9.0); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND)
                })
                s.addLayer(lineLayer(CALQUE, SOURCE) {
                    lineColor("#59D0E0"); lineWidth(5.0); lineCap(LineCap.ROUND); lineJoin(LineJoin.ROUND); lineEmissiveStrength(1.0)
                })
                degrade(s, expression)
            }
            vue.quandMesuree {
                val d = context.resources.displayMetrics.density.toDouble()
                Cadrage.camera(points, vue.width / d, vue.height / d, MargesCadre(MARGE))?.let { c ->
                    carte.setCamera(CameraOptions.Builder().center(Point.fromLngLat(c.centre.lon, c.centre.lat)).zoom(c.zoom).bearing(0.0).pitch(0.0).build())
                }
            }
        }
        vue.tag = expression
        return vue
    }

    /** Une autre coloration (Effort, Allure, Pente…) : seul le dégradé change, la caméra reste. */
    @JvmStatic
    fun colore(view: View, expression: String) {
        val vue = view as? MapView ?: return
        if (vue.tag == expression) return
        vue.tag = expression
        vue.mapboxMap.style?.let { degrade(it, expression) }
    }

    private fun degrade(s: Style, expression: String) {
        if (!s.styleLayerExists(CALQUE)) return
        runCatching {
            if (expression.isBlank()) { s.setStyleLayerProperty(CALQUE, "line-gradient", Value.nullValue()); return@runCatching }
            Value.fromJson(expression).value?.let { s.setStyleLayerProperty(CALQUE, "line-gradient", it) }
        }
    }
}
