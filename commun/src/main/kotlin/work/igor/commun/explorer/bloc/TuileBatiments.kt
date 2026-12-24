package work.igor.commun.explorer.bloc

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import work.igor.commun.explorer.PointGeo

/** Un bâtiment d'une tuile : ses anneaux (x, y, x, y… en 1/8192 de tuile, le contour puis ses trous) et ses hauteurs (décimètres). */
class Batiment(val anneaux: List<IntArray>, val bas: Int, val haut: Int)

/**
 * Les bâtiments d'une tuile vectorielle (couche « building » de mapbox-streets-v8 : height, min_height, extrude,
 * underground). Une tuile illisible lève une exception ; un bâtiment mal formé manque, les autres restent.
 */
object TuileBatiments {
    /** Le détail des tuiles : le même à tout zoom, une seule mise en mémoire. */
    const val ZOOM = 15
    const val GRAIN = 8192

    private class Lecteur(val o: ByteArray, var i: Int, val fin: Int) {
        fun entier(): Long { var r = 0L; var s = 0; while (true) { check(i < fin && s < 64) { "tuile illisible" }; val b = o[i++].toInt(); r = r or ((b and 127).toLong() shl s); if (b >= 0) return r; s += 7 } }
        fun sous(): Lecteur { val n = entier(); check(n >= 0 && n <= fin - i) { "tuile illisible" }; val l = Lecteur(o, i, i + n.toInt()); i += n.toInt(); return l }
        fun mot(): String = sous().let { String(o, it.i, it.fin - it.i, Charsets.UTF_8) }
        fun passe(t: Int) { when (t) { 0 -> entier(); 1 -> i += 8; 2 -> sous(); 5 -> i += 4; else -> error("tuile illisible") }; check(i <= fin) { "tuile illisible" } }
        inline fun champs(f: (Int, Int) -> Boolean) { while (i < fin) { val c = entier().toInt(); if (!f(c ushr 3, c and 7)) passe(c and 7) } }
        fun zig(): Int = entier().let { ((it ushr 1) xor -(it and 1)).toInt() }
    }

    fun lis(octets: ByteArray): List<Batiment> {
        val r = ArrayList<Batiment>()
        val l = Lecteur(octets, 0, octets.size)
        l.champs { n, _ -> if (n == 3) { couche(l.sous(), r); true } else false }
        return r
    }

    private fun couche(c: Lecteur, dans: MutableList<Batiment>) {
        var nom = ""; var etendue = 4096; val formes = ArrayList<Lecteur>(); val cles = ArrayList<String>(); val vals = ArrayList<Any?>()
        c.champs { n, _ ->
            when (n) {
                1 -> nom = c.mot(); 2 -> formes += c.sous(); 3 -> cles += c.mot(); 4 -> vals += valeur(c.sous())
                5 -> etendue = c.entier().toInt(); else -> return@champs false
            }; true
        }
        if (nom != "building" || etendue <= 0) return
        for (f in formes) runCatching { forme(f, cles, vals, etendue, dans) }
    }

    private fun valeur(v: Lecteur): Any? {
        var r: Any? = null
        v.champs { n, _ ->
            when (n) {
                1 -> r = v.mot()
                2 -> { r = Float.fromBits(petit(v, 4).toInt()).toDouble(); v.i += 4 }
                3 -> { r = Double.fromBits(petit(v, 8)); v.i += 8 }
                4, 5 -> r = v.entier().toDouble(); 6 -> r = v.zig().toDouble(); 7 -> r = v.entier() != 0L
                else -> return@champs false
            }; true
        }
        return r
    }
    private fun petit(v: Lecteur, n: Int): Long { check(v.i + n <= v.fin) { "tuile illisible" }; var r = 0L; for (k in n - 1 downTo 0) r = (r shl 8) or (v.o[v.i + k].toLong() and 255); return r }

