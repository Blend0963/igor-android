package work.igor.commun.guidage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * La règle du croquis 85 : une flèche = UNE seule forme fermée (le trait et la tête), calculée une fois. On suit l'axe
 * (un tracé SVG qui va du pied jusqu'à la pointe), on l'échantillonne, on décale chaque point d'une demi-largeur de
 * trait de chaque côté, puis on ajoute la tête (un triangle dont la base est sur l'axe, à [tete] de la pointe).
 * Le pied est plat. La même chose existe en JavaScript dans `cards/src/shared/fleches.js` (site d'Igor).
 */
object FormePleine {
    /** L'écart entre deux points échantillonnés de l'axe (unités de la grille). */
    const val PAS = 0.4

    /** Un axe lu : une ligne brisée fine et la longueur cumulée à chaque point. */
    class Axe(val x: DoubleArray, val y: DoubleArray) {
        val cumul: DoubleArray = DoubleArray(x.size).also { c -> for (i in 1 until x.size) c[i] = c[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1]) }
        val longueur: Double get() = cumul.last()

        /** Le point à la distance [l] du début (bornée à l'axe). */
        fun point(l: Double): Pair<Double, Double> {
            val v = l.coerceIn(0.0, longueur)
            var lo = 0; var hi = cumul.size - 1
            while (hi - lo > 1) { val m = (lo + hi) / 2; if (cumul[m] <= v) lo = m else hi = m }
            val seg = cumul[hi] - cumul[lo]
            val t = if (seg <= 0) 0.0 else (v - cumul[lo]) / seg
            return Pair(x[lo] + (x[hi] - x[lo]) * t, y[lo] + (y[hi] - y[lo]) * t)
        }
    }

    /** Lit un tracé SVG en coordonnées absolues (M L H V Q C A ; Z ignoré) en une ligne brisée fine. */
    fun axe(d: String): Axe {
        val jetons = Regex("[MLHVQCAZmlhvqcaz]|-?\\d*\\.?\\d+(?:e-?\\d+)?").findAll(d).map { it.value }.toList()
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        var x = 0.0; var y = 0.0; var i = 0; var cmd = 'M'
        fun n() = jetons[i++].toDouble()
        fun ajoute(px: Double, py: Double) {
            if (xs.isNotEmpty() && abs(xs.last() - px) < 1e-9 && abs(ys.last() - py) < 1e-9) return
            xs += px; ys += py
        }
        while (i < jetons.size) {
            val t = jetons[i]
            if (t[0].isLetter()) { cmd = t[0].uppercaseChar(); i++; if (cmd == 'Z') continue }
            when (cmd) {
                'M', 'L' -> { x = n(); y = n(); ajoute(x, y) }
                'H' -> { x = n(); ajoute(x, y) }
                'V' -> { y = n(); ajoute(x, y) }
                'Q' -> {
                    val x1 = n(); val y1 = n(); val x2 = n(); val y2 = n()
                    for (k in 1..32) { val u = k / 32.0; val v = 1 - u; ajoute(v * v * x + 2 * v * u * x1 + u * u * x2, v * v * y + 2 * v * u * y1 + u * u * y2) }
                    x = x2; y = y2
                }
                'C' -> {
                    val x1 = n(); val y1 = n(); val x2 = n(); val y2 = n(); val x3 = n(); val y3 = n()
                    for (k in 1..48) {
                        val u = k / 48.0; val v = 1 - u
                        ajoute(v * v * v * x + 3 * v * v * u * x1 + 3 * v * u * u * x2 + u * u * u * x3, v * v * v * y + 3 * v * v * u * y1 + 3 * v * u * u * y2 + u * u * u * y3)
                    }
                    x = x3; y = y3
                }
                'A' -> {
                    val rx0 = n(); val ry0 = n(); val rot = n(); val grand = n() != 0.0; val sens = n() != 0.0; val x2 = n(); val y2 = n()
                    arc(x, y, rx0, ry0, rot, grand, sens, x2, y2) { px, py -> ajoute(px, py) }
                    x = x2; y = y2
                }
                else -> error("commande $cmd")
            }
        }
        if (xs.size == 1) { xs += xs[0]; ys += ys[0] }
        return Axe(xs.toDoubleArray(), ys.toDoubleArray())
    }

    /** Un arc elliptique SVG (de (x1, y1) à (x2, y2)), en petits segments (paramétrage par le centre, SVG F.6.5). */
    private fun arc(x1: Double, y1: Double, rx0: Double, ry0: Double, rotDeg: Double, grand: Boolean, sens: Boolean, x2: Double, y2: Double, f: (Double, Double) -> Unit) {
        var rx = abs(rx0); var ry = abs(ry0)
        if (rx < 1e-9 || ry < 1e-9) { f(x2, y2); return }
        val phi = rotDeg * PI / 180; val cp = cos(phi); val sp = sin(phi)
        val dx = (x1 - x2) / 2; val dy = (y1 - y2) / 2
        val x1p = cp * dx + sp * dy; val y1p = -sp * dx + cp * dy
        val lambda = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry)
        if (lambda > 1) { val s = sqrt(lambda); rx *= s; ry *= s }
        val num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
        val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var co = sqrt(max(0.0, num / den)); if (grand == sens) co = -co
        val cxp = co * rx * y1p / ry; val cyp = -co * ry * x1p / rx
        val cx = cp * cxp - sp * cyp + (x1 + x2) / 2; val cy = sp * cxp + cp * cyp + (y1 + y2) / 2
        fun angle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val a = acos(((ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy))).coerceIn(-1.0, 1.0))
            return if (ux * vy - uy * vx < 0) -a else a
        }
        val t1 = angle(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var dt = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
        if (!sens && dt > 0) dt -= 2 * PI else if (sens && dt < 0) dt += 2 * PI
        val k = max(4, ceil(abs(dt) / (PI / 64)).toInt())
        for (j in 1..k) {
            val t = t1 + dt * j / k
            val ex = rx * cos(t); val ey = ry * sin(t)
            f(if (j == k) x2 else cp * ex - sp * ey + cx, if (j == k) y2 else sp * ex + cp * ey + cy)
        }
    }

    private fun r2(v: Double): String {
        val r = (v * 100).roundToLong() / 100.0
        return if (r == kotlin.math.floor(r)) r.toLong().toString() else r.toString()
    }

    /**
     * La forme fermée d'une flèche : l'axe [d] (du pied à la pointe), un trait de largeur [trait], une tête de
     * [tete] de long et [largeurTete] de large. Les points : le bord gauche du pied à la base de la tête, le coin
     * gauche de la tête, la pointe, le coin droit, puis le bord droit de la base au pied.
     */
    fun fleche(d: String, trait: Double, tete: Double, largeurTete: Double): String {
        val a = axe(d)
        val l = a.longueur
        val lb = max(0.01, l - tete)
        val n = max(6, ceil(lb / PAS).toInt())
        val px = DoubleArray(n + 1); val py = DoubleArray(n + 1)
        for (i in 0..n) { val p = a.point(lb * i / n); px[i] = p.first; py[i] = p.second }
        val (tx, ty) = a.point(l)
        val h = trait / 2; val hw = largeurTete / 2
        val gx = DoubleArray(n + 1); val gy = DoubleArray(n + 1); val dx = DoubleArray(n + 1); val dy = DoubleArray(n + 1)
        for (i in 0..n) {
            val i0 = max(0, i - 1); val i1 = min(n, i + 1)
            var ux = px[i1] - px[i0]; var uy = py[i1] - py[i0]
            val ul = hypot(ux, uy).takeIf { it > 0 } ?: 1.0
            ux /= ul; uy /= ul
            gx[i] = px[i] - uy * h; gy[i] = py[i] + ux * h
            dx[i] = px[i] + uy * h; dy[i] = py[i] - ux * h
        }
        var vx = tx - px[n]; var vy = ty - py[n]
        val vl = hypot(vx, vy).takeIf { it > 0 } ?: 1.0
        vx /= vl; vy /= vl
        val sb = StringBuilder("M")
        fun pt(x: Double, y: Double, premier: Boolean = false) { if (!premier) sb.append('L'); sb.append(r2(x)).append(' ').append(r2(y)) }
        for (i in 0..n) pt(gx[i], gy[i], i == 0)
        pt(px[n] - vy * hw, py[n] + vx * hw)
        pt(tx, ty)
        pt(px[n] + vy * hw, py[n] - vx * hw)
        for (i in n downTo 0) pt(dx[i], dy[i])
        return sb.append('Z').toString()
    }
}

