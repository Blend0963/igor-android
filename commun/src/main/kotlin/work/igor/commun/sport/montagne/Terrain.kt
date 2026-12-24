package work.igor.commun.sport.montagne

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un relief prêt à dessiner (croquis 207, montagne.js) : tout ce qui coûte (pentes, ombres portées, creux) est calculé une
 * fois ici, hors du fil de l'écran ; à chaque image il ne reste qu'un dessin. Unités : le kilomètre, hauteurs grossies de 35 %.
 */
class Terrain(relief: Relief) {
    val emprise = relief.emprise
    val km = relief.emprise.km.toFloat()
    val min = relief.min
    val n = relief.n
    private val pas = km / (n - 1)
    private val z = FloatArray(n * n) { (relief.m[it] - relief.min) / 1000f * HAUT }

    /** Quatre octets par point : pente est, pente sud, ombre portée, creux. */
    val image: ByteArray = ombres()
    /** x, y, hauteur : un point sur deux. */
    val sommets: FloatArray
    val triangles: IntArray

    init {
        val w = (n - 1) / PAS + 1
        sommets = FloatArray(w * w * 3); triangles = IntArray((w - 1) * (w - 1) * 6)
        for (j in 0 until w) for (i in 0 until w) { val k = (j * w + i) * 3; sommets[k] = i * PAS * pas; sommets[k + 1] = j * PAS * pas; sommets[k + 2] = z[j * PAS * n + i * PAS] }
        var q = 0
        for (j in 0 until w - 1) for (i in 0 until w - 1) { val k = j * w + i; for (s in intArrayOf(k, k + 1, k + w, k + 1, k + w + 1, k + w)) triangles[q++] = s }
    }

    private fun a(i: Int, j: Int) = z[j.coerceIn(0, n - 1) * n + i.coerceIn(0, n - 1)]

    /** La hauteur (km, grossie) au point ([x], [y]) du bloc. */
    fun hauteur(x: Float, y: Float): Float {
        val u = (x / pas).coerceIn(0f, n - 1.001f); val v = (y / pas).coerceIn(0f, n - 1.001f)
        val i = u.toInt(); val j = v.toInt(); val p = u - i; val q = v - j
        return (a(i, j) * (1 - p) + a(i + 1, j) * p) * (1 - q) + (a(i, j + 1) * (1 - p) + a(i + 1, j + 1) * p) * q
    }

    private fun ombres(): ByteArray {
        val o = ByteArray(n * n * 4)
        val sl = hypot(SOLEIL_X, SOLEIL_Y); val sp = 0.5f / sl; val sx = SOLEIL_X / sl; val sy = SOLEIL_Y / sl
        val ca = FloatArray(8) { cos(it * 0.785f) }; val sa = FloatArray(8) { sin(it * 0.785f) }
        for (j in 0 until n) for (i in 0 until n) {
            val h = z[j * n + i]
            val gx = (a(i + 1, j) - a(i - 1, j)) / 2 / pas; val gy = (a(i, j + 1) - a(i, j - 1)) / 2 / pas; val l = sqrt(gx * gx + gy * gy + 1)
            var s = 1f; var t = 1.5f
            while (t < 46) {
                val x = i + sx * t; val y = j + sy * t
                if (x < 0 || y < 0) break
                val d = a(x.roundToInt(), y.roundToInt()) - h - t * pas * sp * 1.05f
                if (d > 0) s = min(s, 1 - min(1f, d / (.012f * t * .35f + .015f)))
                t *= 1.22f
            }
            var creux = 0f
            for (k in 0 until 8) { var m = 0f; for (r in RAYONS) m = max(m, (a((i + ca[k] * r).roundToInt(), (j + sa[k] * r).roundToInt()) - h) / (r * pas)); creux += m / sqrt(1 + m * m) }
            val k = (j * n + i) * 4
            o[k] = octet(-gx / l * .5f + .5f); o[k + 1] = octet(-gy / l * .5f + .5f); o[k + 2] = octet(.12f + .88f * max(0f, s)); o[k + 3] = octet(1 - creux / 8 * .95f)
        }
        // Les ombres portées sont adoucies une fois.
        val c = ByteArray(n * n) { o[it * 4 + 2] }
        for (j in 1 until n - 1) for (i in 1 until n - 1) { var s = 0; for (b in -1..1) for (e in -1..1) s += c[(j + b) * n + i + e].toInt() and 255; o[(j * n + i) * 4 + 2] = (s / 9).toByte() }
        return o
    }

    companion object {
        const val HAUT = 1.35f
        private const val PAS = 2
        private const val SOLEIL_X = -.62f
        private const val SOLEIL_Y = -.45f
        private val RAYONS = intArrayOf(2, 5, 10, 18)
        internal fun octet(v: Float): Byte = (v.coerceIn(0f, 1f) * 255).toInt().toByte()
    }
}

/**
 * Une trace posée sur un terrain : son ruban, et une image de distance qui dit à la montagne où tomber la lueur.
 * [points] : x, y en km dans le bloc ; [mesure] : de 0 à 1 par point (null là où elle manque).
 */
class Trace(terrain: Terrain, points: List<Pair<Float, Float>>, mesure: List<Double?>? = null) {
    val x: FloatArray; val y: FloatArray; val z: FloatArray
    val valeurs: FloatArray
    /** La place de chaque point le long de la trace, de 0 à 1, en distance : le doigt sur le profil y tombe juste. */
    val fractions: FloatArray
    /** a (3), b (3), bout, côté, début, fin : dix nombres, six sommets par morceau. */
    val ruban: FloatArray
    /** Distance, avancée, mesure, plein : [G] × [G]. */
    val lueur: ByteArray
    val barre: ByteArray

