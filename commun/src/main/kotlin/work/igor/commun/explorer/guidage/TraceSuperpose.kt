package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Troncon
import kotlin.math.max
import kotlin.math.min

/**
 * Le tracé d'un trajet qui reprend, après l'étape, une route déjà prise pour y aller (retour du 31 décembre 2026) :
 * dessiné d'un trait, la suite recouvrait le chemin vers l'étape, qui disparaissait de la carte. Coupé à l'étape,
 * [versEtape] se dessine par-dessus [suite]. Pur.
 */
object TraceSuperpose {
    data class Coupe(val versEtape: Itineraire, val suite: Itineraire)

    /** Plus près que cela, deux routes se confondent à l'écran. */
    const val PRES_M = 20.0
    /** Ce qu'il faut de route commune, hors des abords de l'étape (où la suite repart toujours du même point). */
    const val COMMUN_M = 60.0
    private const val ABORDS_M = 60.0
    private const val PAS_M = 30.0

    /** Coupe [r] à l'étape, à [etapeM] mètres ; null : la suite ne repasse pas sur le chemin de l'étape. */
    fun coupe(r: Itineraire, etapeM: Double): Coupe? {
        val c = Geodesie.cumuls(r.trace)
        val total = c.lastOrNull() ?: return null
        if (r.trace.size < 3 || etapeM <= PAS_M || etapeM >= total - PAS_M) return null
        val i = c.indexOfFirst { it >= etapeM }.coerceIn(1, r.trace.size - 1)
        val point = Geodesie.pointA(r.trace, c, etapeM)
        val pile = c[i] - etapeM < 0.5
        val avant = r.trace.subList(0, i) + point
        val apres = listOf(point) + r.trace.subList(if (pile) i + 1 else i, r.trace.size)
        if (avant.size < 2 || apres.size < 2 || !superposes(avant, apres)) return null
        // Les indices de la suite : son point 0 est l'étape.
        val d = if (pile) i else i - 1
        return Coupe(
            r.copy(trace = avant, bouchons = morceaux(r.bouchons, 0, i, 0)),
            r.copy(trace = apres, bouchons = morceaux(r.bouchons, d, r.trace.size - 1, d)),
        )
    }

    private fun morceaux(l: List<Troncon>, de: Int, a: Int, decalage: Int) = l.mapNotNull { t ->
        val x = max(t.debut, de); val y = min(t.fin, a)
        if (y <= x) null else t.copy(debut = x - decalage, fin = y - decalage)
    }

    /** La suite repasse-t-elle près du chemin d'avant, sur [COMMUN_M] mètres au moins ? Un point tous les 30 m, par carreaux. */
    private fun superposes(avant: List<PointGeo>, apres: List<PointGeo>): Boolean {
        val ca = Geodesie.cumuls(avant)
        val carreaux = HashMap<Long, MutableList<PointGeo>>()
        for (p in points(avant, ca, 0.0, ca.last() - ABORDS_M)) carreaux.getOrPut(cle(p, 0, 0)) { mutableListOf() } += p
        val cb = Geodesie.cumuls(apres)
        var commun = 0.0
        for (q in points(apres, cb, ABORDS_M, cb.last())) {
            val pres = (-1..1).any { x -> (-1..1).any { y -> carreaux[cle(q, x, y)]?.any { Geodesie.distance(it, q) <= PRES_M } == true } }
            commun = if (pres) commun + PAS_M else 0.0
            if (commun >= COMMUN_M) return true
        }
        return false
    }

    /** Un carreau d'environ 50 m à nos latitudes. */
    private fun cle(p: PointGeo, x: Int, y: Int): Long =
        (Math.floor(p.lat / 0.0005).toLong() + y) * 10_000_000L + Math.floor(p.lon / 0.0005).toLong() + x

    private fun points(l: List<PointGeo>, c: DoubleArray, de: Double, a: Double): List<PointGeo> {
        val out = mutableListOf<PointGeo>()
        var d = de; var i = 1
        while (d < a) {
            while (i < l.size - 1 && c[i] < d) i++
            val n = c[i] - c[i - 1]
            val f = if (n > 0) ((d - c[i - 1]) / n).coerceIn(0.0, 1.0) else 0.0
            out += PointGeo(l[i - 1].lat + (l[i].lat - l[i - 1].lat) * f, l[i - 1].lon + (l[i].lon - l[i - 1].lon) * f)
            d += PAS_M
        }
        return out
    }
}
