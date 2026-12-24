package work.igor.voiture.guidage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Un virage prêt à dessiner (croquis 206, « voiture calme »), préparé UNE fois : les rues prolongées et rééchantillonnées,
 * le chemin et ses longueurs, d'où ([s0]) à où ([s1]) la voiture avance, et le cap de la vue, adouci par une cloche de
 * [SIG]. La voiture reste droite et fixe à l'écran ; seule la route avance et tourne, sans à-coup.
 */
class RouteCalme(plan: PlanVirage) {
    val rues: List<Rue> = plan.rues.map { Rue(dense(loin(it.axe)), it.largeur) } + plan.esplanades.map { c ->
        Rue(dense(listOf(Pt((c[0].x + c[1].x) / 2, c[0].z), Pt((c[2].x + c[3].x) / 2, c[2].z))), 5.0)
    }
    val amorces: List<Rue> = plan.amorces.map { it.copy(axe = it.axe.take(9)) }
    val tirets: List<List<Pt>> = (plan.axes + plan.lignes).map { dense(loin(it)) }
    val ilot: List<Pt>? = plan.ilot?.let { PlansVirage.arc(it.centre.x, it.centre.z, it.rayon, 0.0, 2 * PI, 48) }
    val trace: List<Pt> = dense(loin(plan.trace))
    /** Les longueurs cumulées du chemin. */
    val longueurs = DoubleArray(trace.size)
    val s0: Double
    val s1: Double
    /** Où est la voiture sur le chemin quand la distance annoncée vaut 0 m. */
    val sNez: Double
    val fin: Double get() = longueurs[longueurs.size - 1]
    private val doux: DoubleArray

    init {
        val debut = plan.trace.first(); var i0 = 0
        for (i in 1 until trace.size) {
            longueurs[i] = longueurs[i - 1] + hypot(trace[i].x - trace[i - 1].x, trace[i].z - trace[i - 1].z)
            if (i0 == 0 && hypot(trace[i].x - debut.x, trace[i].z - debut.z) < 0.2) i0 = i
        }
        s0 = longueurs[i0]
        var k = i0 + 1
        while (k < trace.size - 1 && !(k > i0 + 8 && max(abs(trace[k].x), abs(trace[k].z)) > 4.7)) k++
        s1 = longueurs[k]
        // Le premier passage au plus près du nez : un demi-tour ou un anneau repasse à côté plus loin.
        val q = plan.nez; fun d(i: Int) = hypot(trace[i].x - q.x, trace[i].z - q.z)
        val mini = (i0..k).minOf(::d); sNez = longueurs[(i0..k).first { d(it) <= mini + 0.05 && (it == k || d(it) <= d(it + 1)) }]
        // Le cap de la route, déroulé (jamais de saut d'un tour), puis adouci.
        val n = ceil(fin / PAS).toInt(); val brut = DoubleArray(n + 1); var d = 0.0
        for (i in 0..n) {
            val a = ou(max(0.0, i * PAS - 0.08)); val b = ou(min(fin, i * PAS + 0.08)); var c = atan2(b.x - a.x, b.z - a.z)
            if (i > 0) { while (c - d > PI) c -= 2 * PI; while (c - d < -PI) c += 2 * PI }
            d = c; brut[i] = c
        }
        val dem = ceil(3 * SIG / PAS).toInt(); val poids = DoubleArray(2 * dem + 1) { j -> val x = (j - dem) * PAS / SIG; exp(-x * x / 2) }; val somme = poids.sum()
        doux = DoubleArray(n + 1) { i -> var t = 0.0; for (j in poids.indices) t += poids[j] * brut[(i + j - dem).coerceIn(0, n)]; t / somme }
    }

    /** Le rang du premier point du chemin après [s]. */
    fun rang(s: Double): Int { var i = 1; while (i < longueurs.size - 1 && longueurs[i] < s) i++; return i }

    /** Le point du chemin à la longueur [s]. */
    fun ou(s: Double): Pt {
        val i = rang(s); val l = longueurs[i] - longueurs[i - 1]
        val t = ((s - longueurs[i - 1]) / (if (l == 0.0) 1.0 else l)).coerceIn(0.0, 1.0)
        return Pt(trace[i - 1].x + (trace[i].x - trace[i - 1].x) * t, trace[i - 1].z + (trace[i].z - trace[i - 1].z) * t)
    }

    /** Le cap de la vue à la longueur [s] (radians, 0 devant). */
    fun cap(s: Double): Double {
        val x = (s / PAS).coerceIn(0.0, doux.size - 1.001); val i = x.toInt()
        return doux[i] + (doux[i + 1] - doux[i]) * (x - i)
    }

