package work.igor.commun.voiture

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie

/**
 * La part du téléphone d'un trajet guidé en voiture (croquis 147, B) : le tracé, la distance, la destination si l'on
 * est arrivé, et les péages estimés de l'itinéraire. Elle part au carnet des trajets à la fin du guidage, où le site la
 * réunit à la part de l'autoradio (km, litres, note éco). Pas d'Android ici : nourrie de positions et de leurs heures.
 *
 * Un relevé faux (un saut à plus de [VITESSE_MAX_MS]) est ignoré ; les positions à moins de [PAS_M] de la dernière
 * gardée ne s'ajoutent pas (le tracé reste léger, la distance juste). Pas fait pour plusieurs fils.
 */
class PartGuidee(private val destination: String?, private val peagesEur: Double? = null) {
    private var debut: Long? = null
    private var derniere: Pair<PointGeo, Long>? = null
    private var distance = 0.0
    private var trace = ArrayList<PointGeo>()

    fun position(p: PointGeo, t: Long) {
        if (!p.lat.isFinite() || !p.lon.isFinite() || p.lat !in -90.0..90.0 || p.lon !in -180.0..180.0) return
        val d = derniere
        if (d == null) {
            debut = t; derniere = p to t; trace += p
            return
        }
        val s = (t - d.second) / 1000.0
        if (s <= 0) return
        val m = Geodesie.distance(d.first, p)
        if (m / s > VITESSE_MAX_MS || m < PAS_M) return
        distance += m
        derniere = p to t
        trace += p
        // Un très long trajet : un point sur deux, le tracé reste borné en mémoire.
        if (trace.size > TRACE_MEMOIRE_MAX) trace = ArrayList(trace.filterIndexed { i, _ -> i % 2 == 0 || i == trace.lastIndex })
    }

    /** La part, ou null si le trajet est trop court pour le carnet ; [arrive] : la destination a été atteinte. */
    fun termine(t: Long, arrive: Boolean): PartTelephone? {
        val de = debut ?: return null
        val fin = maxOf(t, derniere?.second ?: t)
        if (distance < DISTANCE_MIN_M || fin - de < DUREE_MIN_MS || trace.size < 2) return null
        val peages = peagesEur?.takeIf { arrive && it.isFinite() && it > 0 }
        return PartTelephone(
            PartTelephone.nouvelId(), de, fin, distance, trace.toList(),
            arrivee = destination?.trim()?.takeIf { arrive && it.isNotEmpty() },
            peagesEur = peages, peagesEstime = peages?.let { true },
        )
    }

    companion object {
        /** Au-delà (≈ 250 km/h), c'est un relevé faux. */
        const val VITESSE_MAX_MS = 70.0
        const val PAS_M = 25.0
        const val DISTANCE_MIN_M = 500.0
        const val DUREE_MIN_MS = 60_000L
        private const val TRACE_MEMOIRE_MAX = 8_000
    }
}
