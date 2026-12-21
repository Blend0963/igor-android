package work.igor.commun.explorer

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** Ce que l'écran montre de la carte, en degrés. */
data class Vue(val ouest: Double, val sud: Double, val est: Double, val nord: Double) {
    fun contient(p: PointGeo) = p.lon in ouest..est && p.lat in sud..nord

    /** « o,s,e,n » élargi de [marge] (la moitié de la vue de chaque côté : souvenirs?bbox=), à 5 décimales. */
    fun bbox(marge: Double = 0.0): String {
        val dx = (est - ouest) * marge
        val dy = (nord - sud) * marge
        return listOf(ouest - dx, sud - dy, est + dx, nord + dy).joinToString(",") { "%.5f".format(java.util.Locale.ROOT, it) }
    }
}

/**
 * Les carrés z/x/y qu'igor-geo sert (sentiers au zoom 10, lignes de transport au zoom 11), comme la carte du site les
 * demande (trailsTick, tlTick) : ceux de la vue, et rien quand il y en aurait trop (une vue de très haut).
 */
object Carreaux {
    /** La taille du monde en dp à un zoom (tuiles de 512 dp, comme Mapbox). */
    private fun monde(zoom: Double) = 512.0 * Math.pow(2.0, zoom)

    private fun mercY(lat: Double): Double { val r = lat * PI / 180; return ln(tan(PI / 4 + r / 2)) }
    private fun latDe(y: Double): Double = (2 * atan(exp(y)) - PI / 2) * 180 / PI

    /** La vue d'une caméra (centre, zoom) sur un écran de [largeurDp] × [hauteurDp], à plat (sans inclinaison). */
    fun vue(centre: PointGeo, zoom: Double, largeurDp: Int, hauteurDp: Int): Vue {
        val w = monde(zoom)
        val dLon = largeurDp / w * 360 / 2
        val dY = hauteurDp / w * 2 * PI / 2
        val y = mercY(centre.lat)
        return Vue(centre.lon - dLon, latDe(y - dY).coerceAtLeast(-85.0), centre.lon + dLon, latDe(y + dY).coerceAtMost(85.0))
    }

    fun x(lon: Double, z: Int): Int = floor((lon + 180) / 360 * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)
    fun y(lat: Double, z: Int): Int {
        val r = lat * PI / 180
        return floor((1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)
    }

    /** Les bornes d'un carré (ouest, sud, est, nord), comme `tile_bbox` d'igor-geo. */
    fun bornes(z: Int, x: Int, y: Int): List<Double> {
        val n = (1 shl z).toDouble()
        fun lat(yy: Double) = atan(sinh(PI * (1 - 2 * yy / n))) * 180 / PI
        return listOf(x / n * 360 - 180, lat(y + 1.0), (x + 1) / n * 360 - 180, lat(y.toDouble()))
    }

    /** Les clés « z/x/y » des carrés de la vue ; vide s'il y en a plus que [max]. */
    fun cles(v: Vue, z: Int, max: Int): List<String> {
        val x0 = x(v.ouest, z); val x1 = x(v.est, z); val y0 = y(v.nord, z); val y1 = y(v.sud, z)
        if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1) > max) return emptyList()
        return (x0..x1).flatMap { xx -> (y0..y1).map { yy -> "$z/$xx/$yy" } }
    }

    /**
     * Les mêmes, mais jamais vide : s'il y en a plus que [max], les [max] plus proches du centre de la vue (le site
     * garde les neuf premiers ; ici ceux du milieu, là où l'on regarde).
     */
    fun clesProches(v: Vue, z: Int, max: Int): List<String> {
        val x0 = x(v.ouest, z); val x1 = x(v.est, z); val y0 = y(v.nord, z); val y1 = y(v.sud, z)
        if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1) > 400) return emptyList()
        val cx = (x0 + x1) / 2.0; val cy = (y0 + y1) / 2.0
        return (x0..x1).flatMap { xx -> (y0..y1).map { yy -> xx to yy } }
            .sortedBy { (xx, yy) -> (xx - cx) * (xx - cx) + (yy - cy) * (yy - cy) }.take(max).map { (xx, yy) -> "$z/$xx/$yy" }
    }

    /** Combien de mètres fait un dp à ce zoom et cette latitude. */
    fun metresParDp(zoom: Double, lat: Double): Double = 40_075_016.686 * cos(lat * PI / 180) / monde(zoom)
}