    private fun forme(l: Lecteur, cles: List<String>, vals: List<Any?>, etendue: Int, dans: MutableList<Batiment>) {
        val p = HashMap<String, Any?>(); var type = 0; var g: Lecteur? = null
        l.champs { n, _ ->
            when (n) {
                2 -> { val t = l.sous(); while (t.i < t.fin) { val c = t.entier().toInt(); val v = t.entier().toInt(); p[cles[c]] = vals[v] } }
                3 -> type = l.entier().toInt(); 4 -> g = l.sous(); else -> return@champs false
            }; true
        }
        fun dit(n: String) = p[n]?.toString()
        if (type != 3 || g == null || dit("extrude") == "false" || dit("underground") == "true") return
        // Hauteur absente : le bâtiment ne se dresse pas (rien d'inventé).
        val h = ((p["height"] as? Double ?: return) * 10).coerceAtMost(9000.0).roundToInt(); val b = (((p["min_height"] as? Double) ?: 0.0) * 10).roundToInt().coerceAtLeast(0)
        if (h <= b) return
        var sens = 0.0; val polys = ArrayList<ArrayList<IntArray>>()
        for (q in anneaux(g!!, etendue)) {
            val a = aire(q); if (a == 0.0 || q.size < 6) continue
            if (sens == 0.0) sens = a
            if (a * sens > 0) polys += arrayListOf(q) else polys.lastOrNull()?.add(q)
        }
        for (q in polys) {
            // Hors de la tuile (dans sa marge) : la voisine le dessine.
            val c = q[0]
            if ((c.indices step 2).none { c[it] in 0..GRAIN && c[it + 1] in 0..GRAIN }) continue
            if (q.any { a -> a.any { it < -GRAIN || it > 2 * GRAIN } }) continue
            dans += Batiment(q, b, h)
        }
    }

    private fun anneaux(g: Lecteur, etendue: Int): List<IntArray> {
        val r = ArrayList<IntArray>(); var x = 0; var y = 0; var c = ArrayList<Int>()
        fun ferme() { if (c.size >= 6) r += c.toIntArray(); c = ArrayList() }
        while (g.i < g.fin) {
            val k = g.entier().toInt(); var n = k ushr 3
            if (k and 7 == 7) { ferme(); continue }
            while (n-- > 0) { x += g.zig(); y += g.zig(); if (k and 7 == 1) ferme(); c += (x.toLong() * GRAIN / etendue).toInt(); c += (y.toLong() * GRAIN / etendue).toInt() }
        }
        ferme()
        return r
    }

    internal fun aire(q: IntArray): Double { var s = 0.0; val n = q.size / 2; for (i in 0 until n) { val j = (i + 1) % n; s += q[2 * i].toDouble() * q[2 * j + 1] - q[2 * j].toDouble() * q[2 * i + 1] }; return s / 2 }
}

/**
 * Le maillage d'une tuile, prêt pour la carte graphique : 12 octets par sommet (x, y en 1/8192 de tuile, z et la hauteur
 * du bâtiment en décimètres, puis la normale sur trois octets). Fabriqué une seule fois, hors du fil qui dessine.
 */
object MaillageBatiments {
    const val OCTETS = 12

    private class Tas { var t = ShortArray(6 * 4096); var n = 0
        fun sommet(x: Int, y: Int, z: Int, h: Int, nx: Int, ny: Int, nz: Int) {
            if (n + 6 > t.size) t = t.copyOf(t.size * 2)
            t[n] = x.toShort(); t[n + 1] = y.toShort(); t[n + 2] = z.toShort(); t[n + 3] = h.toShort()
            t[n + 4] = ((nx and 255) or (ny and 255 shl 8)).toShort(); t[n + 5] = (nz and 255).toShort(); n += 6
        } }

    fun fabrique(batiments: List<Batiment>): ShortArray {
        val t = Tas()
        for (b in batiments) runCatching { un(t, b) }
        return t.t.copyOf(t.n)
    }

