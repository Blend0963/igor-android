package work.igor.explorer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.maps.QueriedRenderedFeature
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import work.igor.commun.explorer.AnneauSport
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.explorer.ecrans.carte.EcouteurCarte
import work.igor.explorer.ecrans.carte.VueDepartsSport
import work.igor.explorer.ecrans.ui.Pictos

/**
 * La carte Igor Sport « façon jeu » sur Mapbox (croquis 156), à côté de [CarteMapbox] pour ne pas le grossir : les
 * sources et les calques écrits par `commun` (StyleDepartsSport), posés tels quels ; les pictogrammes blancs des cinq
 * familles ; les anneaux des groupes, dessinés quand le moteur les demande (StyleImageMissing) ; le toucher d'un départ
 * ou d'un groupe. Les pointillés des tracés sont fixes (pas d'animation : la batterie). Écrit d'après les sources du
 * SDK, construit par la CI seulement (sans jeton Mapbox ici) ; pas essayé sur l'appareil.
 */
internal class DepartsSportMapbox(private val densite: Float) {
    /** Ce qui est montré ; null : rien (hors du Sport). */
    var vue: VueDepartsSport? = null
        private set
    private val images = mutableSetOf<String>()

    /** Un nouveau style : ses images sont à refaire. */
    fun nouveauStyle() { images.clear() }

    /** Pose (ou retire, [v] null) les départs sur [s] ; [base] : l'adresse de la porte de la carte (« …/site/app/geo/ »). */
    fun applique(s: Style, v: VueDepartsSport?, base: String?) {
        vue = v
        retireCalques(s)
        if (v == null || base == null) { retireSources(s); return }
        pictos(s)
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

    /** Une image demandée par le moteur : un anneau de groupe (« anneau-c3r4v1s0k0 ») est dessiné ; true s'il l'a été. */
    fun imageManquante(s: Style, id: String): Boolean {
        if (id in images) return true
        val parts = AnneauSport.parts(id).takeIf { it.isNotEmpty() } ?: return false
        val cote = (40 * densite).toInt().coerceAtLeast(24)
        val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val m = cote / 2f
        val epaisseur = 5 * densite
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = android.graphics.Color.parseColor(FOND)
        c.drawCircle(m, m, m, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = epaisseur; p.strokeCap = Paint.Cap.BUTT
        val r = RectF(epaisseur / 2 + densite, epaisseur / 2 + densite, cote - epaisseur / 2 - densite, cote - epaisseur / 2 - densite)
        var depart = -90f
        for ((f, n) in parts) {
            val angle = 360f * n / 8
            p.color = android.graphics.Color.parseColor(f.couleur)
            // Un petit écart entre les parts, sauf pour un anneau d'une seule famille.
            c.drawArc(r, depart, if (parts.size > 1) angle - 4f else angle, false, p)
            depart += angle
        }
        if (runCatching { s.addImage(id, b) }.isFailure) return false
        images += id
        return true
    }

    /** Les pictogrammes blancs des familles (« sport-course »…), posés sur la pastille de couleur des calques. */
    private fun pictos(s: Style) {
        for (f in FamilleSport.entries) {
            if (f.image in images) continue
            val chemin = Pictos.chemin(f.picto)?.asAndroidPath() ?: continue
            val cote = (40 * densite).toInt().coerceAtLeast(24)
            val b = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
            val echelle = cote * 0.8f / 24f
            chemin.transform(Matrix().apply { setScale(echelle, echelle); postTranslate(cote * 0.1f, cote * 0.1f) })
            Canvas(b).drawPath(chemin, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
            if (runCatching { s.addImage(f.image, b) }.isSuccess) images += f.image
        }
    }

    /** Les calques que le doigt peut toucher (départs et groupes, des tuiles et de mes séances). */
    val touchables: List<String> get() = if (vue == null) emptyList() else TOUCHABLES

    /**
     * Ce que le doigt a touché parmi [r] : un départ (`Touche.DepartSport` par [e]) ou un groupe (`Touche.GroupeSport`,
     * au [zoom] de la carte) ; false si rien de la carte Sport.
     */
    fun touche(r: List<QueriedRenderedFeature>, zoom: Double, e: EcouteurCarte): Boolean {
        for (q in r) {
            if (q.queriedFeature.source != StyleDepartsSport.SOURCE && q.queriedFeature.source != StyleDepartsSport.SOURCE_MOI) continue
            val f = q.queriedFeature.feature
            val pt = f.geometry() as? Point ?: continue
            val ou = PointGeo(pt.latitude(), pt.longitude())
            if (f.hasProperty("point_count")) { e.groupeSportTouche(ou, zoom); return true }
            val id = texte(f, "id") ?: continue
            val famille = FamilleSport.deCle(texte(f, "d")) ?: continue
            e.departSportTouche(id, famille, texte(f, "nom").orEmpty(), nombre(f, "km") ?: 0.0, (nombre(f, "boucle") ?: 0.0) > 0, ou)
            return true
        }
        return false
    }

    private fun texte(f: Feature, nom: String): String? = runCatching { f.getStringProperty(nom) }.getOrNull()
    private fun nombre(f: Feature, nom: String): Double? = runCatching { f.getNumberProperty(nom)?.toDouble() }.getOrNull()

    private companion object {
        const val FOND = "#0E1530"
        val TOUCHABLES = listOf("sport-groupes", "sport-departs", "sport-departs-picto", "sport-moi-groupes", "sport-moi-departs", "sport-moi-departs-picto")
    }
}
