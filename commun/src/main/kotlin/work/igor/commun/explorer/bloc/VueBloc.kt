package work.igor.commun.explorer.bloc

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan
import work.igor.commun.explorer.PointGeo

/** Le monde en projection de Mercator, de 0 à 1 (l'est à droite, le sud en bas), comme les tuiles des cartes. */
object Mercator {
    const val TERRE_M = 40_075_016.7
    const val TUILE = 512.0

    fun x(lon: Double): Double = (lon + 180) / 360
    fun y(lat: Double): Double = 0.5 - ln(tan(PI / 4 + lat.coerceIn(-85.0511, 85.0511) * PI / 360)) / (2 * PI)
    fun lon(x: Double): Double = x * 360 - 180
    fun lat(y: Double): Double = atan(sinh(PI * (1 - 2 * y))) * 180 / PI

    /** Un mètre du sol, en part du monde, à cette latitude. */
    fun metre(lat: Double): Double = 1 / (TERRE_M * cos(lat * PI / 180))
    /** Un point de l'écran (dp, au centre de la carte), en part du monde, à ce zoom. */
    fun point(zoom: Double): Double = 1 / (TUILE * 2.0.pow(zoom))
}

/** La place que l'interface prend sur chaque bord de la carte (dp) : le centre de la carte est au milieu du reste. */
data class MargesVue(val haut: Double, val bas: Double, val gauche: Double, val droite: Double)

data class PointEcran(val x: Double, val y: Double)

/**
 * Une vue de la carte, pour poser les noms et la position par-dessus sans rien demander au moteur : [largeur] × [hauteur]
 * en dp, [cap] en degrés (ce qui est en haut), [pente] de 0 (à plat) à 60. La caméra des cartes : à une hauteur et demie
 * d'écran du centre (champ de vision de 36,87°).
 */
data class VueBloc(
    val centre: PointGeo, val zoom: Double, val cap: Double, val pente: Double,
    val largeur: Double, val hauteur: Double, val marges: MargesVue = MargesVue(0.0, 0.0, 0.0, 0.0),
) {
    val milieu: PointEcran get() = PointEcran((marges.gauche + largeur - marges.droite) / 2, (marges.haut + hauteur - marges.bas) / 2)

    /** Où [p], à [metres] au-dessus du sol, tombe à l'écran (dp) ; null derrière la caméra. */
    fun ecran(p: PointGeo, metres: Double = 0.0): PointEcran? {
        val u = Mercator.point(zoom)
        var tour = Mercator.x(p.lon) - Mercator.x(centre.lon)
        if (tour > 0.5) tour -= 1 else if (tour < -0.5) tour += 1
        val dx = tour / u; val dy = (Mercator.y(p.lat) - Mercator.y(centre.lat)) / u
        val c = cap * PI / 180; val i = pente * PI / 180
        val cote = dx * cos(c) + dy * sin(c)
        val devant = dx * sin(c) - dy * cos(c)
        val recul = RECUL * hauteur
        val haut = metres * Mercator.metre(centre.lat) / u
        val loin = recul + devant * sin(i) - haut * cos(i)
        if (loin < recul * 0.02) return null
        return milieu.let { PointEcran(it.x + cote * recul / loin, it.y - (devant * cos(i) + haut * sin(i)) * recul / loin) }
    }

    /** L'écart de [p] au centre, en mètres du sol (est, nord). */
    fun ecart(p: PointGeo): Pair<Double, Double> {
        val m = Mercator.metre(centre.lat)
        return (Mercator.x(p.lon) - Mercator.x(centre.lon)) / m to (Mercator.y(centre.lat) - Mercator.y(p.lat)) / m
    }

    /**
     * Le rayon de la Terre à l'écran (dp), vue de loin. À ces zooms, la taille du globe de Mapbox est réglée sur la latitude
     * 45° quel que soit l'endroit regardé ; et la caméra n'en voit que le bord, un peu plus large que le rayon vrai.
     */
    val rayonTerre: Double get() {
        val r = Mercator.TUILE * 2.0.pow(zoom) / (2 * PI) / cos(PI / 4); val d = RECUL * hauteur
        return r * d / kotlin.math.sqrt((d + r) * (d + r) - r * r)
    }

    companion object { const val RECUL = 1.5 }
}
