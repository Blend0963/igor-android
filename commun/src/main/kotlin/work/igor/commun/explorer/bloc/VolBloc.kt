package work.igor.commun.explorer.bloc

import kotlin.math.abs
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh
import work.igor.commun.explorer.PointGeo

/** Une pose de la caméra pendant un vol. */
data class PoseVol(val centre: PointGeo, val zoom: Double, val cap: Double, val marges: MargesVue)

/**
 * Un déplacement de la caméra, de [de] à une autre pose en [dureeMs]. [saute] : la carte s'élève, traverse et redescend (la
 * trajectoire « la plus douce » de van Wijk et Nuij, celle de toutes les cartes) ; sinon tout glisse ensemble.
 */
class VolBloc(
    private val de: VueBloc, private val vers: PointGeo, private val zoom: Double, cap: Double, private val marges: MargesVue,
    val dureeMs: Long, saute: Boolean,
) {
    private val x0 = Mercator.x(de.centre.lon); private val y0 = Mercator.y(de.centre.lat)
    private val dx = Mercator.x(vers.lon).let { x -> if (x - x0 > 0.5) x - 1 - x0 else if (x - x0 < -0.5) x + 1 - x0 else x - x0 }
    private val dy = Mercator.y(vers.lat) - y0
    private val tour = CameraBloc.cap180(cap - de.cap)

    private val w0 = max(de.largeur, de.hauteur)
    private val w1 = w0 / 2.0.pow(zoom - de.zoom)
    private val u1 = hypot(dx, dy) / Mercator.point(de.zoom)
    private val surPlace = u1 < 1e-6
    private fun r(fin: Boolean): Double {
        val w = if (fin) w1 else w0
        val b = (w1 * w1 - w0 * w0 + (if (fin) -1 else 1) * RHO2 * RHO2 * u1 * u1) / (2 * w * RHO2 * u1)
        return ln(sqrt(b * b + 1) - b)
    }
    private val r0 = if (surPlace) 0.0 else r(false)
    private val s1 = if (surPlace) abs(ln(w1 / w0)) / RHO else (r(true) - r0) / RHO
    private val saut = saute && s1.isFinite() && s1 > 1e-9

    /** La pose après [ms]. */
    fun a(ms: Long): PoseVol {
        val t = if (dureeMs <= 0) 1.0 else (ms.toDouble() / dureeMs).coerceIn(0.0, 1.0)
        if (t >= 1) return PoseVol(vers, zoom, CameraBloc.cap180(de.cap + tour), marges)
        val k = courbe(t)
        fun m(a: Double, b: Double) = a + (b - a) * k
        val part: Double; val z: Double
        if (!saut) { part = if (surPlace) k else glisse(k); z = m(de.zoom, zoom) }
        else {
            val s = k * s1
            val w = if (surPlace) exp((if (w1 < w0) -1 else 1) * RHO * s) else cosh(r0) / cosh(r0 + RHO * s)
            part = if (surPlace) k else w0 * ((cosh(r0) * tanh(r0 + RHO * s) - sinh(r0)) / RHO2) / u1
            z = de.zoom - log2(w)
        }
        return PoseVol(
            PointGeo(Mercator.lat(y0 + dy * part), Mercator.lon(x0 + dx * part)), z, CameraBloc.cap180(de.cap + tour * k),
            MargesVue(m(de.marges.haut, marges.haut), m(de.marges.bas, marges.bas), m(de.marges.gauche, marges.gauche), m(de.marges.droite, marges.droite)),
        )
    }

    /** En glissant, le sol défile à vitesse d'écran égale même quand le zoom change. */
    private fun glisse(k: Double): Double {
        val base = 2.0.pow(zoom - de.zoom)
        return if (abs(base - 1) < 1e-6) k else (1 - base.pow(-k)) / (1 - 1 / base)
    }

    companion object {
        private const val RHO = 1.42
        private const val RHO2 = RHO * RHO

        /** « ease » : cubic-bezier(.25, .1, .25, 1). */
        fun courbe(x: Double): Double {
            if (x <= 0 || x >= 1) return x.coerceIn(0.0, 1.0)
            fun b(t: Double, a: Double, c: Double) = 3 * (1 - t) * (1 - t) * t * a + 3 * (1 - t) * t * t * c + t * t * t
            var bas = 0.0; var haut = 1.0
            repeat(24) { val m = (bas + haut) / 2; if (b(m, .25, .25) < x) bas = m else haut = m }
            return b((bas + haut) / 2, .1, 1.0)
        }
    }
}
