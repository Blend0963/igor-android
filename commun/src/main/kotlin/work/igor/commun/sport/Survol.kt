package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/** Une image clé de la caméra du survol : où elle regarde, son cap, son inclinaison, son zoom, et la distance [d]. */
data class CameraSurvol(val lat: Double, val lon: Double, val cap: Double, val inclinaison: Double, val zoom: Double, val d: Double)

/**
 * « Revoir la sortie » (croquis 95, planche 1, écran 3) : une caméra qui suit le tracé en 3D, derrière le point, en
 * regardant devant elle. Les images clés sont posées à intervalles réguliers de distance ; entre elles, la caméra est
 * interpolée (le cap par le plus court chemin). Le cap est lissé : un lacet ne fait pas tourner la carte en tous sens.
 * Tout se calcule sur le téléphone ; la même caméra sert au survol à l'écran et à la vidéo.
 */
class Survol private constructor(val cles: List<CameraSurvol>) {
    /** La caméra à la fraction [f] (0 : départ, 1 : arrivée) de la distance. */
    fun camera(f: Double): CameraSurvol {
        if (cles.size == 1) return cles[0]
        val x = f.coerceIn(0.0, 1.0) * (cles.size - 1)
        val i = x.toInt().coerceAtMost(cles.size - 2)
        val t = x - i
        val a = cles[i]; val b = cles[i + 1]
        fun m(u: Double, v: Double) = u + (v - u) * t
        return CameraSurvol(m(a.lat, b.lat), m(a.lon, b.lon), Geo.interpoleCap(a.cap, b.cap, t), m(a.inclinaison, b.inclinaison), m(a.zoom, b.zoom), m(a.d, b.d))
    }

    companion object {
        const val ZOOM_MIN = 13.0
        const val ZOOM_MAX = 16.5
        const val INCLINAISON = 60.0
        /** Le nombre d'images clés. */
        const val CLES = 120
        /** Les vitesses du survol à l'écran : ×10, ×30, ×60 le temps de la séance. */
        val VITESSES = listOf(10, 30, 60)
        /** Le lissage du cap : tant d'images clés de part et d'autre. */
        private const val LISSAGE = 3

        fun de(p: Profil): Survol {
            val total = p.total
            // Une sortie courte se voit de plus près ; une longue, de plus haut.
            val zoom = (16.2 - ln((total / 1000).coerceAtLeast(0.1)) / ln(2.0) * 0.45).coerceIn(ZOOM_MIN, ZOOM_MAX)
            val regard = maxOf(120.0, total * 0.03)
            val n = CLES
            val bruts = (0 until n).map { k ->
                val d = total * k / (n - 1)
                val a = p.aDistance(d - regard / 2); val b = p.aDistance(d + regard / 2)
                val c = p.aDistance(d)
                Triple(c, d, Geo.cap(PointGeo(a.lat, a.lon), PointGeo(b.lat, b.lon)))
            }
            val caps = bruts.indices.map { k ->
                var x = 0.0; var y = 0.0
                for (j in (k - LISSAGE).coerceAtLeast(0)..(k + LISSAGE).coerceAtMost(n - 1)) {
                    val r = Math.toRadians(bruts[j].third); x += cos(r); y += sin(r)
                }
                (Math.toDegrees(atan2(y, x)) + 360) % 360
            }
            return Survol(bruts.mapIndexed { k, (c, d, _) -> CameraSurvol(c.lat, c.lon, caps[k], INCLINAISON, zoom, d) })
        }

        /**
         * La fraction de la distance atteinte après [ecouleMs] de survol à l'écran, à la [vitesse] (×10, ×30, ×60) :
         * le point avance au rythme de la séance, accéléré.
         */
        fun fractionA(p: Profil, ecouleMs: Long, vitesse: Int): Double {
            if (p.total <= 0) return 1.0
            val t = p.points.first().tS + ecouleMs / 1000.0 * vitesse
            return (p.aTemps(t).d / p.total).coerceIn(0.0, 1.0)
        }
    }
}
