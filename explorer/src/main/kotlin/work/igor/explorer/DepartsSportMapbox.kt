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
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.commun.explorer.TransitionsSport
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.VueDepartsSport
import work.igor.explorer.ecrans.ui.EpinglesSport

/**
 * La carte Igor Sport « façon jeu » sur Mapbox (croquis 156), à côté de [CarteMapbox] pour ne pas le grossir : les
 * sources et les calques écrits par `commun` (StyleDepartsSport), posés tels quels ; les images des épingles
 * (EpinglesSport), celles des groupes dessinées quand le moteur les demande (StyleImageMissing) ; le toucher d'un départ
 * ou d'un groupe. Les pointillés des tracés sont fixes (pas d'animation : la batterie). Écrit d'après les sources du
 * SDK, construit par la CI seulement (sans jeton Mapbox ici) ; pas essayé sur l'appareil.
 */
internal class DepartsSportMapbox(private val densite: Float) {
    /** Ce qui est montré ; null : rien (hors du Sport). */
    var vue: VueDepartsSport? = null
        private set
    private val images = mutableSetOf<String>()

    /** Un nouveau style : ses images sont à refaire. */
    fun nouveauStyle() { images.clear(); rebond.removeCallbacksAndMessages(null); grossie = null }

    /** Pose (ou retire, [v] null) les départs sur [s] ; [base] : l'adresse de la porte de la carte (« …/site/app/geo/ »). */
    fun applique(s: Style, v: VueDepartsSport?, base: String?) {
        vue = v
        // Les calques reposés ont leur taille d'origine : plus d'épingle grossie.
        rebond.removeCallbacksAndMessages(null); grossie = null
        retireCalques(s)
        if (v == null || base == null) { retireSources(s); return }
        epingles(s)
        for ((id, json) in StyleDepartsSport.sources(base)) {
            if (!s.styleSourceExists(id)) Value.fromJson(json).value?.let { runCatching { s.addStyleSource(id, it) } }
        }
        runCatching { s.getSourceAs<GeoJsonSource>(StyleDepartsSport.SOURCE_MOI)?.featureCollection(FeatureCollection.fromJson(v.mesDeparts)) }
        runCatching { s.getSourceAs<GeoJsonSource>(StyleDepartsSport.SOURCE_MOI_TRACES)?.featureCollection(FeatureCollection.fromJson(v.mesTraces)) }
        for (c in StyleDepartsSport.calques(v.filtre, v.faites)) Value.fromJson(c).value?.let { runCatching { s.addStyleLayer(it, null) } }
    }

    private fun retireCalques(s: Style) {
        for (id in StyleDepartsSport.IDS.reversed()) if (s.styleLayerExists(id)) runCatching { s.removeStyleLayer(id) }
    }

    private fun retireSources(s: Style) {
        for (id in listOf(StyleDepartsSport.SOURCE, StyleDepartsSport.SOURCE_MOI, StyleDepartsSport.SOURCE_MOI_TRACES)) {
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

    /** Les épingles des départs (cinq familles : choisie, faite ou neutre) ; celles des groupes viennent à la demande. */
    private fun epingles(s: Style) {
        for (f in FamilleSport.entries) {
            for (fait in listOf(false, true)) imageManquante(s, StyleDepartsSport.nomEpingle(f.cle, fait))
            imageManquante(s, StyleDepartsSport.nomEpingleNeutre(f.cle))
        }
    }

    /** Les calques que le doigt peut toucher (départs et groupes, des tuiles et de mes séances). */
    val touchables: List<String> get() = if (vue == null) emptyList() else StyleDepartsSport.TOUCHABLES

    /**
     * Ce que le doigt a touché parmi [r] : un départ (`Touche.DepartSport` par [e]) ou un groupe (`Touche.GroupeSport`,
     * au [zoom] de la carte) ; false si rien de la carte Sport.
     */
    fun touche(r: List<QueriedRenderedFeature>, zoom: Double, e: EcouteurCarte, s: Style?, reduites: Boolean): Boolean {
        for (q in r) {
            if (q.queriedFeature.source != StyleDepartsSport.SOURCE && q.queriedFeature.source != StyleDepartsSport.SOURCE_MOI) continue
            val f = q.queriedFeature.feature
            val pt = f.geometry() as? Point ?: continue
            val ou = PointGeo(pt.latitude(), pt.longitude())
            if (f.hasProperty("point_count")) { e.groupeSportTouche(ou, zoom); return true }
            val id = texte(f, "id") ?: continue
            val famille = FamilleSport.deCle(texte(f, "d")) ?: continue
            s?.let { rebondit(it, id, reduites) }
            e.departSportTouche(id, famille, texte(f, "nom").orEmpty(), nombre(f, "km") ?: 0.0, (nombre(f, "boucle") ?: 0.0) > 0, ou)
            return true
        }
        // Rien de la carte Sport sous le doigt : l'épingle grossie reprend sa taille.
        s?.let(::relache)
        return false
    }

    /*
     * ----- Le rebond de l'épingle touchée (croquis 164, planche D) : ×1,3 puis ×1,15 à 150 ms (TransitionsSport). -----
     * « icon-size » est une propriété de mise en page : deux poses en tout, pas une par image (saccades).
     */

    private val rebond = android.os.Handler(android.os.Looper.getMainLooper())
    private var grossie: String? = null

    /** L'épingle [id] rebondit, puis reste un peu plus grande ; animations réduites : posée grossie, sans rebond. */
    private fun rebondit(s: Style, id: String, reduites: Boolean) {
        rebond.removeCallbacksAndMessages(null)
        grossie = id
        for ((t, echelle) in TransitionsSport.etapesRebond(reduites)) {
            if (t <= 0) taille(s, id, echelle) else rebond.postDelayed({ if (grossie == id) taille(s, id, echelle) }, t)
        }
    }

    /** L'épingle grossie reprend sa taille (le doigt ailleurs, ou la fiche du départ fermée). */
    fun relache(s: Style) {
        if (grossie == null) return
        rebond.removeCallbacksAndMessages(null); grossie = null
        taille(s, null, 1.0)
    }

    private fun taille(s: Style, id: String?, echelle: Double) {
        val v = Value.fromJson(StyleDepartsSport.tailleEpingle(id, echelle)).value ?: return
        for (c in StyleDepartsSport.CALQUES_EPINGLES) if (s.styleLayerExists(c)) runCatching { s.setStyleLayerProperty(c, "icon-size", v) }
    }

    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()
    private fun nombre(f: Feature, nom: String): Double? = runCatching { f.getNumberProperty(nom)?.toDouble() }.getOrNull()
}