    /** Où en est la voiture sur le chemin pour l'avancée [u] (0 à 1). */
    fun s(u: Double): Double = s0 + (s1 - s0) * u

    companion object {
        /** La demi-largeur de la cloche qui adoucit le cap, en unités du plan. */
        const val SIG = 0.75
        private const val PAS = 0.05

        /** Prolonge une rue qui sort du cadre : elle se fond au loin au lieu de s'arrêter net. */
        internal fun loin(l: List<Pt>): List<Pt> {
            fun dehors(q: Pt) = max(abs(q.x), abs(q.z)) > 5.3
            fun suite(q: Pt, r: Pt): List<Pt> { val n = hypot(q.x - r.x, q.z - r.z).let { if (it == 0.0) 1.0 else it }; return (1..24).map { k -> Pt(q.x + (q.x - r.x) / n * k * 0.6, q.z + (q.z - r.z) / n * k * 0.6) } }
            val a = l.first(); val b = l.last()
            if (dehors(a) && dehors(b) && hypot(a.x - b.x, a.z - b.z) < 0.01) return l
            return (if (dehors(a)) suite(a, l[1]).reversed() else emptyList()) + l + (if (dehors(b)) suite(b, l[l.size - 2]) else emptyList())
        }

        /** Un point tous les 0,3 au plus. */
        internal fun dense(l: List<Pt>): List<Pt> {
            val o = mutableListOf(l[0])
            for (i in 1 until l.size) {
                val a = l[i - 1]; val b = l[i]; val n = max(1, ceil(hypot(b.x - a.x, b.z - a.z) / 0.3).toInt())
                for (k in 1..n) o += Pt(a.x + (b.x - a.x) * k / n, a.z + (b.z - a.z) * k / n)
            }
            return o
        }
    }
}

/**
 * L'avancée de la voiture dans un virage. À 0 m, elle est AU virage, ni avant ni après (retour de route du 24 décembre
 * 2026 : elle l'avait fini à 0 m, et le commençait plus de cent mètres trop tôt). Près du virage, la route défile à la
 * vraie échelle ([parMetre]) ; de loin, plus doucement, depuis le bas du dessin à la distance [depuis] ou plus loin. Une
 * fois passé, la distance est négative et la voiture finit son virage, à la même échelle. Elle ne recule JAMAIS, même si
 * une position arrive en retard ou un peu plus loin que la précédente.
 */
class AvanceeCalme(private val route: RouteCalme, depuis: Double, private val parMetre: Double = PAR_METRE) {
    private val avant = route.sNez - route.s0
    // Pas moins de chemin réel que de chemin dessiné : sinon la route irait plus vite que la voiture.
    private val depuis = max(depuis, avant / parMetre)
    private val lent = min(LOIN * avant / this.depuis, parMetre)
    private val fondu = (avant - lent * this.depuis) / (parMetre - lent)

    /** La part du chemin déjà faite, de 0 (le bas du dessin) à 1 (la sortie du dessin). */
    var u = 0.0; private set

    fun vise(metres: Double): Double {
        if (!metres.isNaN()) u = max(u, ((place(metres) - route.s0) / (route.s1 - route.s0)).coerceIn(0.0, 1.0))
        return u
    }

    /** Où est la voiture sur le chemin, à [metres] du virage. */
    private fun place(metres: Double): Double {
        if (metres <= 0) return route.sNez - metres * parMetre
        if (metres >= depuis) return route.s0
        return route.sNez - lent * metres - (avant - lent * depuis) * (1 - exp(-metres / fondu)) / (1 - exp(-depuis / fondu))
    }

    companion object {
        /** L'échelle du plan : une voie de 3,5 m y fait 0,78 ; un peu moins serré, pour que l'arrondi reste lisible. */
        const val PAR_METRE = 0.11
        /** Sur une voie rapide, on roule trois fois plus vite et la bretelle est bien plus longue. */
        const val PAR_METRE_RAPIDE = 0.045
        /** La part du chemin dessiné parcourue à allure lente, de loin. */
        private const val LOIN = 0.5

        private val RAPIDES = setOf("sortie_droite", "sortie_gauche", "echangeur", "bifurcation", "insertion", "peage")
        fun parMetre(modele: String): Double = if (modele in RAPIDES) PAR_METRE_RAPIDE else PAR_METRE

        /** Les distances du croquis 206 : la voiture entre dans le dessin à cette distance, selon la manœuvre. */
        fun depuis(modele: String): Double = when (modele) {
            in RAPIDES -> 700.0
            "rond_point" -> 420.0
            "arrivee" -> 300.0
            // Un virage (à droite 430, à gauche 380 dans le croquis), une fourche, un demi-tour.
            else -> 400.0
        }
    }
}
