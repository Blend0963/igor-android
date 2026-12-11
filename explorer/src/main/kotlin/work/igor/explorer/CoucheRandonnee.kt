package work.igor.explorer

import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.Layer
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.addLayerBelow
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.generated.rasterLayer
import com.mapbox.maps.extension.style.layers.properties.generated.LineJoin
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.rasterSource
import com.mapbox.maps.extension.style.sources.generated.vectorSource
import work.igor.commun.explorer.PaletteUsages
import work.igor.commun.explorer.SentiersWaymarked
import work.igor.commun.explorer.VueRandonnee

/**
 * La randonnée sur la carte Mapbox (conception GPS du 10 décembre 2026, § 5 et 6) :
 * - la couche raster des sentiers de Waymarked Trails (tuiles 256 px, zoom 8 à 17, attribution), quand le calque
 *   Sentiers est allumé ou le thème Randonnée choisi ; elle vient sur tous les fonds (Mapbox ou carte de secours) ;
 * - les courbes de niveau de Mapbox (« mapbox-terrain-v2 », calque « contour ») dès le zoom 12, avec le thème
 *   Randonnée, seulement sur le fond Mapbox Standard ([mapbox] : ni la carte de secours, ni Lagune ou Ardoise) ;
 *   sur un style d'igor-geo, les deux sous son repère ([sous]).
 * Le calque vectoriel des sentiers d'igor-geo reste à part (Couche.SENTIERS) : c'est lui qu'on touche pour la fiche.
 * La couleur des courbes vient de la table des thèmes par usage ([PaletteUsages.courbes], croquis 94), selon la
 * variante du thème ([clair]) ; le style est rechargé quand la variante change, et les courbes reposées avec.
 *
 * Écrit sur les appels Mapbox déjà employés par CarteMapbox (addSource, addLayer, vectorSource, lineLayer) ;
 * rasterSource et rasterLayer sont ceux de la même extension de style. Non construit ici (jeton Mapbox absent).
 */
internal object CoucheRandonnee {
    private const val SENTIERS = "igor-wmt"
    private const val COURBES = "igor-courbes"

    /** [sous] : le calque sous lequel poser les nôtres (le repère d'un style d'igor-geo), ou null : au-dessus de tout. */
    fun applique(s: Style, vue: VueRandonnee, mapbox: Boolean, clair: Boolean = false, sous: String? = null) {
        fun ajoute(calque: Layer) { if (sous != null) s.addLayerBelow(calque, sous) else s.addLayer(calque) }
        runCatching {
            if (vue.sentiers) {
                if (!s.styleSourceExists(SENTIERS)) {
                    s.addSource(rasterSource(SENTIERS) {
                        tiles(listOf(SentiersWaymarked.URL))
                        tileSize(SentiersWaymarked.TUILE.toLong())
                        minzoom(SentiersWaymarked.ZOOM_MIN.toLong())
                        maxzoom(SentiersWaymarked.ZOOM_MAX.toLong())
                        attribution(SentiersWaymarked.ATTRIBUTION)
                    })
                    ajoute(rasterLayer(SENTIERS, SENTIERS) {
                        minZoom(SentiersWaymarked.ZOOM_MIN.toDouble())
                        rasterOpacity(SentiersWaymarked.OPACITE)
                    })
                }
            } else retire(s, SENTIERS)
        }
        runCatching {
            if (vue.courbes && mapbox) {
                if (!s.styleSourceExists(COURBES)) {
                    s.addSource(vectorSource(COURBES) { url(SentiersWaymarked.COURBES_SOURCE) })
                    ajoute(lineLayer(COURBES, COURBES) {
                        sourceLayer(SentiersWaymarked.COURBES_CALQUE)
                        minZoom(SentiersWaymarked.COURBES_ZOOM)
                        lineJoin(LineJoin.ROUND)
                        val trait = PaletteUsages.courbes(clair)
                        lineColor(trait.couleur)
                        lineOpacity(trait.opacite)
                        lineWidth(0.8)
                        lineEmissiveStrength(1.0)
                    })
                }
            } else retire(s, COURBES)
        }
    }

    private fun retire(s: Style, id: String) {
        if (s.styleLayerExists(id)) s.removeStyleLayer(id)
        if (s.styleSourceExists(id)) s.removeStyleSource(id)
    }
}
