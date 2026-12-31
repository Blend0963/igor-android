package work.igor.commun.voiture

import work.igor.commun.explorer.GarePeage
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
class PartGuidee(
    private var destination: String?,
    private var peagesEur: Double? = null,
    gares: List<GarePeage> = emptyList(),
) {
    private var debut: Long? = null
    /** Les gares de péage de l'itinéraire (HERE) ; celles passées à moins de [GARE_M] comptent (scénario 12). */
    private var gares: List<GarePeage> = gares.take(GARES_MAX)
    private val passees = HashSet<Int>()
    /** La part d'avant, quand le trajet a été repris (« Reprendre le trajet ? », scénario 11). */
    private var avant: PartTelephone? = null

    /** La dernière position gardée. */
    val ici: PointGeo? get() = derniere?.first

    /** Le guidage donné en route (ou repris) : la destination, le prix de l'itinéraire, ses gares. */
    fun guide(destination: String?, peagesEur: Double?, gares: List<GarePeage>) {
        this.destination = destination
        this.peagesEur = peagesEur
        if (gares.isNotEmpty() || this.gares.isEmpty()) { this.gares = gares.take(GARES_MAX); passees.clear() }
    }

    /** Le trajet repris : la part déjà enregistrée en devient le début. */
    fun reprend(part: PartTelephone) { avant = part }
    private var derniere: Pair<PointGeo, Long>? = null
    private var distance = 0.0
    private var trace = ArrayList<PointGeo>()
    /** Les péages du chemin roulé (croquis 244), avec ou sans guidage. */
    val suivi = SuiviPeages()
    val depuis: Long? get() = avant?.debut ?: debut
    /** Tous les péages du trajet, celui d'avant la reprise compris. */
    val peages: List<Peage> get() = avant?.peages.orEmpty() + suivi.peages

    fun position(p: PointGeo, t: Long) {
        if (!p.lat.isFinite() || !p.lon.isFinite() || p.lat !in -90.0..90.0 || p.lon !in -180.0..180.0) return
        val d = derniere
        if (d == null) {
            debut = t; derniere = p to t; trace += p; suivi.position(p, 0.0, 0.0, t); passe(p, t)
            return
        }
        val s = (t - d.second) / 1000.0
        if (s <= 0) return
        val m = Geodesie.distance(d.first, p)
        if (m / s > VITESSE_MAX_MS || m < PAS_M) return
        distance += m
        derniere = p to t
        trace += p
        suivi.position(p, m / s, m, t)
        passe(p, t)
        // Un très long trajet : un point sur deux, le tracé reste borné en mémoire.
        if (trace.size > TRACE_MEMOIRE_MAX) trace = ArrayList(trace.filterIndexed { i, _ -> i % 2 == 0 || i == trace.lastIndex })
    }

    private fun passe(p: PointGeo, t: Long) {
        gares.forEachIndexed { i, g -> if (i !in passees && Geodesie.distance(g.position, p) <= GARE_M) { passees += i; suivi.gare(g, t) } }
    }

    /**
     * La part, ou null si le trajet est trop court pour le carnet ; [arrive] : la destination a été atteinte. Les
     * péages : avec les gares de HERE, la somme de celles réellement passées ; sans elles, le prix de l'itinéraire si
     * l'on est arrivé. Toujours « ≈ » (une estimation : le tarif vient du calculateur, pas du ticket).
     */
    fun termine(t: Long, arrive: Boolean): PartTelephone? {
        val a = avant
        val de = a?.debut ?: debut ?: return null
        val fin = maxOf(t, derniere?.second ?: t)
        val traceTout = (a?.trace.orEmpty()) + trace
        val distanceTout = (a?.distanceM ?: 0.0) + distance + (a?.trace?.lastOrNull()?.let { l -> trace.firstOrNull()?.let { Geodesie.distance(l, it) } } ?: 0.0)
        if (distanceTout < DISTANCE_MIN_M || fin - de < DUREE_MIN_MS || traceTout.size < 2) return null
        val connus = suivi.peages
        val ici = if (connus.isNotEmpty()) Peages.total(connus)
            else if (gares.isNotEmpty()) passees.sumOf { gares[it].eur }.takeIf { it > 0 }
            else peagesEur?.takeIf { arrive && it.isFinite() && it > 0 }
        val peages = listOfNotNull(a?.peagesEur, ici).takeIf { it.isNotEmpty() }?.sum()?.takeIf { it.isFinite() && it > 0 }
        return PartTelephone(
            PartTelephone.nouvelId(), de, fin, distanceTout, traceTout,
            arrivee = destination?.trim()?.takeIf { arrive && it.isNotEmpty() },
            peagesEur = peages, peagesEstime = peages?.let { this.peages.isEmpty() || this.peages.any { p -> !p.paye } },
            // Un total sans détail (une part d'avant, ou un itinéraire sans gares) reste un total.
            peages = this.peages.takeIf { peages == null || Math.abs(Peages.total(it) - peages) < 0.01 }.orEmpty(), peagesADemander = suivi.reste || a?.peagesADemander == true,
        )
    }

    companion object {
        /** Au-delà (≈ 250 km/h), c'est un relevé faux. */
        const val VITESSE_MAX_MS = 70.0
        const val PAS_M = 25.0
        const val DISTANCE_MIN_M = 500.0
        const val DUREE_MIN_MS = 60_000L
        /** Une gare est « passée » à moins de 150 m (croquis 147, scénario 12). */
        const val GARE_M = 150.0
        private const val GARES_MAX = 50
        private const val TRACE_MEMOIRE_MAX = 8_000
    }
}