/**
 * Une tortue : un axe fait de droites et d'arcs, pour écrire les flèches (y vers le bas, cap -90 = vers le haut ;
 * [vire] avec un angle positif tourne à droite). La géométrie du croquis 85.
 */
class Tortue(private var x: Double, private var y: Double, private var cap: Double = -90.0) {
    private val sb = StringBuilder("M${f(x)} ${f(y)}")

    private fun f(v: Double): String {
        val r = (v * 100).roundToLong() / 100.0
        return if (r == kotlin.math.floor(r)) r.toLong().toString() else r.toString()
    }

    fun av(l: Double): Tortue {
        val t = cap * PI / 180; x += l * cos(t); y += l * sin(t)
        sb.append("L${f(x)} ${f(y)}"); return this
    }

    fun vire(r: Double, a: Double): Tortue {
        val s = if (a > 0) 1.0 else -1.0; val t = cap * PI / 180
        val cx = x + r * cos(t + s * PI / 2); val cy = y + r * sin(t + s * PI / 2)
        val p1 = kotlin.math.atan2(y - cy, x - cx) + a * PI / 180
        x = cx + r * cos(p1); y = cy + r * sin(p1); cap += a
        sb.append("A${f(r)} ${f(r)} 0 ${if (abs(a) > 180) 1 else 0} ${if (a > 0) 1 else 0} ${f(x)} ${f(y)}"); return this
    }

    val d: String get() = sb.toString()
}
