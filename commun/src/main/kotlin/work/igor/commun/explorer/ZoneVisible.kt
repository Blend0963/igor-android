package work.igor.commun.explorer

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * Ce que montre vraiment l'écran d'une caméra penchée (13 décembre) : à plat, un rectangle ([Carreaux.vue]) ; penchée,
 * un trapèze, étroit en bas et large en haut, qui voit bien plus loin vers le haut de l'écran. Sert au choix des stations
 * à dessiner (Gares.aMontrer) et à la recherche dans la zone regardée (ZoneRecherche).
 *
 * Le modèle est celui de Mapbox : un champ vertical de 36,87° (la caméra est à 1,5 hauteur d'écran du centre), le centre
 * de la caméra au milieu de l'écran. L'inclinaison est bornée à [INCLINAISON_MAX] et le haut de l'écran à [LOIN_MAX]
 * hauteurs d'écran : au-delà, l'horizon d'une carte très penchée ne compte pas (on ne cherche pas jusqu'au bout du monde).
 * Les marges de l'interface (panneaux) sont ignorées : la zone est un peu plus grande que la partie libre, jamais plus petite.
 */
object ZoneVisible {
    /** La moitié du champ vertical de Mapbox : atan(1/3), soit 18,43°. */
    private val DEMI_CHAMP = atan(1.0 / 3.0)
    const val INCLINAISON_MAX = 60.0
    const val LOIN_MAX = 4.0
    private const val METRES_PAR_DEGRE = 111_320.0

    /**
     * Les quatre coins au sol, en dp depuis le centre de la caméra, avant la rotation par le cap : x vers la droite de
     * l'écran, y vers le haut de l'écran (l'avant). Dans l'ordre : bas gauche, bas droite, haut droite, haut gauche.
     */
    fun trapeze(largeurDp: Int, hauteurDp: Int, inclinaison: Double): List<Pair<Double, Double>> {
        val t = Math.toRadians(inclinaison.coerceIn(0.0, INCLINAISON_MAX))
        val b = DEMI_CHAMP
        val h = hauteurDp.toDouble()
        val d = h / 2 / tan(b)
        val haut = d * cos(t)
        val recul = d * sin(t)
        fun avant(a: Double) = haut * tan(a) - recul
        fun demiLargeur(a: Double) = largeurDp / 2.0 * cos(t) * cos(b) / cos(a)
        val yHaut = avant(t + b).coerceAtMost(LOIN_MAX * h)
        val xHaut = demiLargeur(t + b).coerceAtMost(LOIN_MAX * largeurDp)
        val yBas = avant(t - b)
        val xBas = demiLargeur(t - b)
        return listOf(-xBas to yBas, xBas to yBas, xHaut to yHaut, -xHaut to yHaut)
    }

    /** Les quatre coins de la zone vue, sur la carte (le cap tourne le trapèze : 0, le haut de l'écran au nord). */
    fun coins(centre: PointGeo, zoom: Double, cap: Double, inclinaison: Double, largeurDp: Int, hauteurDp: Int): List<PointGeo> {
        val m = Carreaux.metresParDp(zoom, centre.lat)
        val c = Math.toRadians(cap)
        val parLon = METRES_PAR_DEGRE * cos(centre.lat * PI / 180).coerceAtLeast(0.05)
        return trapeze(largeurDp, hauteurDp, inclinaison).map { (x, y) ->
            val est = (x * cos(c) + y * sin(c)) * m
            val nord = (-x * sin(c) + y * cos(c)) * m
            PointGeo((centre.lat + nord / METRES_PAR_DEGRE).coerceIn(-85.0, 85.0), (centre.lon + est / parLon).coerceIn(-180.0, 180.0))
        }
    }

    /** La boîte qui couvre toute la zone vue (le trapèze, tourné par le cap). */
    fun vue(centre: PointGeo, zoom: Double, cap: Double, inclinaison: Double, largeurDp: Int, hauteurDp: Int): Vue {
        val k = coins(centre, zoom, cap, inclinaison, largeurDp, hauteurDp)
        return Vue(k.minOf { it.lon }, k.minOf { it.lat }, k.maxOf { it.lon }, k.maxOf { it.lat })
    }

    /**
     * [p] est-il dans la zone vue ([coins], un quadrilatère convexe), agrandie de [marge] (0,15 : 15 %) autour de son
     * milieu ? Plus juste que la boîte : penchée, la boîte couvre aussi, de part et d'autre du bas étroit, des coins
     * que l'écran ne montre pas.
     */
    fun contient(coins: List<PointGeo>, p: PointGeo, marge: Double = 0.0): Boolean {
        if (coins.size < 3) return false
        val cLat = coins.sumOf { it.lat } / coins.size
        val cLon = coins.sumOf { it.lon } / coins.size
        val k = cos(cLat * PI / 180).coerceAtLeast(0.05)
        val f = 1 + marge
        val q = coins.map { ((it.lon - cLon) * k * f) to ((it.lat - cLat) * f) }
        val x = (p.lon - cLon) * k; val y = p.lat - cLat
        var signe = 0
        for (i in q.indices) {
            val (x1, y1) = q[i]; val (x2, y2) = q[(i + 1) % q.size]
            val v = (x2 - x1) * (y - y1) - (y2 - y1) * (x - x1)
            val s = if (v > 0) 1 else if (v < 0) -1 else 0
            if (s == 0) continue
            if (signe == 0) signe = s else if (s != signe) return false
        }
        return true
    }

    /** Du centre de la caméra au coin le plus loin de la zone vue, en mètres : le rayon qui couvre tout l'écran. */
    fun rayonM(centre: PointGeo, zoom: Double, cap: Double, inclinaison: Double, largeurDp: Int, hauteurDp: Int): Double {
        val m = Carreaux.metresParDp(zoom, centre.lat)
        return trapeze(largeurDp, hauteurDp, inclinaison).maxOf { (x, y) -> hypot(x, y) } * m
    }
}
