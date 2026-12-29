package work.igor.commun.maquette

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Les formes libres de la maquette (croquis 234 et 235) : un contour, étiré le long d'un axe, aux arêtes cassées. Le contour et les
 * cotes sont en points du plan ; [sommets] les rend prêts pour [Geometrie] (mêmes [Geometrie.PAS] nombres par sommet).
 * La maquette de la maison n'en a pas : elle reste faite de ses boîtes.
 */
class Volumes {
    enum class Axe { Y, Z }
    private var t = FloatArray(16_384); private var n = 0
    val sommets: FloatArray get() = t.copyOf(n)

    private fun sommet(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, teinte: Float, genre: Int) {
        if (n + Geometrie.PAS > t.size) t = t.copyOf(t.size * 2)
        t[n++] = x; t[n++] = y; t[n++] = z; t[n++] = nx; t[n++] = ny; t[n++] = nz; t[n++] = teinte; t[n++] = genre.toFloat(); t[n++] = 0f; t[n++] = 0f
    }

    /** Le contour [c] (u, v), de [d0] à [d1] le long de l'[axe], ses arêtes cassées de [b]. */
    fun volume(c: List<Pair<Float, Float>>, axe: Axe, d0: Float, d1: Float, b: Float, teinte: Float, genre: Int = Geometrie.MEUBLE) {
        val k = c.size
        fun pose(u: Float, v: Float, d: Float, nu: Float, nv: Float, nd: Float) = if (axe == Axe.Z) sommet(u, v, d, nu, nv, nd, teinte, genre) else sommet(u, d, v, nu, nd, nv, teinte, genre)
        var aire = 0f
        for (i in 0 until k) { val p = c[i]; val q = c[(i + 1) % k]; aire += p.first * q.second - q.first * p.second }
        val s = if (aire > 0) 1f else -1f
        val nor = List(k) { i -> val a = c[(i + k - 1) % k]; val q = c[(i + 1) % k]; val u = q.first - a.first; val v = q.second - a.second; val l = hypot(u, v).takeIf { it > 0 } ?: 1f; v / l * s to -u / l * s }
        val dedans = List(k) { i -> c[i].first - nor[i].first * b to c[i].second - nor[i].second * b }
        val mu = c.sumOf { it.first.toDouble() }.toFloat() / k; val mv = c.sumOf { it.second.toDouble() }.toFloat() / k
        val r = 1 / sqrt(2f)
        for (i in 0 until k) {
            val j = (i + 1) % k; val ci = c[i]; val cj = c[j]; val ni = nor[i]; val nj = nor[j]; val di = dedans[i]; val dj = dedans[j]
            // Le flanc.
            pose(ci.first, ci.second, d0 + b, ni.first, ni.second, 0f); pose(cj.first, cj.second, d0 + b, nj.first, nj.second, 0f); pose(cj.first, cj.second, d1 - b, nj.first, nj.second, 0f)
            pose(ci.first, ci.second, d0 + b, ni.first, ni.second, 0f); pose(cj.first, cj.second, d1 - b, nj.first, nj.second, 0f); pose(ci.first, ci.second, d1 - b, ni.first, ni.second, 0f)
            // L'arête cassée et le plat, de chaque côté.
            for (w in floatArrayOf(1f, -1f)) {
                val bout = if (w > 0) d1 else d0; val bord = if (w > 0) d1 - b else d0 + b
                val iu = ni.first * r; val iv = ni.second * r; val ju = nj.first * r; val jv = nj.second * r; val nd = w * r
                pose(ci.first, ci.second, bord, iu, iv, nd); pose(cj.first, cj.second, bord, ju, jv, nd); pose(dj.first, dj.second, bout, ju, jv, nd)
                pose(ci.first, ci.second, bord, iu, iv, nd); pose(dj.first, dj.second, bout, ju, jv, nd); pose(di.first, di.second, bout, iu, iv, nd)
                pose(mu, mv, bout, 0f, 0f, w); pose(di.first, di.second, bout, 0f, 0f, w); pose(dj.first, dj.second, bout, 0f, 0f, w)
            }
        }
    }

    /** Une boîte aux arêtes vives, posée de [b] à [h] (un paquet qui circule). */
    fun boite(x0: Float, y0: Float, x1: Float, y1: Float, b: Float, h: Float, teinte: Float, genre: Int) {
        fun face(nx: Float, ny: Float, nz: Float, vararg p: Float) { for (k in ORDRE) sommet(p[k * 3], p[k * 3 + 1], p[k * 3 + 2], nx, ny, nz, teinte, genre) }
        face(0f, 0f, 1f, x0, y0, h, x1, y0, h, x1, y1, h, x0, y1, h)
        face(0f, -1f, 0f, x0, y0, b, x1, y0, b, x1, y0, h, x0, y0, h); face(0f, 1f, 0f, x1, y1, b, x0, y1, b, x0, y1, h, x1, y1, h)
        face(-1f, 0f, 0f, x0, y1, b, x0, y0, b, x0, y0, h, x0, y1, h); face(1f, 0f, 0f, x1, y0, b, x1, y1, b, x1, y1, h, x1, y0, h)
    }

    companion object {
        private val ORDRE = intArrayOf(0, 1, 2, 0, 2, 3)
        /** Un rectangle aux coins ronds de rayon [r] ; [pas] : combien de facettes par coin. */
        fun rect(u0: Float, v0: Float, u1: Float, v1: Float, r: Float = 6f, pas: Int = 6): List<Pair<Float, Float>> = buildList {
            val q = (PI / 2).toFloat()
            listOf(Triple(u1 - r, v0 + r, -q), Triple(u1 - r, v1 - r, 0f), Triple(u0 + r, v1 - r, q), Triple(u0 + r, v0 + r, 2 * q)).forEach { (u, v, a) -> for (i in 0..pas) { val b = a + i * q / pas; add(u + cos(b) * r to v + sin(b) * r) } }
        }
    }
}
