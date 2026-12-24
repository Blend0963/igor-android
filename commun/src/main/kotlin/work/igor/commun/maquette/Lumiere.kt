package work.igor.commun.maquette

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * La lumière de la maquette, calculée UNE fois : pour chaque point du sol, ce qu'il reçoit de chaque lampe (murs opaques, source
 * large, ombres douces), ce que le jour lui donne par la fenêtre, et l'ombre de contact au pied des murs et des meubles.
 * Ensuite, allumer une lampe ne coûte rien. Les mêmes calculs que ceux du mur, à la même finesse.
 */
class Lumiere(val g: Geometrie, private val portee: Float = 250f) {
    // Le carré couvert par les images de lumière : le plan et un peu autour.
    val gx = g.cadre.x0 - 6; val gy = g.cadre.y0 - 6
    val gl = g.large + 12; val gh = g.profond + 10

    private val bouche = g.plan.murs + g.plan.ombres
    private fun x(i: Int) = gx + (i + .5f) * gl / LX
    private fun y(j: Int) = gy + (j + .5f) * gh / LY

    private fun coupe(ax: Float, ay: Float, bx: Float, by: Float, r: Rectangle): Boolean {
        var t0 = 0f; var t1 = 1f
        val dx = bx - ax; val dy = by - ay
        if (abs(dx) < 1e-6f) { if (ax < r.x0 || ax > r.x1) return false }
        else { val u = (r.x0 - ax) / dx; val v = (r.x1 - ax) / dx; if (u > v) { t0 = max(t0, v); t1 = min(t1, u) } else { t0 = max(t0, u); t1 = min(t1, v) }; if (t0 > t1) return false }
        if (abs(dy) < 1e-6f) { if (ay < r.y0 || ay > r.y1) return false }
        else { val u = (r.y0 - ay) / dy; val v = (r.y1 - ay) / dy; if (u > v) { t0 = max(t0, v); t1 = min(t1, u) } else { t0 = max(t0, u); t1 = min(t1, v) }; if (t0 > t1) return false }
        return true
    }
    /** Rien n'arrête la lumière entre ces deux points. */
    fun libre(ax: Float, ay: Float, bx: Float, by: Float): Boolean { for (r in bouche) if (coupe(ax, ay, bx, by, r)) return false; return true }

    /**
     * Le plan de lumière d'une lampe posée en ([lx], [ly]) : LX × LY octets. [arrete] : le calcul n'est plus voulu. [vite] : pendant
     * que la lampe suit le doigt, un point sur trois et moins de rayons ; le vrai calcul se fait quand on la lâche.
     */
    fun lampe(lx: Float, ly: Float, vite: Boolean = false, arrete: () -> Boolean = { false }): ByteArray {
        val sortie = ByteArray(LX * LY); val p2 = portee * portee
        val ns = if (vite) 4 else NS; val pas = if (vite) 3 else 1
        val sx = FloatArray(ns) { val a = it * 2.4f; lx + cos(a) * 26 * sqrt((it + .5f) / ns) }
        val sy = FloatArray(ns) { val a = it * 2.4f; ly + sin(a) * 26 * sqrt((it + .5f) / ns) }
        for (j in 0 until LY step pas) {
            if (arrete()) return sortie
            for (i in 0 until LX step pas) {
                val x = x(min(LX - 1, i + pas / 2)); val y = y(min(LY - 1, j + pas / 2)); val f = 1 / (1 + ((x - lx) * (x - lx) + (y - ly) * (y - ly)) / p2)
                if (f < .06f) continue
                var v = 0
                for (q in 0 until ns) if (libre(x, y, sx[q], sy[q])) v++
                val o = (255f * v / ns * f).toInt().toByte()
                for (b in j until min(LY, j + pas)) for (a in i until min(LX, i + pas)) sortie[b * LX + a] = o
            }
        }
        return sortie
    }

    /** Ce que le jour donne au sol par la fenêtre. */
    fun jour(): ByteArray {
        val sortie = ByteArray(LX * LY); val f = g.plan.fenetre; val fe = g.facadeFenetre
        if (f == null || fe == null) return sortie
        val nx = -fe.first; val ny = -fe.second; val b = g.dansFenetre(0f, 0f, 46f)!!
        val long = if (fe.first != 0f) f.y1 - f.y0 else f.x1 - f.x0
        val src = Array(12) { k ->
            val t = 13 + k * (long - 27) / 11
            if (fe.first != 0f) floatArrayOf(if (fe.first < 0) f.x1 + 7 else f.x0 - 7, b.y0 + t) else floatArrayOf(b.x0 + t, if (fe.second < 0) f.y1 + 7 else f.y0 - 7)
        }
        for (j in 0 until LY) for (i in 0 until LX) {
            val x = x(i); val y = y(j); var v = 0f
            for (s in src) {
                val dx = x - s[0]; val dy = y - s[1]; val av = dx * nx + dy * ny
                if (av > -7 && libre(x, y, s[0], s[1])) { val d = sqrt(dx * dx + dy * dy); v += max(0f, av / (d + 1)) / (1 + d * d / 90000f) }
            }
            sortie[j * LX + i] = min(255f, v * 34).toInt().toByte()
        }
        return sortie
    }

    private fun flou(a: FloatArray): FloatArray {
        val b = FloatArray(a.size); val c = FloatArray(a.size)
        for (j in 0 until LY) for (i in 0 until LX) { var s = 0f; var n = 0; for (q in -3..3) if (i + q in 0 until LX) { s += a[j * LX + i + q]; n++ }; b[j * LX + i] = s / n }
        for (j in 0 until LY) for (i in 0 until LX) { var s = 0f; var n = 0; for (q in -3..3) if (j + q in 0 until LY) { s += b[(j + q) * LX + i]; n++ }; c[j * LX + i] = s / n }
        return c
    }

    /** L'ombre de contact au pied des murs et des meubles posés au sol. */
    fun contact(meubles: List<Boite> = g.plan.meubles): ByteArray {
        val occ = FloatArray(LX * LY)
        (meubles.filter { it.b < 20 && it.genre == Geometrie.MEUBLE }.map { Rectangle(it.x0, it.y0, it.x1, it.y1) } + g.plan.murs).forEach { m ->
            var j = max(0, ceil((m.y0 - gy) * LY / gh - .5f).toInt())
            while (j < LY && y(j) < m.y1) { var i = max(0, ceil((m.x0 - gx) * LX / gl - .5f).toInt()); while (i < LX && x(i) < m.x1) { occ[j * LX + i] = 1f; i++ }; j++ }
        }
        val ao = flou(flou(occ))
        return ByteArray(ao.size) { (255 * (1 - .62f * min(1f, ao[it] * 1.5f))).toInt().toByte() }
    }

    companion object {
        /** La finesse des images de lumière. */
        const val LX = 212; const val LY = 352
        private const val NS = 10
    }
}

/** Une lampe de la maquette : sa place, si elle est allumée, sa force (0 à 1) et sa couleur (0 à 255). */
data class LampeMaquette(val id: String, val x: Float, val y: Float, val z: Float, val allumee: Boolean, val force: Float, val couleur: Triple<Int, Int, Int>)
