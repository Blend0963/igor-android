package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.min

/** Une manœuvre placée sur l'itinéraire : [a] mètres depuis le départ. */
data class Virage(val a: Double, val consigne: Consigne, val position: PointGeo?)

/** Où l'on est sur l'itinéraire : [a] mètres parcourus, [ecart] la distance à la ligne, [segment] (fin du segment). */
data class Place(val a: Double, val ecart: Double, val segment: Int, val point: PointGeo, val cap: Double)

/**
 * Un itinéraire prêt à guider (useRoute du site) : les distances cumulées, les manœuvres placées par leur point
 * (gpsOnLine), et ce qui se lit à une distance donnée (limite, voies, ce qui reste, l'heure d'arrivée).
 */
class Parcours(val itineraire: Itineraire) {
    val trace: List<PointGeo> = itineraire.trace
    val cumuls: DoubleArray = Geodesie.cumuls(trace)
    val total: Double = cumuls.last()
    val duree: Double = itineraire.dureeS

    val virages: List<Virage> = itineraire.etapes.mapNotNull { e ->
        val c = Manoeuvres.deTomTom(e)
        val p = e.position
        val a = if (p != null) Geodesie.surLigne(p, trace)?.let { aLong(it) } ?: e.a else e.a
        if (p == null && e.a <= 0.0) null else Virage(a, c, p)
    }.sortedBy { it.a }

    fun aLong(s: SurLigne): Double = cumuls[s.segment - 1] + Geodesie.distance(trace[s.segment - 1], s.point)

    /** Le point de la trace le plus proche de [p], d'abord près du dernier segment connu ([pres]) (navTick). */
    fun place(p: PointGeo, pres: Int = 1): Place? {
        var s = Geodesie.surLigne(p, trace, max(1, pres - 10), min(trace.size, pres + 400))
        if (s == null || s.distance > 60) {
            val tout = Geodesie.surLigne(p, trace)
            if (tout != null && (s == null || tout.distance < s.distance)) s = tout
        }
        s ?: return null
        return Place(aLong(s), s.distance, s.segment, s.point, s.cap)
    }

    /** Où un point (une étape, un radar) tombe le long de la trace, en mètres, s'il est à moins de [pres] m ; sinon null. */
    fun aLongDe(p: PointGeo, pres: Double = Double.MAX_VALUE): Double? =
        Geodesie.surLigne(p, trace)?.takeIf { it.distance <= pres }?.let(::aLong)

    fun aIndice(i: Int): Double = cumuls[i.coerceIn(0, cumuls.size - 1)]

    /** La prochaine manœuvre, à plus de 8 m devant. */
    fun prochain(a: Double): Virage? = virages.firstOrNull { it.a > a + 8 }

    /** La rue où l'on roule : celle où menait la dernière manœuvre passée ; vide si elle n'a pas de nom. */
    fun rue(a: Double): String = virages.lastOrNull { it.a <= a + 8 }?.consigne?.route.orEmpty()

    fun suivant(v: Virage): Virage? = virages.getOrNull(virages.indexOf(v) + 1)

    /** « puis à gauche · 120 m » quand la manœuvre d'après suit de près (200 m) (thenText). */
    fun puis(v: Virage): String {
        val n = suivant(v) ?: return ""
        return if (n.a - v.a <= 200) "puis ${n.consigne.court.replaceFirstChar { it.lowercase() }} · ${Manoeuvres.metres(n.a - v.a)}" else ""
    }

    /** Le pictogramme de la manœuvre que [puis] annonce ; vide quand [puis] l'est. */
    fun puisPicto(v: Virage): String = if (puis(v).isEmpty()) "" else suivant(v)?.consigne?.picto.orEmpty()

    fun reste(a: Double): Double = max(0.0, total - a)

    /** Les secondes qui restent, à la part du chemin qui reste (comme la barre d'arrivée du site). */
    fun secondesRestantes(a: Double): Double = if (total > 0) duree * reste(a) / total else 0.0

    /** La limitation du tronçon où l'on est (route.limits). */
    fun limite(segment: Int): Int? = itineraire.limites.firstOrNull { segment - 1 >= it.debut && segment - 1 < it.fin }?.kmh

    /** La limitation à [a] mètres du départ (là où est un radar, pas là où l'on roule) ; null : l'itinéraire ne la dit pas. */
    fun limiteA(a: Double): Int? = itineraire.limites.firstOrNull { a >= aIndice(it.debut) && a < aIndice(it.fin) }?.kmh

    /** Les voies à prendre, montrées de 600 m avant leur tronçon (1 km au-dessus de 90 km/h) (routeExtras). */
    fun voies(a: Double, vitesse: Double): work.igor.commun.explorer.VoiesTroncon? {
        val portee = if (vitesse > 25) 1000.0 else 600.0
        return itineraire.voies.firstOrNull { l ->
            val debut = aIndice(l.debut); val fin = aIndice(l.fin)
            fin > a && debut - a < portee && l.voies.any { it.suivre.isNotEmpty() }
        }
    }

    /** Le morceau parcouru (pour le pâlir) et le morceau à venir, coupés à [a]. */
    fun parcouru(a: Double): List<PointGeo> = Geodesie.morceau(trace, cumuls, 0.0, a)
    fun aVenir(a: Double): List<PointGeo> = Geodesie.morceau(trace, cumuls, a, total)
}
