package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import kotlin.math.abs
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

    /** Les longueurs du calculateur ramenées à celles de la trace. */
    private val echelle: Double = if (itineraire.distanceM > 0 && total > 0) (total / itineraire.distanceM).takeIf { it in 0.8..1.25 } ?: 1.0 else 1.0

    val virages: List<Virage> = run {
        var avant = 0.0
        itineraire.etapes.mapNotNull { e ->
            val c = Manoeuvres.deTomTom(e)
            val p = e.position
            // Sur une route reprise deux fois : le passage que dit le calculateur, sinon le premier après la manœuvre d'avant.
            val a = if (p != null) passagesDe(p).let { l ->
                if (e.a > 0) l.minByOrNull { abs(it - e.a * echelle) } else l.firstOrNull { it >= avant - 1 } ?: l.lastOrNull()
            } ?: e.a else e.a
            if (p == null && e.a <= 0.0) null else Virage(a, c, p).also { avant = a }
        }.sortedBy { it.a }
    }

    fun aLong(s: SurLigne): Double = cumuls[s.segment - 1] + Geodesie.distance(trace[s.segment - 1], s.point)

    /**
     * Le point de la trace le plus proche de [p], d'abord près du dernier segment connu ([pres]) (navTick). Là où la
     * route est prise deux fois (un aller-retour), le passage du bon sens ([cap], en roulant), et le plus près d'où l'on
     * était ([depuis] mètres) : la position ne saute pas de l'aller au retour.
     */
    fun place(p: PointGeo, pres: Int = 1, cap: Double? = null, depuis: Double? = null): Place? {
        fun choisi(de: Int, jusqua: Int): SurLigne? {
            val l = Geodesie.passages(p, trace, de, jusqua, cap)
            return if (l.size < 2 || depuis == null) l.minByOrNull { it.distance } else l.minByOrNull { abs(aLong(it) - depuis) }
        }
        var s = choisi(max(1, pres - 10), min(trace.size, pres + 400))
        if (s == null || s.distance > 60) {
            val tout = choisi(1, trace.size)
            if (tout != null && (s == null || tout.distance < s.distance)) s = tout
        }
        s ?: return null
        return Place(aLong(s), s.distance, s.segment, s.point, s.cap)
    }

    /** Tous les endroits de la trace qui passent par [p] (deux sur une route reprise dans l'autre sens), en mètres croissants. */
    private fun passagesDe(p: PointGeo, pres: Double = Double.MAX_VALUE, tolerance: Double = Geodesie.PASSAGE_M): List<Double> =
        Geodesie.passages(p, trace, tolerance = tolerance, max = pres).map(::aLong)

    /**
     * Où un point (un radar, une station) tombe le long de la trace, en mètres, s'il est à moins de [pres] m ; sinon
     * null. Sur une route prise deux fois : le premier passage après [apres], sinon le dernier.
     */
    fun aLongDe(p: PointGeo, pres: Double = Double.MAX_VALUE, apres: Double = 0.0): Double? =
        passagesDe(p, pres).let { l -> l.firstOrNull { it > apres } ?: l.lastOrNull() }

    /**
     * Où tombent les étapes, dans l'ordre du trajet : jamais l'une avant la précédente. Une route prise deux fois : le
     * passage que disent les tronçons du calculateur (« legs »), sinon le premier après l'étape d'avant.
     */
    fun etapesALong(etapes: List<PointGeo>): List<Double> {
        val t = itineraire.troncons
        val somme = t.sumOf { it.metres }
        val dit = t.size == etapes.size + 1 && somme > 0
        var avant = 0.0
        var cumul = 0.0
        return etapes.mapIndexed { i, e ->
            val l = passagesDe(e, tolerance = ETAPE_M).filter { it >= avant - 1 }
            if (dit) cumul += t[i].metres * total / somme
            val a = if (l.isEmpty()) (if (dit) max(avant, cumul) else apresSeulement(e, avant)) else if (dit) l.minBy { abs(it - cumul) } else l.first()
            avant = a
            a
        }
    }

    /** Le point de la trace le plus proche de [p] passé [avant] mètres : une étape dont la route la plus proche est déjà derrière. */
    private fun apresSeulement(p: PointGeo, avant: Double): Double {
        val de = (1 until trace.size).firstOrNull { cumuls[it] > avant } ?: return total
        return max(avant, Geodesie.surLigne(p, trace, de)?.let(::aLong) ?: total)
    }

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

    private companion object {
        /** Une étape est souvent en retrait (un bâtiment, un parking) : les deux passages devant elle comptent, à 30 m près. */
        const val ETAPE_M = 30.0
    }

    /** Le morceau parcouru (pour le pâlir) et le morceau à venir, coupés à [a]. */
    fun parcouru(a: Double): List<PointGeo> = Geodesie.morceau(trace, cumuls, 0.0, a)
    fun aVenir(a: Double): List<PointGeo> = Geodesie.morceau(trace, cumuls, a, total)
}
