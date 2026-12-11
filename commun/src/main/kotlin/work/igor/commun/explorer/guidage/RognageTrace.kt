package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.min

/**
 * Le tracé du guidage pâli exactement sous la flèche (défaut du 11 décembre 2026 : le bleu restait derrière elle et
 * s'effaçait « bloc par bloc », la ligne n'étant redécoupée qu'une fois par seconde et tous les 15 m).
 *
 * La route est dessinée entière une fois par itinéraire, pâle dessous, bleue dessus ; le bleu est rogné de 0 à la
 * flèche par « line-trim-offset » de Mapbox, que la carte règle à chaque image. La fraction est celle de
 * « line-progress » : mesurée dans la projection de Mercator, comme les arrêts de [DegradeTrafic] (un mètre vaut
 * 1 / cos(latitude)), pas en mètres.
 *
 * Les longueurs cumulées (mètres et Mercator) sont calculées une fois par tracé ; [fraction] et [abscisse] ne
 * parcourent ensuite qu'un petit morceau du tracé. Pur, sans Android : essayé dans RognageTraceTest.
 */
class RognageTrace(val trace: List<PointGeo>) {
    private val cumulsM: DoubleArray = Geodesie.cumuls(trace)
    private val cumulsMercator: DoubleArray = DegradeTrafic.mercator(trace)

    /** La longueur du tracé, en mètres. */
    val total: Double = cumulsM.lastOrNull() ?: 0.0

    /** L'abscisse en mètres du point d'indice [i] du tracé. */
    fun metres(i: Int): Double = if (cumulsM.isEmpty()) 0.0 else cumulsM[i.coerceIn(0, cumulsM.size - 1)]

    /** La fraction « line-progress » (0 à 1) du point à [a] mètres du début ; bornée, 0 pour un tracé nul. */
    fun fraction(a: Double): Double {
        if (trace.size < 2 || total <= 0.0 || a.isNaN() || a <= 0.0) return 0.0
        if (a >= total) return 1.0
        val i = segment(a)
        val l = cumulsM[i] - cumulsM[i - 1]
        val t = if (l > 0) (a - cumulsM[i - 1]) / l else 0.0
        val m = cumulsMercator[i - 1] + t * (cumulsMercator[i] - cumulsMercator[i - 1])
        return (m / cumulsMercator.last()).coerceIn(0.0, 1.0)
    }

    /**
     * L'abscisse (mètres) du point du tracé le plus proche de [p], cherché de [avant] mètres derrière [pres] (la
     * dernière abscisse connue) à [apres] mètres devant : une boucle ou un aller-retour ne fait pas sauter la flèche
     * sur l'autre passage. null si le tracé est à plus de [ecartMax] mètres (la flèche hors de l'itinéraire).
     */
    fun abscisse(p: PointGeo, pres: Double, avant: Double = AVANT_M, apres: Double = APRES_M, ecartMax: Double = ECART_MAX_M): Double? {
        if (trace.size < 2) return null
        val de = segment(max(0.0, pres - avant))
        val jusqua = min(trace.size, segment(min(total, pres + apres)) + 1)
        val s = Geodesie.surLigne(p, trace, de, jusqua)?.takeIf { it.distance <= ecartMax } ?: return null
        return cumulsM[s.segment - 1] + Geodesie.distance(trace[s.segment - 1], s.point)
    }

    /** L'indice de la fin du segment où tombe [a] mètres (1 … n-1), par dichotomie. */
    private fun segment(a: Double): Int {
        var bas = 1; var haut = trace.size - 1
        while (bas < haut) {
            val m = (bas + haut) / 2
            if (cumulsM[m] < a) bas = m + 1 else haut = m
        }
        return bas
    }

    companion object {
        /** La flèche peut reculer un peu (un saut du GPS en arrière) : la fenêtre commence 60 m derrière. */
        const val AVANT_M = 60.0
        /** Et elle avance d'une image à l'autre de quelques mètres : 400 m devant suffisent largement. */
        const val APRES_M = 400.0
        /** Au-delà, la flèche n'est pas sur l'itinéraire : le tracé ne bouge pas. */
        const val ECART_MAX_M = 50.0
    }
}
