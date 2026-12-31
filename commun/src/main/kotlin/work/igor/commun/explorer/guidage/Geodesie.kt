package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Les mesures de la carte, comme gps-config.js (gpsDist, gpsBearing, gpsProject, gpsOnLine, gpsTrust) : une Terre
 * ronde de 6 371 008,8 m, une projection plane locale pour les lignes (largement assez juste à l'échelle d'une rue).
 */
object Geodesie {
    const val R = 6_371_008.8

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)

    /** La distance entre deux points, en mètres (gpsDist). */
    fun distance(a: PointGeo, b: PointGeo): Double {
        val x = rad(b.lon - a.lon) * cos(rad((a.lat + b.lat) / 2))
        val y = rad(b.lat - a.lat)
        return hypot(x, y) * R
    }

    /** Le cap de a vers b, de 0 à 360 (0 : nord, 90 : est) (gpsBearing). */
    fun cap(a: PointGeo, b: PointGeo): Double {
        val y = sin(rad(b.lon - a.lon)) * cos(rad(b.lat))
        val x = cos(rad(a.lat)) * sin(rad(b.lat)) - sin(rad(a.lat)) * cos(rad(b.lat)) * cos(rad(b.lon - a.lon))
        return (deg(atan2(y, x)) + 360) % 360
    }

    /** Le point à [metres] de [p] dans la direction [cap] (gpsProject). */
    fun projette(p: PointGeo, cap: Double, metres: Double): PointGeo {
        val b = rad(cap)
        return PointGeo(p.lat + deg(metres * cos(b) / R), p.lon + deg(metres * sin(b) / (R * cos(rad(p.lat)))))
    }

    /** L'écart entre deux caps, de 0 à 180. */
    fun ecart(a: Double, b: Double): Double = abs(((a - b + 540) % 360) - 180)

    /**
     * Le point d'une ligne le plus proche de [p] (gpsOnLine) : distance, point, cap du segment, et [segment] l'indice
     * de la fin du segment (1 … n-1), cherché entre [de] et [jusqua] (indices de fin de segment). null sans segment.
     */
    fun surLigne(p: PointGeo, ligne: List<PointGeo>, de: Int = 1, jusqua: Int = ligne.size): SurLigne? {
        val kx = cos(rad(p.lat)) * R * Math.PI / 180
        val ky = R * Math.PI / 180
        var meilleur: SurLigne? = null
        for (i in max(1, de) until min(ligne.size, jusqua)) {
            val ax = (ligne[i - 1].lon - p.lon) * kx; val ay = (ligne[i - 1].lat - p.lat) * ky
            val bx = (ligne[i].lon - p.lon) * kx; val by = (ligne[i].lat - p.lat) * ky
            val dx = bx - ax; val dy = by - ay; val len = dx * dx + dy * dy
            val t = if (len > 0) max(0.0, min(1.0, -(ax * dx + ay * dy) / len)) else 0.0
            val qx = ax + t * dx; val qy = ay + t * dy
            val d = hypot(qx, qy)
            if (meilleur == null || d < meilleur.distance) {
                meilleur = SurLigne(d, PointGeo(p.lat + qy / ky, p.lon + qx / kx), (deg(atan2(dx, dy)) + 360) % 360, i, t)
            }
        }
        return meilleur
    }

    /**
     * Les passages d'une ligne près de [p] : son point le plus proche, et les autres endroits où elle repasse à
     * [tolerance] mètres de plus au plus (une route reprise dans l'autre sens, une boucle), dans l'ordre de la ligne.
     * Avec un [cap], ceux du même sens seulement s'il y en a. Vide si la ligne est à plus de [max] mètres.
     */
    fun passages(
        p: PointGeo, ligne: List<PointGeo>, de: Int = 1, jusqua: Int = ligne.size, cap: Double? = null,
        tolerance: Double = PASSAGE_M, max: Double = Double.MAX_VALUE,
    ): List<SurLigne> {
        val s = surLigne(p, ligne, de, jusqua)?.takeIf { it.distance <= max } ?: return emptyList()
        val borne = min(max, s.distance + tolerance)
        val out = mutableListOf<SurLigne>()
        // Une suite de segments proches, dans le même sens, est un seul passage : son point le plus proche.
        var suite: SurLigne? = null
        for (i in max(1, de) until min(ligne.size, jusqua)) {
            // surLigne sur un segment, sans rien garder s'il est loin.
            val q = surLigne(p, ligne, i, i + 1)?.takeIf { it.distance <= borne }
            val avant = suite
            if (q == null) { avant?.let { out += it }; suite = null; continue }
            if (avant != null && ecart(avant.cap, q.cap) > 90) { out += avant; suite = q }
            else if (avant == null || q.distance < avant.distance) suite = q
        }
        suite?.let { out += it }
        if (cap == null) return out
        return out.filter { ecart(it.cap, cap) <= 90 }.ifEmpty { out }
    }

    /** L'écart entre les deux sens d'une même route (la voie d'en face, l'imprécision du GPS), en mètres. */
    const val PASSAGE_M = 15.0

    /**
     * Jusqu'où la position peut être loin d'une route en étant dessus (gpsTrust) : deux fois ce que le GPS dit de sa
     * précision, plus 5 m, entre [plancher] et [plafond] ; sans précision, [sinon].
     */
    fun confiance(precision: Double?, plancher: Double, plafond: Double, sinon: Double): Double {
        val a = precision ?: 0.0
        return if (a > 0) max(plancher, min(plafond, a * 2 + 5)) else sinon
    }

    /** Les distances cumulées le long d'une ligne (0, puis chaque point). */
    fun cumuls(ligne: List<PointGeo>): DoubleArray {
        val c = DoubleArray(ligne.size)
        for (i in 1 until ligne.size) c[i] = c[i - 1] + distance(ligne[i - 1], ligne[i])
        return c
    }

    /** Le morceau de [ligne] entre les distances [de] et [a] (gpsSlice). */
    fun morceau(ligne: List<PointGeo>, cumuls: DoubleArray, de: Double, a: Double): List<PointGeo> {
        if (ligne.size < 2 || a <= de) return emptyList()
        val out = mutableListOf<PointGeo>()
        out += pointA(ligne, cumuls, de)
        for (i in ligne.indices) if (cumuls[i] > de && cumuls[i] < a) out += ligne[i]
        out += pointA(ligne, cumuls, a)
        return out
    }

    /** Le point à [d] mètres du début de [ligne]. */
    fun pointA(ligne: List<PointGeo>, cumuls: DoubleArray, d: Double): PointGeo {
        if (d <= 0) return ligne.first()
        for (i in 1 until ligne.size) {
            if (cumuls[i] >= d) {
                val l = cumuls[i] - cumuls[i - 1]
                val f = if (l > 0) (d - cumuls[i - 1]) / l else 0.0
                val a = ligne[i - 1]; val b = ligne[i]
                return PointGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
            }
        }
        return ligne.last()
    }
}

/** Le point d'une ligne le plus proche : [segment] est l'indice de la fin du segment, [t] la part du segment. */
data class SurLigne(val distance: Double, val point: PointGeo, val cap: Double, val segment: Int, val t: Double)
