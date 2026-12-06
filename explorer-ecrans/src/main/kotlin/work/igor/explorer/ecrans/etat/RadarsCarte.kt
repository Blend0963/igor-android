package work.igor.explorer.ecrans.etat

import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.Radar
import work.igor.explorer.ecrans.carte.PointCarte

/** Un radar du parcours et où il tombe le long de la trace ([a], en mètres depuis le départ). */
data class RadarPlace(val radar: Radar, val a: Double)

/**
 * Les radars d'un itinéraire sur la carte (couche RADARS), pendant le choix et le guidage : tous ceux du parcours,
 * quelle que soit leur distance, le plus proche devant en premier et par-dessus les autres. Pur : Navigation le
 * dessine, les essais le vérifient.
 *
 * Deux sources : ceux que le site trouve le long du trajet (route_along, à 40 m de sa trace simplifiée : tous gardés)
 * et ceux d'autour de la voiture (car_cameras, 15 km) : gardés seulement s'ils sont sur la route ([PRES_M]).
 */
object RadarsCarte {
    /** Un radar d'autour est « sur la route » à cette distance de la trace (le site : 40 m pour route_along). */
    const val PRES_M = 40.0
    /** Un radar que l'on vient d'atteindre compte encore devant (la précision du GPS). */
    const val PASSE_M = 20.0
    /** Un plafond raisonnable (le site en rend 200 au plus le long d'un trajet) : ceux de devant d'abord. */
    const val MAX = 500

    /**
     * Les radars du parcours, chacun une fois (deux à moins de ~10 m sont le même : celui du trajet est gardé), placés
     * le long de la trace. Coûteux (chaque radar projeté sur toute la trace) : à refaire seulement quand le parcours
     * ou les listes changent.
     */
    fun places(p: Parcours, duTrajet: List<Radar>, autour: List<Radar>): List<RadarPlace> {
        val vus = HashSet<String>()
        val out = ArrayList<RadarPlace>()
        fun cle(r: Radar) = "%.4f,%.4f".format(java.util.Locale.ROOT, r.position.lat, r.position.lon)
        for (r in duTrajet) if (vus.add(cle(r))) p.aLongDe(r.position)?.let { out += RadarPlace(r, it) }
        for (r in autour) if (vus.add(cle(r))) p.aLongDe(r.position, PRES_M)?.let { out += RadarPlace(r, it) }
        return out
    }

    /**
     * Les points à poser quand on est à [a] m du départ : d'abord ceux de devant, du plus proche au plus loin, puis ceux
     * déjà passés, du dernier passé au premier ; [MAX] au plus. La priorité décroît dans cet ordre : le plus proche
     * devant est dessiné par-dessus ses voisins quand ils se touchent (vue large, radars rapprochés).
     */
    fun points(places: List<RadarPlace>, a: Double): List<PointCarte> {
        val (devant, passes) = places.partition { it.a >= a - PASSE_M }
        val ordre = (devant.sortedBy { it.a } + passes.sortedByDescending { it.a }).take(MAX)
        return ordre.mapIndexed { i, r ->
            PointCarte(r.radar.id, r.radar.position, PaletteExplorer.AMBRE, "cctv", priorite = (ordre.size - i).toDouble())
        }
    }
}