    init {
        val garde = reduit(points)
        val n = garde.size
        x = FloatArray(n) { points[garde[it]].first }; y = FloatArray(n) { points[garde[it]].second }; z = FloatArray(n) { terrain.hauteur(x[it], y[it]) }
        valeurs = FloatArray(n) { mesure?.getOrNull(garde[it])?.toFloat()?.coerceIn(0f, 1f) ?: .5f }
        val cumul = FloatArray(n); for (k in 1 until n) cumul[k] = cumul[k - 1] + hypot(x[k] - x[k - 1], y[k] - y[k - 1])
        val total = cumul.lastOrNull()?.takeIf { it > 0 } ?: 1f
        fractions = FloatArray(n) { cumul[it] / total }
        ruban = FloatArray(max(0, n - 1) * 60); var q = 0
        for (k in 0 until n - 1) for (c in COINS) {
            for (p in intArrayOf(k, k + 1)) { ruban[q++] = x[p]; ruban[q++] = y[p]; ruban[q++] = z[p] }
            ruban[q++] = c[0]; ruban[q++] = c[1]; ruban[q++] = fractions[k]; ruban[q++] = fractions[k + 1]
        }
        lueur = distances(terrain.km)
        barre = ByteArray(LARGEUR_BARRE * 4).also { o -> for (i in 0 until LARGEUR_BARRE) { o[i * 4] = Terrain.octet(valeur(i / (LARGEUR_BARRE - 1f))); o[i * 4 + 3] = -1 } }
    }

    val sommets: Int get() = ruban.size / 10

    private fun place(t: Float): Pair<Int, Float> {
        val f = t.coerceIn(0f, 1f); var k = fractions.binarySearch(f); if (k < 0) k = -k - 2
        k = k.coerceIn(0, max(0, fractions.size - 2))
        val l = (fractions.getOrElse(k + 1) { 1f } - fractions.getOrElse(k) { 0f })
        return k to if (l <= 0) 0f else ((f - fractions[k]) / l).coerceIn(0f, 1f)
    }
    private fun entre(v: FloatArray, t: Float): Float { if (v.size == 1) return v[0]; val (k, u) = place(t); return v[k] + (v[k + 1] - v[k]) * u }
    fun valeur(t: Float): Float = if (valeurs.isEmpty()) .5f else entre(valeurs, t)
    /** Le point (km) à la fraction [t] de la distance. */
    fun point(t: Float): Pair<Float, Float> = entre(x, t) to entre(y, t)

    private fun distances(km: Float): ByteArray {
        val g = ByteArray(G * G * 4); val n = x.size
        val px = FloatArray(n) { x[it] / km }; val py = FloatArray(n) { y[it] / km }
        for (j in 0 until G) for (i in 0 until G) {
            val cx = (i + .5f) / G; val cy = (j + .5f) / G; var m = 9f; var t = 0f
            for (k in 0 until n - 1) {
                val dx = px[k + 1] - px[k]; val dy = py[k + 1] - py[k]; val l = dx * dx + dy * dy
                val u = if (l == 0f) 0f else (((cx - px[k]) * dx + (cy - py[k]) * dy) / l).coerceIn(0f, 1f)
                val ex = cx - px[k] - u * dx; val ey = cy - py[k] - u * dy; val d = ex * ex + ey * ey
                if (d < m) { m = d; t = fractions[k] + (fractions[k + 1] - fractions[k]) * u }
            }
            val k = (j * G + i) * 4
            g[k] = Terrain.octet(sqrt(m)); g[k + 1] = Terrain.octet(t); g[k + 2] = Terrain.octet(valeur(t)); g[k + 3] = -1
        }
        return g
    }

    companion object {
        const val G = 128
        const val LARGEUR_BARRE = 256
        const val POINTS_MAX = 400
        private val COINS = arrayOf(floatArrayOf(0f, -1f), floatArrayOf(1f, -1f), floatArrayOf(1f, 1f), floatArrayOf(0f, -1f), floatArrayOf(1f, 1f), floatArrayOf(0f, 1f))

        /** Les places gardées : au plus [POINTS_MAX], sans deux points au même endroit ; le premier et le dernier toujours. */
        internal fun reduit(p: List<Pair<Float, Float>>): List<Int> {
            if (p.size < 2) return p.indices.toList()
            val pas = max(1.0, (p.size - 1) / (POINTS_MAX - 1.0)); val r = ArrayList<Int>(); var f = 0.0
            while (f.roundToInt() < p.size - 1) { val i = f.roundToInt(); if (r.isEmpty() || p[i] != p[r.last()]) r += i; f += pas }
            if (r.size > 1 && p[r.last()] == p.last()) r.removeAt(r.size - 1)
            r += p.size - 1
            return r
        }
    }
}

/** Les cases du territoire sur un bloc : une image de [N] × [N], allumée où l'on est passé. */
object CasesTerritoire {
    const val N = 48
    /** [cases] : x, y (km) du centre de chaque case parcourue. */
    fun image(km: Float, cases: Sequence<Pair<Double, Double>>): ByteArray {
        val g = ByteArray(N * N * 4)
        for ((x, y) in cases) { val i = (x / km * N).toInt(); val j = (y / km * N).toInt(); if (x >= 0 && y >= 0 && i < N && j < N) { g[(j * N + i) * 4] = -1; g[(j * N + i) * 4 + 3] = -1 } }
        return g
    }
}
