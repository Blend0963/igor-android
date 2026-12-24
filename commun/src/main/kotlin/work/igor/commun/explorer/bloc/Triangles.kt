package work.igor.commun.explorer.bloc

/**
 * Le découpage d'un contour (et de ses trous) en triangles, par « oreilles » : la méthode d'earcut (Mapbox, licence ISC :
 * https://github.com/mapbox/earcut), réécrite sans son index spatial, inutile sur des contours de bâtiments.
 */
internal object Triangles {
    private class N(val i: Int, val x: Int, val y: Int) { lateinit var avant: N; lateinit var apres: N }

    /** [plat] : x, y, x, y… ; [trous] : le rang du premier sommet de chaque trou. Rend des rangs de sommets, trois par trois. */
    fun decoupe(plat: IntArray, trous: IntArray): IntArray {
        val n = plat.size / 2
        val ext = liste(plat, 0, if (trous.isEmpty()) n else trous[0], true) ?: return IntArray(0)
        var tete: N = ext
        if (trous.isNotEmpty()) {
            val l = ArrayList<N>()
            for (k in trous.indices) liste(plat, trous[k], if (k + 1 < trous.size) trous[k + 1] else n, false)?.let { l += gauche(it) }
            l.sortBy { it.x }
            for (t in l) tete = relie(t, tete)
        }
        val r = Tas()
        nettoie(tete)?.let { oreilles(it, r, 0) }
        return r.rends()
    }

    private class Tas { var t = IntArray(96); var n = 0
        fun trois(a: Int, b: Int, c: Int) { if (n + 3 > t.size) t = t.copyOf(t.size * 2); t[n++] = a; t[n++] = b; t[n++] = c }
        fun rends(): IntArray = t.copyOf(n) }

    private fun liste(p: IntArray, de: Int, a: Int, horaire: Boolean): N? {
        var s = 0L; var j = a - 1
        for (i in de until a) { s += (p[2 * j] - p[2 * i]).toLong() * (p[2 * i + 1] + p[2 * j + 1]); j = i }
        var d: N? = null
        if (horaire == s > 0) for (i in de until a) d = pose(i, p[2 * i], p[2 * i + 1], d) else for (i in a - 1 downTo de) d = pose(i, p[2 * i], p[2 * i + 1], d)
        val f = d ?: return null
        if (f !== f.apres && egal(f, f.apres)) { val x = f.apres; ote(f); d = x }
        return d
    }

    private fun pose(i: Int, x: Int, y: Int, d: N?): N { val p = N(i, x, y); if (d == null) { p.avant = p; p.apres = p } else { p.apres = d.apres; p.avant = d; d.apres.avant = p; d.apres = p }; return p }
    private fun ote(p: N) { p.apres.avant = p.avant; p.avant.apres = p.apres }
    private fun egal(a: N, b: N) = a.x == b.x && a.y == b.y
    private fun aire(p: N, q: N, r: N): Long = (q.y - p.y).toLong() * (r.x - q.x) - (q.x - p.x).toLong() * (r.y - q.y)
    private fun dans(ax: Int, ay: Int, bx: Int, by: Int, cx: Int, cy: Int, px: Int, py: Int): Boolean =
        (cx - px).toLong() * (ay - py) >= (ax - px).toLong() * (cy - py) && (ax - px).toLong() * (by - py) >= (bx - px).toLong() * (ay - py) &&
            (bx - px).toLong() * (cy - py) >= (cx - px).toLong() * (by - py)

    /** Retire les points alignés et doubles. */
    private fun nettoie(de: N, fin0: N = de): N? {
        var fin = fin0; var p = de; var encore: Boolean
        do {
            encore = false
            if (egal(p, p.apres) || aire(p.avant, p, p.apres) == 0L) {
                ote(p); p = p.avant; fin = p
                if (p === p.apres) return null
                encore = true
            } else p = p.apres
        } while (encore || p !== fin)
        return fin
    }

    private fun oreilles(de: N, r: Tas, passe: Int) {
        var o = de; var arret = o
        while (o.avant !== o.apres) {
            val a = o.avant; val c = o.apres
            if (oreille(o)) { r.trois(a.i, o.i, c.i); ote(o); o = c.apres; arret = c.apres; continue }
            o = c
            if (o === arret) {
                when (passe) {
                    0 -> nettoie(o)?.let { oreilles(it, r, 1) }
                    1 -> nettoie(o)?.let { oreilles(soigne(it, r), r, 2) }
                    else -> coupe(o, r)
                }
                return
            }
        }
    }

    private fun oreille(o: N): Boolean {
        val a = o.avant; val c = o.apres
        if (aire(a, o, c) >= 0) return false
        var p = c.apres
        while (p !== a) { if (dans(a.x, a.y, o.x, o.y, c.x, c.y, p.x, p.y) && aire(p.avant, p, p.apres) >= 0) return false; p = p.apres }
        return true
    }

    /** Un contour qui se croise un peu : la petite boucle est retirée. */
    private fun soigne(de: N, r: Tas): N {
        var d = de; var p = d
        do {
            val a = p.avant; val b = p.apres.apres
            if (!egal(a, b) && croise(a, p, p.apres, b) && dedans(a, b) && dedans(b, a)) { r.trois(a.i, p.i, b.i); ote(p); ote(p.apres); d = b; p = b }
            p = p.apres
        } while (p !== d)
        return nettoie(p) ?: p
    }

