package work.igor.explorer

import com.mapbox.bindgen.Value
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.maps.QueriedRenderedFeature
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.StationsSki
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.commun.explorer.TracesSport
import work.igor.commun.explorer.TransitionsSport
import kotlinx.serialization.json.JsonPrimitive
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.VueDepartsSport
import work.igor.explorer.ecrans.ui.EpinglesSport

/**
 * La carte Igor Sport « façon jeu » sur Mapbox (croquis 156), à côté de [CarteMapbox] pour ne pas le grossir : les
 * sources et les calques écrits par `commun` (StyleDepartsSport), posés tels quels ; les images des épingles
 * (EpinglesSport), celles des groupes dessinées quand le moteur les demande (StyleImageMissing) ; le toucher d'un départ
 * ou d'un groupe. Les calques sont posés UNE fois par style, puis changés en place (croquis 178 : retirés et reposés à
 * chaque filtre, les départs venaient et partaient). Les pointillés des tracés sont fixes (pas d'animation : la
 * batterie). Écrit d'après les sources du SDK, construit par la CI seulement (sans jeton Mapbox ici) ; pas essayé sur
 * l'appareil.
 */
internal class DepartsSportMapbox(private val densite: Float) {
    /** Ce qui est montré ; null : rien (hors du Sport). */
    var vue: VueDepartsSport? = null
        private set
    private val images = mutableSetOf<String>()
    /** Les calques posés sur ce style, tels quels (de quoi n'en changer que la différence) ; null : pas encore posés. */
    private var poses: List<String>? = null
    /** Les données posées dans chaque source à nous (mes départs, le choix) : la même n'est pas redonnée. */
    private val donnees = mutableMapOf<String, String>()
    private var choisie: String? = null

    /** Un nouveau style : ses images, ses sources et ses calques sont à refaire. */
    fun nouveauStyle() { images.clear(); poses = null; donnees.clear(); choisie = null; rebond.removeCallbacksAndMessages(null) }

    /** Pose, met à jour en place, ou retire ([v] null) les départs sur [s] ; [base] : l'adresse de la porte de la carte (« …/site/app/geo/ »). */
    fun applique(s: Style, v: VueDepartsSport?, base: String?, reduites: Boolean) {
        vue = v
        if (v == null || base == null) {
            rebond.removeCallbacksAndMessages(null)
            retireCalques(s); retireSources(s)
            poses = null; donnees.clear(); choisie = null
            return
        }
        val voulus = StyleDepartsSport.calques(v.filtre, v.faites, v.choisi, v.ski != null)
        val avant = poses
        if (avant == null) {
            StyleDepartsSport.IMAGES_PRETES.forEach { imageManquante(s, it) }
            for ((id, json) in StyleDepartsSport.sources(base)) {
                if (!s.styleSourceExists(id)) Value.fromJson(json).value?.let { runCatching { s.addStyleSource(id, it) } }
            }
        }
        // Les données d'abord : un départ choisi a son tracé avant que les autres se cachent.
        donne(s, StyleDepartsSport.SOURCE_MOI, v.mesDeparts)
        donne(s, StyleDepartsSport.SOURCE_CHOISI, TracesSport.geojson(v.choisi))
        donne(s, StyleDepartsSport.SOURCE_DOMAINE, v.ski?.domaine ?: VIDE)
        donne(s, StyleDepartsSport.SOURCE_STATIONS, v.ski?.stations ?: VIDE)
        donne(s, StyleDepartsSport.SOURCE_DEPARTS_PISTES, v.ski?.departs ?: VIDE)
        // Chaque station a son image (son nom) : celles que l'on ne regarde plus s'en vont, la mémoire reste petite.
        val stations = images.filter { StationsSki.imageDe(it) != null }
        if (stations.size > 3 * StationsSki.EN_VUE_MAX) {
            val vues = v.ski?.stations.orEmpty()
            for (id in stations) if (JsonPrimitive(id).toString() !in vues && runCatching { s.removeStyleImage(id) }.isSuccess) images -= id
        }
        if (avant == null) {
            for (c in voulus) Value.fromJson(c).value?.let { runCatching { s.addStyleLayer(it, null) } }
        } else for (c in StyleDepartsSport.changements(avant, voulus)) {
            if (!s.styleLayerExists(c.calque)) continue
            Value.fromJson(c.valeur).value?.let { runCatching { s.setStyleLayerProperty(c.calque, c.propriete, it) } }
        }
        poses = voulus
        if (v.choisi?.id != choisie) {
            choisie = v.choisi?.id
            if (choisie != null) rebondit(s, reduites) else rebond.removeCallbacksAndMessages(null)
        }
    }

