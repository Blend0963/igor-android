package work.igor.voiture.guidage

import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.TrameGuidageWire
import kotlin.math.roundToInt

/**
 * La dernière trame du téléphone, avancée du chemin fait depuis sa réception (conception « GPS fluide » du
 * 11 décembre 2026). Dans un tunnel, le téléphone ne joint plus le site et l'autoradio ne reçoit plus rien : il
 * continue alors sur l'itinéraire à la vitesse lue sur la prise OBD. Chaque distance de la trame baisse de [metres] ;
 * ce qui est passé tombe ; un virage passé laisse la place au « puis … » quand le téléphone en a donné la flèche
 * (aucune n'est devinée) ; la phrase à dire est retirée (jamais redite). Pur.
 */
object TrameVieillie {
    fun avance(t: TrameGuidage, metres: Double): TrameGuidage {
        val d = metres.coerceAtLeast(0.0).roundToInt()
        if (d == 0) return t.copy(dire = null)
        val virage = t.virage?.let { v ->
            val reste = v.m - d
            val apres = v.puisM?.let { reste + it }
            if (reste < 0 && apres != null && !v.puisPicto.isNullOrBlank() && !v.puis.isNullOrBlank()) {
                v.copy(picto = v.puisPicto!!, m = apres.coerceAtLeast(0), texte = texte(v.puis!!), puis = null, puisM = null, puisPicto = null,
                    rue = null, direction = null, numeros = emptyList(), sortie = null, voies = null, voiesM = null, rang = null, angle = null)
            } else v.copy(m = reste.coerceAtLeast(0), voiesM = v.voiesM?.let { (it - d).coerceAtLeast(0) })
        }
        val reste = t.reste?.let { r ->
            val m = (r.m - d).coerceAtLeast(0)
            r.copy(m = m, s = if (r.m > 0) (r.s.toLong() * m / r.m).toInt() else 0)
        }
        return t.copy(
            virage = virage,
            reste = reste,
            radar = t.radar?.let { r -> (r.m - d).takeIf { it >= 0 }?.let { r.copy(m = it) } },
            jonction = t.jonction?.let { j -> (j.m - d).takeIf { it >= TrameGuidageWire.MIN_JONCTION_M }?.let { j.copy(m = it) } },
            devant = t.devant.mapNotNull { p -> (p.m - d).takeIf { it + (p.long ?: 0) >= 0 }?.let { p.copy(m = it) } },
            dire = null,
        )
    }

    /**
     * La voiture a dépassé de plus de [MARGE_M] le dernier virage que la trame connaît (le virage, ou son « puis » quand
     * sa flèche est donnée) : au-delà, la route n'est plus connue.
     */
    fun depassee(t: TrameGuidage, metres: Double): Boolean {
        val v = t.virage ?: return false
        val connu = v.m + (v.puisM?.takeIf { !v.puisPicto.isNullOrBlank() && !v.puis.isNullOrBlank() } ?: 0)
        return metres > connu + MARGE_M
    }

    const val MARGE_M = 50

    /** « puis tournez à gauche » → « Tournez à gauche ». */
    private fun texte(puis: String): String {
        val s = puis.removePrefix("puis ").trim()
        return s.replaceFirstChar { it.uppercase() }
    }
}