    private fun un(t: Tas, b: Batiment) {
        val plat = ArrayList<Int>(); val trous = ArrayList<Int>()
        b.anneaux.forEachIndexed { r, q0 ->
            // Le contour dans un sens, les trous dans l'autre : les murs regardent toujours dehors.
            val a = TuileBatiments.aire(q0); if (a == 0.0) return@forEachIndexed
            val q = if (a < 0 == (r == 0)) IntArray(q0.size) { i -> q0[q0.size - 2 - (i and 1.inv()) + (i and 1)] } else q0
            if (r > 0) trous += plat.size / 2
            for (v in q) plat += v
            val n = q.size / 2
            for (i in 0 until n) {
                val j = (i + 1) % n; val ax = q[2 * i]; val ay = q[2 * i + 1]; val bx = q[2 * j]; val by = q[2 * j + 1]
                val l = hypot((bx - ax).toDouble(), (by - ay).toDouble()); if (l == 0.0) continue
                val nx = ((by - ay) / l * 127).roundToInt(); val ny = (-(bx - ax) / l * 127).roundToInt()
                t.sommet(ax, ay, b.bas, b.haut, nx, ny, 0); t.sommet(ax, ay, b.haut, b.haut, nx, ny, 0); t.sommet(bx, by, b.haut, b.haut, nx, ny, 0)
                t.sommet(ax, ay, b.bas, b.haut, nx, ny, 0); t.sommet(bx, by, b.haut, b.haut, nx, ny, 0); t.sommet(bx, by, b.bas, b.haut, nx, ny, 0)
            }
        }
        val p = plat.toIntArray(); val ix = Triangles.decoupe(p, trous.toIntArray())
        for (i in ix.indices step 3) {
            val a = ix[i]; var c = ix[i + 1]; var d = ix[i + 2]
            if ((p[2 * c] - p[2 * a]).toLong() * (p[2 * d + 1] - p[2 * a + 1]) - (p[2 * d] - p[2 * a]).toLong() * (p[2 * c + 1] - p[2 * a + 1]) > 0) { val x = c; c = d; d = x }
            for (s in intArrayOf(a, c, d)) t.sommet(p[2 * s], p[2 * s + 1], b.haut, b.haut, 0, 0, 127)
        }
    }
}

/** Une tuile par son rang (est, sud) au zoom [TuileBatiments.ZOOM]. */
data class CleTuile(val x: Int, val y: Int)

/** Les tuiles de bâtiments utiles à une vue. */
object TuilesUtiles {
    private const val N = 1 shl TuileBatiments.ZOOM
    /** Vue de plus haut, aucun bâtiment ne se dresse. */
    const val ZOOM_MIN = 13.3
    /** Au-delà de cette distance (m), la brume a tout pris. */
    const val PORTEE_M = 1500.0

    /** Les tuiles à moins de [rayonM] du centre de la vue, les plus proches d'abord. */
    fun autour(centre: PointGeo, rayonM: Double): List<CleTuile> {
        val cx = Mercator.x(centre.lon) * N; val cy = Mercator.y(centre.lat) * N; val r = rayonM * Mercator.metre(centre.lat) * N
        val l = ArrayList<Pair<CleTuile, Double>>()
        for (x in kotlin.math.floor(cx - r).toInt()..kotlin.math.floor(cx + r).toInt()) for (y in kotlin.math.floor(cy - r).toInt()..kotlin.math.floor(cy + r).toInt()) {
            val d = hypot(maxOf(x - cx, 0.0, cx - x - 1), maxOf(y - cy, 0.0, cy - y - 1))
            if (d <= r && y in 0 until N) l += CleTuile(Math.floorMod(x, N), y) to hypot(x + 0.5 - cx, y + 0.5 - cy)
        }
        return l.sortedBy { it.second }.map { it.first }
    }

    /** Le rayon utile (m) : le carré du bloc, ou toute la portée en plein écran. */
    fun rayon(f: FormeBloc, zoom: Double, lat: Double, largeur: Double, hauteur: Double): Double =
        if (zoom < ZOOM_MIN) 0.0 else minOf(PORTEE_M, f.cote(largeur, hauteur) * Mercator.point(zoom) / Mercator.metre(lat) * 0.75)

    /**
     * Sans bord, les tuiles passées sous le bas de l'écran ou loin sur les côtés ne se dessinent pas. [e], [n] : le milieu de
     * la tuile depuis le centre de la vue (points, est et SUD), [cote] sa taille.
     */
    fun devant(e: Double, s: Double, cote: Double, cap: Double, pente: Double, largeur: Double, hauteur: Double, milieuY: Double): Boolean {
        val c = cap * Math.PI / 180; val i = pente * Math.PI / 180; val recul = VueBloc.RECUL * hauteur; val dy = hauteur - milieuY
        val bx = -kotlin.math.sin(c); val by = kotlin.math.cos(c)
        val pied = dy * recul / (recul * kotlin.math.cos(i) + dy * kotlin.math.sin(i)); val v = e * bx + s * by
        return v - cote * 0.75 <= pied && abs(e * by - s * bx) - cote * 0.75 <= largeur * 0.75 + maxOf(0.0, -v) * 0.55
    }
}
