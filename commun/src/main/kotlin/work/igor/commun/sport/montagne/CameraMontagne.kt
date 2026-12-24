package work.igor.commun.sport.montagne

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * La vue sur le bloc (croquis 207) : [x], [y] le centre montré et [demi] son demi-côté (km) ; [a] le cap, [i] l'inclinaison,
 * [d] la distance ; [plein] 0 le bloc, 1 la montagne plein écran ; [cx], [cy] le décalage à l'écran ; [z] l'échelle ;
 * [lev] de 0 (à plat) à 1 (levé).
 */
data class VueMontagne(
    val x: Float = 5.5f, val y: Float = 5.5f, val demi: Float = 3.4f, val a: Float = .5f, val i: Float = .95f, val d: Float = 4.6f,
    val plein: Float = 0f, val cx: Float = 0f, val cy: Float = 0f, val z: Float = 1f, val lev: Float = 1f,
)

/** Un point à l'écran ; [vu] : faux s'il est derrière une crête ou hors du bloc. */
data class PointEcran(val x: Float, val y: Float, val vu: Boolean)

/** La matrice d'une vue, et où tombe un point du terrain. */
class CameraMontagne(private val terrain: Terrain, val v: VueMontagne, private val largeur: Float, private val hauteur: Float) {
    val k = 1 / v.demi
    /** La projection et la vue, sur un repère centré ramené à 1. */
    val m: FloatArray
    /** L'épaisseur du bloc sous le point le plus bas (km). */
    val sol: Float = SOL * min(1f, v.demi / 3.4f)

    init {
        val zc = terrain.hauteur(v.x, v.y) * k * v.lev
        val ca = cos(v.a); val sa = sin(v.a); val ci = cos(v.i); val si = sin(v.i); val cz = v.plein * zc + (1 - v.plein) * .16f
        val ox = sa * si * v.d; val oy = ca * si * v.d; val oz = cz + ci * v.d
        val f = floatArrayOf(-sa * si, -ca * si, -ci); val r = floatArrayOf(ca, -sa, 0f)
        val u = floatArrayOf(-(r[1] * f[2] - r[2] * f[1]), -(r[2] * f[0] - r[0] * f[2]), -(r[0] * f[1] - r[1] * f[0]))
        val vue = floatArrayOf(r[0], u[0], -f[0], 0f, r[1], u[1], -f[1], 0f, r[2], u[2], -f[2], 0f,
            -(r[0] * ox + r[1] * oy + r[2] * oz), -(u[0] * ox + u[1] * oy + u[2] * oz), f[0] * ox + f[1] * oy + f[2] * oz, 1f)
        val fo = 1 / tan(.31f); val ra = largeur / hauteur; val n = .05f; val l = 40f; val ech = min(1f, ra * 1.05f) * v.z
        val pro = floatArrayOf(fo * ech / ra, 0f, 0f, 0f, 0f, fo * ech, 0f, 0f, -v.cx, -v.cy, (l + n) / (n - l), -1f, 0f, 0f, 2 * l * n / (n - l), 0f)
        m = fois(pro, vue)
    }

    /** La matrice où la hauteur se donne en kilomètres. */
    fun enKm(): FloatArray = fois(m, floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f))
    /** La matrice du sol sous le bloc. */
    fun auSol(): FloatArray = fois(m, floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, sol * k, 1f))

    fun ecran(x: Float, y: Float): PointEcran {
        val z = terrain.hauteur(x, y) * v.lev; val p = (x - v.x) * k; val q = (y - v.y) * k; val h = z * k
        val w = m[3] * p + m[7] * q + m[11] * h + m[15]
        val ex = (m[0] * p + m[4] * q + m[8] * h + m[12]) / w; val ey = (m[1] * p + m[5] * q + m[9] * h + m[13]) / w
        var vu = max(abs(p), abs(q)) <= 1 && w > 0
        if (vu) {
            // Vers l'œil, pas à pas : une crête plus haute que le regard cache le point. Le pas suit la taille du bloc.
            val s = sin(v.i); val sa = sin(v.a) * s; val ca = cos(v.a) * s; val ci = cos(v.i); val u = max(1f, v.demi / 3.4f)
            var t = .12f * u
            while (t < 3 * u) { if (terrain.hauteur(x + sa * t, y + ca * t) * v.lev > z + ci * t + .03f * u) { vu = false; break }; t += .1f * u }
        }
        return PointEcran((ex + 1) / 2 * largeur, (1 - ey) / 2 * hauteur, vu)
    }

    companion object {
        const val SOL = -.55f
        internal fun fois(a: FloatArray, b: FloatArray) = FloatArray(16) { n -> val i = n % 4; val j = n / 4; a[i] * b[j * 4] + a[4 + i] * b[j * 4 + 1] + a[8 + i] * b[j * 4 + 2] + a[12 + i] * b[j * 4 + 3] }

        /** Le cadre d'une trace : son centre et son demi-côté, sans sortir du terrain. */
        fun cadre(t: Trace, km: Float, marge: Float = 1.22f): Triple<Float, Float, Float> {
            val x0 = t.x.min(); val x1 = t.x.max(); val y0 = t.y.min(); val y1 = t.y.max()
            val demi = min(km / 2, max(1.2f, max(x1 - x0, y1 - y0) / 2 * marge))
            fun b(v: Float) = max(demi, min(km - demi, v))
            return Triple(b((x0 + x1) / 2), b((y0 + y1) / 2), demi)
        }
    }
}