    private fun donne(s: Style, source: String, json: String) {
        if (donnees[source] == json) return
        runCatching { s.getSourceAs<GeoJsonSource>(source)?.featureCollection(FeatureCollection.fromJson(json)) }.onSuccess { donnees[source] = json }
    }

    private fun retireCalques(s: Style) {
        for (id in StyleDepartsSport.IDS.reversed()) if (s.styleLayerExists(id)) runCatching { s.removeStyleLayer(id) }
    }

    private fun retireSources(s: Style) {
        for (id in listOf(StyleDepartsSport.SOURCE, StyleDepartsSport.SOURCE_MOI, StyleDepartsSport.SOURCE_CHOISI, StyleDepartsSport.SOURCE_DOMAINE, StyleDepartsSport.SOURCE_STATIONS, StyleDepartsSport.SOURCE_DEPARTS_PISTES)) {
            if (s.styleSourceExists(id)) runCatching { s.removeStyleSource(id) }
        }
    }

    /** Une image demandée par le moteur : l'épingle d'un départ ou d'un groupe est dessinée ; true si elle est posée. */
    fun imageManquante(s: Style, id: String): Boolean {
        if (id in images) return true
        val b = EpinglesSport.image(id, densite) ?: return false
        if (runCatching { s.addImage(id, b) }.isFailure) return false
        images += id
        return true
    }

    /** Les calques que le doigt peut toucher (départs et groupes, des tuiles et de mes séances). */
    val touchables: List<String> get() = if (vue == null) emptyList() else StyleDepartsSport.TOUCHABLES

    /**
     * Ce que le doigt a touché parmi [r] : un départ (`Touche.DepartSport` par [e]) ou un groupe (`Touche.GroupeSport`,
     * au [zoom] de la carte) ; false si rien de la carte Sport.
     */
    fun touche(r: List<QueriedRenderedFeature>, zoom: Double, e: EcouteurCarte): Boolean {
        for (q in r) {
            if (q.queriedFeature.source !in SOURCES_TOUCHEES) continue
            val f = q.queriedFeature.feature
            val pt = f.geometry() as? Point ?: continue
            val ou = PointGeo(pt.latitude(), pt.longitude())
            if (f.hasProperty("point_count")) { e.groupeSportTouche(ou, zoom); return true }
            val id = texte(f, "id") ?: continue
            if (q.queriedFeature.source == StyleDepartsSport.SOURCE_STATIONS) { e.stationTouchee(id); return true }
            if (q.queriedFeature.source == StyleDepartsSport.SOURCE_DEPARTS_PISTES) { e.departPistesTouche(id); return true }
            val famille = FamilleSport.deCle(texte(f, "d")) ?: continue
            e.departSportTouche(id, famille, texte(f, "nom").orEmpty(), nombre(f, "km") ?: 0.0, (nombre(f, "boucle") ?: 0.0) > 0, ou, texte(f, "bal"))
            return true
        }
        return false
    }

    /*
     * ----- Le rebond de l'épingle choisie (croquis 164, planche D) : au-dessus de sa taille, puis posée à 150 ms. -----
     * « icon-size » est une propriété de mise en page : deux poses en tout, sur le calque d'une seule épingle.
     */

    private val rebond = android.os.Handler(android.os.Looper.getMainLooper())

    private fun rebondit(s: Style, reduites: Boolean) {
        rebond.removeCallbacksAndMessages(null)
        for ((t, echelle) in TransitionsSport.etapesRebond(reduites)) {
            if (t <= 0) taille(s, echelle) else rebond.postDelayed({ taille(s, echelle) }, t)
        }
    }

    private fun taille(s: Style, echelle: Double) {
        val v = Value.fromJson(echelle.toString()).value ?: return
        val c = StyleDepartsSport.CALQUE_CHOISI
        runCatching { if (s.styleLayerExists(c)) s.setStyleLayerProperty(c, "icon-size", v) }
    }

    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()
    private fun nombre(f: Feature, nom: String): Double? = runCatching { f.getNumberProperty(nom)?.toDouble() }.getOrNull()

    private companion object {
        val SOURCES_TOUCHEES = setOf(StyleDepartsSport.SOURCE, StyleDepartsSport.SOURCE_MOI, StyleDepartsSport.SOURCE_CHOISI, StyleDepartsSport.SOURCE_STATIONS, StyleDepartsSport.SOURCE_DEPARTS_PISTES)
        const val VIDE = """{"type":"FeatureCollection","features":[]}"""
    }
}