    private fun coupe(de: N, r: Tas) {
        var a = de
        do {
            var b = a.apres.apres
            while (b !== a.avant) {
                if (a.i != b.i && diagonale(a, b)) {
                    val c = separe(a, b)
                    nettoie(a, a.apres)?.let { oreilles(it, r, 0) }; nettoie(c, c.apres)?.let { oreilles(it, r, 0) }
                    return
                }
                b = b.apres
            }
            a = a.apres
        } while (a !== de)
    }

    private fun gauche(d: N): N { var p = d; var m = d; do { if (p.x < m.x || p.x == m.x && p.y < m.y) m = p; p = p.apres } while (p !== d); return m }

    private fun relie(t: N, ext: N): N {
        val pont = pont(t, ext) ?: return ext
        val r = separe(pont, t)
        nettoie(r, r.apres)
        return nettoie(pont, pont.apres) ?: ext
    }

    /** Le sommet du contour qui voit le trou, vers la gauche. */
    private fun pont(t: N, ext: N): N? {
        var p = ext; var qx = Double.NEGATIVE_INFINITY; var m: N? = null
        do {
            if (t.y <= p.y && t.y >= p.apres.y && p.apres.y != p.y) {
                val x = p.x + (t.y - p.y).toDouble() * (p.apres.x - p.x) / (p.apres.y - p.y)
                if (x <= t.x && x > qx) { qx = x; m = if (p.x < p.apres.x) p else p.apres; if (x == t.x.toDouble()) return m }
            }
            p = p.apres
        } while (p !== ext)
        val m0 = m ?: return null
        var bon: N = m0; var tan = Double.POSITIVE_INFINITY; p = m0
        do {
            if (t.x >= p.x && p.x >= m0.x && t.x != p.x && dansReel(if (t.y < m0.y) t.x.toDouble() else qx, t.y, m0.x, m0.y, if (t.y < m0.y) qx else t.x.toDouble(), t.y, p.x, p.y)) {
                val k = kotlin.math.abs(t.y - p.y).toDouble() / (t.x - p.x)
                if (dedans(p, t) && (k < tan || k == tan && (p.x > bon.x || p.x == bon.x && aire(bon.avant, bon, p.avant) < 0 && aire(p.apres, bon, bon.apres) < 0))) { bon = p; tan = k }
            }
            p = p.apres
        } while (p !== m0)
        return bon
    }

    private fun dansReel(ax: Double, ay: Int, bx: Int, by: Int, cx: Double, cy: Int, px: Int, py: Int): Boolean =
        (cx - px) * (ay - py) >= (ax - px) * (cy - py) && (ax - px) * (by - py) >= (bx - px).toDouble() * (ay - py) && (bx - px).toDouble() * (cy - py) >= (cx - px) * (by - py)

    private fun signe(v: Long) = if (v > 0) 1 else if (v < 0) -1 else 0
    private fun sur(p: N, q: N, r: N) = q.x <= maxOf(p.x, r.x) && q.x >= minOf(p.x, r.x) && q.y <= maxOf(p.y, r.y) && q.y >= minOf(p.y, r.y)
    private fun croise(p1: N, q1: N, p2: N, q2: N): Boolean {
        val a = signe(aire(p1, q1, p2)); val b = signe(aire(p1, q1, q2)); val c = signe(aire(p2, q2, p1)); val d = signe(aire(p2, q2, q1))
        return a != b && c != d || a == 0 && sur(p1, p2, q1) || b == 0 && sur(p1, q2, q1) || c == 0 && sur(p2, p1, q2) || d == 0 && sur(p2, q1, q2)
    }
    private fun dedans(a: N, b: N): Boolean =
        if (aire(a.avant, a, a.apres) < 0) aire(a, b, a.apres) >= 0 && aire(a, a.avant, b) >= 0 else aire(a, b, a.avant) < 0 || aire(a, a.apres, b) < 0

    private fun diagonale(a: N, b: N): Boolean {
        if (a.apres.i == b.i || a.avant.i == b.i) return false
        var p = a
        do { if (p.i != a.i && p.apres.i != a.i && p.i != b.i && p.apres.i != b.i && croise(p, p.apres, a, b)) return false; p = p.apres } while (p !== a)
        if (!dedans(a, b) || !dedans(b, a)) return false
        p = a; var d = false; val px = (a.x + b.x) / 2.0; val py = (a.y + b.y) / 2.0
        do { if (p.y > py != p.apres.y > py && p.apres.y != p.y && px < (p.apres.x - p.x) * (py - p.y) / (p.apres.y - p.y) + p.x) d = !d; p = p.apres } while (p !== a)
        return d
    }

    private fun separe(a: N, b: N): N {
        val a2 = N(a.i, a.x, a.y); val b2 = N(b.i, b.x, b.y); val an = a.apres; val bp = b.avant
        a.apres = b; b.avant = a; a2.apres = an; an.avant = a2; b2.apres = a2; a2.avant = b2; bp.apres = b2; b2.avant = bp
        return b2
    }
}
