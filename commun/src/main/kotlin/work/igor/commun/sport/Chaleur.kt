package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Coloration
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln

/** Une case de la grille de chaleur : ses bords (degrés), le nombre de sorties qui y passent, son intensité et sa couleur. */
data class CaseChaleur(
    val sud: Double, val ouest: Double, val nord: Double, val est: Double,
    val nombre: Int, val intensite: Double, val couleur: Long,
)

/**
 * « Tous mes passages » (croquis 95, planche 2, écran 6) : les sorties superposées, plus lumineuses là où l'on passe
 * souvent. Le monde est découpé en cases de [TAILLE_M] ; chaque sortie compte une fois par case qu'elle traverse
 * (tourner en rond ne réchauffe pas une case). L'intensité suit le logarithme du nombre de passages : une case
 * traversée une fois reste visible à côté d'une case traversée cent fois.
 */
object GrilleChaleur {
    const val TAILLE_M = 40.0
    const val CASES_MAX = 20_000
    private const val M_PAR_DEGRE = 111_195.0
    /** Au-delà, un segment est un saut (GPS perdu) : on ne le remplit pas. */
    private const val SAUT_M = 2_000.0

    /** Du rare au souvent : un rouge sombre, le rouge de l'œil, l'ambre. */
    const val RARE = 0xFF6E1E1A
    val DEGRADE = listOf(RARE, Coloration.BRULANT, Coloration.CHAUD)

    fun de(traces: List<List<PointGeo>>, tailleM: Double = TAILLE_M): List<CaseChaleur> {
        val ref = traces.firstOrNull { it.isNotEmpty() }?.first() ?: return emptyList()
        val dLat = tailleM / M_PAR_DEGRE
        val dLon = tailleM / (M_PAR_DEGRE * cos(Math.toRadians(ref.lat)).coerceAtLeast(0.05))
        val comptes = HashMap<Long, Int>()
        for (t in traces) {
            val vues = HashSet<Long>()
            for ((k, p) in t.withIndex()) {
                vues += cle(p.lat, p.lon, dLat, dLon)
                if (k == 0) continue
                val a = t[k - 1]
                val pas = ceil(maxOf(abs(p.lat - a.lat) / dLat, abs(p.lon - a.lon) / dLon) * 2).toInt()
                if (pas <= 1 || pas > 2 * SAUT_M / tailleM) continue
                for (s in 1 until pas) {
                    val f = s.toDouble() / pas
                    vues += cle(a.lat + (p.lat - a.lat) * f, a.lon + (p.lon - a.lon) * f, dLat, dLon)
                }
            }
            for (c in vues) comptes[c] = (comptes[c] ?: 0) + 1
        }
        if (comptes.isEmpty()) return emptyList()
        val max = comptes.values.max()
        return comptes.entries.sortedByDescending { it.value }.take(CASES_MAX).map { (c, n) ->
            val i = (c shr 32).toInt(); val j = c.toInt()
            val x = if (max <= 1) 1.0 else ln(1.0 + n) / ln(1.0 + max)
            CaseChaleur(i * dLat, j * dLon, (i + 1) * dLat, (j + 1) * dLon, n, x, couleur(x))
        }
    }

    /** La couleur d'une intensité (0 : rare, 1 : souvent). */
    fun couleur(x: Double): Long {
        val y = x.coerceIn(0.0, 1.0) * (DEGRADE.size - 1)
        val i = y.toInt().coerceAtMost(DEGRADE.size - 2)
        return Coloration.melange(DEGRADE[i], DEGRADE[i + 1], y - i)
    }

    private fun cle(lat: Double, lon: Double, dLat: Double, dLon: Double): Long {
        val i = floor(lat / dLat).toLong(); val j = floor(lon / dLon).toLong()
        return (i shl 32) or (j and 0xFFFFFFFFL)
    }
}
