package work.igor.voiture.guidage

import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.SensVoie
import work.igor.commun.guidage.VirageTrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tan

/*
 * Les plans des virages « voiture calme » (croquis 206, géométrie du croquis 202) : le carrefour vu du ciel (x vers la
 * droite, z devant, de -5 à 5). On ne dessine que ce que le téléphone a dit : les rues certaines, et en amorce celles qui
 * existent forcément mais dont la direction est approchée (les sorties d'un rond-point avant la nôtre). Une manœuvre que
 * la trame ne décrit pas assez ne donne aucun plan : la flèche de la colonne suffit. [RouteCalme] les prépare.
 */

/** Une rue du plan : son axe et sa largeur. */
data class Rue(val axe: List<Pt>, val largeur: Double)

/** Le plan d'un virage, avant préparation. [nez] : le point du plan où la distance annoncée vaut 0 m (le croisement, l'entrée de l'anneau, le nez de la sortie, la barrière). */
data class PlanVirage(
    val rues: List<Rue>, val trace: List<Pt>, val axes: List<List<Pt>> = emptyList(), val lignes: List<List<Pt>> = emptyList(),
    val amorces: List<Rue> = emptyList(), val ilot: Ilot? = null, val esplanades: List<List<Pt>> = emptyList(),
    val nez: Pt = Pt(0.0, 0.0),
)

object PlansVirage {
    /** Une voie. */
    const val V = 0.78

    private fun p(x: Double, y: Double) = Pt(x, y)
    private fun nb(a: Double, b: Double, n: Int) = (0..n).map { a + (b - a) * it / n }
    private fun rad(d: Double) = d * PI / 180
    internal fun arc(cx: Double, cy: Double, r: Double, a: Double, b: Double, n: Int = 24) = nb(a, b, n).map { p(cx + r * cos(it), cy + r * sin(it)) }
    private fun seg(a: Pt, b: Pt, n: Int = 14) = nb(0.0, 1.0, n).map { p(a.x + (b.x - a.x) * it, a.z + (b.z - a.z) * it) }
    private fun seg(x0: Double, y0: Double, x1: Double, y1: Double, n: Int = 14) = seg(p(x0, y0), p(x1, y1), n)
    private fun bez(a: Pt, c: Pt, b: Pt, n: Int = 18) = nb(0.0, 1.0, n).map { t ->
        fun f(i: (Pt) -> Double) = (1 - t).pow(2) * i(a) + 2 * t * (1 - t) * i(c) + t * t * i(b)
        p(f { it.x }, f { it.z })
    }
    private fun cub(a: Pt, c: Pt, d: Pt, b: Pt, n: Int = 22) = nb(0.0, 1.0, n).map { t ->
        fun f(i: (Pt) -> Double) = (1 - t).pow(3) * i(a) + 3 * t * (1 - t).pow(2) * i(c) + 3 * t * t * (1 - t) * i(d) + t.pow(3) * i(b)
        p(f { it.x }, f { it.z })
    }
    private fun dir(a: Double) = p(sin(rad(a)), cos(rad(a)))
    private fun dro(a: Double) = p(cos(rad(a)), -sin(rad(a)))
    private fun plus(q: Pt, d: Pt, k: Double) = p(q.x + d.x * k, q.z + d.z * k)
    private fun joint(vararg l: List<Pt>): List<Pt> {
        val t = l.asList().flatten()
        return t.filterIndexed { i, q -> i == 0 || hypot(q.x - t[i - 1].x, q.z - t[i - 1].z) > 1e-3 }
    }
    private fun decale(l: List<Pt>, o: Double) = l.mapIndexed { i, q ->
        val a = l[max(0, i - 1)]; val b = l[min(l.size - 1, i + 1)]; val n = hypot(b.x - a.x, b.z - a.z).let { if (it == 0.0) 1.0 else it }
        p(q.x + (b.z - a.z) / n * o, q.z - (b.x - a.x) / n * o)
    }

    /** Un virage d'angle [a] ; [y0] : le centre du carrefour, [k] : la longueur de l'arrondi. */
    private fun coude(a: Double, y0: Double, k: Double): List<Pt> {
        val d = dir(a); val c = p(0.0, y0)
        return joint(seg(0.0, -5.6, 0.0, c.z - k), bez(p(0.0, c.z - k), c, plus(c, d, k)), seg(plus(c, d, k), plus(c, d, 13.0)))
    }

    fun virage(a: Double): PlanVirage {
        val f = abs(a) > 110; val l = coude(a, if (f) 2.3 else 0.7, if (f) 2.3 else 1.3)
        return PlanVirage(listOf(Rue(l, 2 * V)), decale(l, V / 2), axes = listOf(l), nez = p(0.0, if (f) 2.3 else 0.7))
    }

    fun demiTour() = PlanVirage(
        listOf(Rue(seg(1.1, -5.6, 1.1, 5.6), 1.5), Rue(seg(-1.1, -5.6, -1.1, 5.6), 1.5), Rue(seg(-1.1, 0.9, 1.1, 0.9), 1.3)),
        joint(seg(0.75, -5.6, 0.75, 0.3), arc(0.0, 0.5, 0.75, 0.0, PI), seg(-0.75, 0.3, -0.75, -5.6)),
        nez = p(0.75, 0.5),
    )

    /**
     * Un carrefour à voies : [sens], les directions des flèches de chaque voie (0 devant, ±90, ±40) ; [i] : la voie à prendre ;
     * [a] : le cap de la rue que l'on prend. Les rues dessinées sont celles que les flèches annoncent.
     */
    fun voies(sens: List<List<Double>>, i: Int, a: Double): PlanVirage {
        val n = sens.size; val x = (i - (n - 1) / 2.0) * V; val y0 = 1.5
        val rues = sens.flatten().distinct().map { b ->
            if (b == 0.0) Rue(seg(0.0, y0, 0.0, 6.0), max(1, sens.count { 0.0 in it }) * V + 0.3) else Rue(seg(p(0.0, y0), plus(p(0.0, y0), dir(b), 9.0)), 2 * V)
        }
        val trace = if (a == 0.0) seg(x, -5.6, x, 6.0) else {
            val d = dir(a); val q = plus(p(0.0, y0), dro(a), V / 2); val c = plus(q, d, (x - q.x) / d.x)
            joint(seg(x, -5.6, x, c.z - 0.9), bez(p(x, c.z - 0.9), c, plus(c, d, 0.9)), seg(plus(c, d, 0.9), plus(c, d, 11.0)))
        }
        return PlanVirage(listOf(Rue(seg(0.0, -5.6, 0.0, y0 + V), n * V)) + rues, trace, lignes = (1 until n).map { k -> seg((k - n / 2.0) * V, -5.6, (k - n / 2.0) * V, 0.4) }, nez = p(x, y0))
    }

    /** Une fourche ordinaire ; [c] : 1 à droite, -1 à gauche. */
    fun fourche(c: Double): PlanVirage {
        fun b(s: Double) = joint(seg(0.0, -5.6, 0.0, -1.4), cub(p(0.0, -1.4), p(0.0, 0.4), p(s * 1.2, 1.4), p(s * 2.2, 2.7)), seg(s * 2.2, 2.7, s * 4.8, 6.1))
        val dz = c * 0.24
        val t = joint(seg(V / 2, -5.6, V / 2, -1.4), cub(p(V / 2, -1.4), p(V / 2, 0.2), p(c * 1.2 + 0.3, 1.2), p(c * 2.2 + 0.32, 2.7 - dz)), seg(c * 2.2 + 0.32, 2.7 - dz, c * 4.8 + 0.32, 6.1 - dz))
        return PlanVirage(listOf(Rue(b(-c), 2 * V), Rue(b(c), 2 * V)), t, axes = listOf(b(-c), b(c)), nez = p(c * 0.9, 1.0))
    }

    /** Un rond-point : [a], le cap de la sortie ; [n], son rang. Les n - 1 sorties d'avant existent forcément : en amorce. */
    fun rondPoint(a: Double, n: Int): PlanVirage {
        val c = p(0.0, 0.5); val r = 1.75; val fin = rad(90 - a).let { if (it <= rad(-88.0)) it + 2 * PI else it }
        val th0 = -PI / 2; val pas = (fin - th0) / n; val d = dir(a); val q = dro(a); val tour = abs(a) >= 178
        fun pt(t: Double, r2: Double = r + 0.05) = p(c.x + r2 * cos(t), c.z + r2 * sin(t))
        val f = fin - 0.55; val e = pt(f); val tg = p(-sin(f), cos(f)); val s = plus(plus(c, d, r + 1.45), q, 0.33); val t1 = th0 + 0.5; val i0 = pt(t1); val ti = p(-sin(t1), cos(t1))
        return PlanVirage(
            rues = listOf(Rue(seg(0.0, -5.6, 0.0, c.z - r), 1.45), Rue(arc(c.x, c.z, r, 0.0, 2 * PI, 64), 1.15)) + (if (tour) emptyList() else listOf(Rue(seg(plus(c, d, r), plus(c, d, 10.0)), 1.45))),
            trace = joint(seg(0.33, -5.6, 0.33, -2.5), cub(p(0.33, -2.5), p(0.33, -1.9), plus(i0, ti, -0.55), i0, 14), arc(c.x, c.z, r + 0.05, t1, f, 40), cub(e, plus(e, tg, 0.6), plus(s, d, -0.7), s, 14), seg(s, plus(s, d, 9.0))),
            axes = listOf(seg(0.0, -5.6, 0.0, -2.2)) + (if (tour) emptyList() else listOf(seg(plus(c, d, 2.9), plus(c, d, 9.0)))),
            amorces = (1 until n).map { th0 + pas * it }.map { t -> Rue(seg(pt(t, r + 0.3), pt(t, r + 2.1)), 1.05) },
            ilot = Ilot(c, 1.17),
            nez = p(0.33, c.z - r),
        )
    }

    /** Une sortie de voie rapide : [n] voies continuent, [m] sortent, du côté [c] ; [suite] : la bretelle se partage ensuite (-1 à gauche, 1 à droite). */
    fun sortie(n: Int = 2, m: Int = 1, c: Double = 1.0, suite: Int = 0): PlanVirage {
        val l = n * V; val x0 = -c * (m * V + (if (suite != 0) 0.9 else 0.5)); val xb = x0 + c * (l / 2 + m * V / 2); val w = m * V + 0.12
        val r = joint(seg(xb, -5.6, xb, -2.2), cub(p(xb, -2.2), p(xb, -0.2), p(xb + c * 0.7, 0.9), p(xb + c * 1.7, 1.8))); val f = r.last(); val dr = p(c * 0.74, 0.67)
        fun u(k: Double) = plus(f, dr, k)
        val br = if (suite != 0) listOf(
            joint(seg(f, u(0.5), 4), cub(u(0.5), u(1.3), p(f.x + c * 1.15, f.z + 2), p(f.x + c * 1.2, 6.0))),
            joint(seg(f, u(0.5), 4), cub(u(0.5), u(1.4), p(f.x + c * 2.2, f.z + 1.05), p(f.x + c * 7, f.z + 1.2))),
        ) else listOf(cub(f, u(1.0), p(f.x + c * 2, f.z + 1.6), p(f.x + c * 6, f.z + 3.2)))
        val pris = if (suite != 0) br[if (suite * c < 0) 0 else 1] else br[0]
        return PlanVirage(
            listOf(Rue(seg(x0, -5.6, x0, 6.0), l + 0.12), Rue(r, w)) + br.map { Rue(it, if (suite != 0) V + 0.1 else w) }, joint(r, pris),
            lignes = (1..n).map { k -> (x0 + c * (k * V - l / 2)).let { x -> seg(x, -5.6, x, if (k == n) -2.3 else 6.0) } } + (if (m > 1) listOf(r) else emptyList()),
            nez = p(xb + c * 0.7, 0.9),
        )
    }

    /** Une bifurcation d'autoroute à [n] voies, vers le côté [c]. */
    fun bifurcation(n: Int = 4, c: Double = 1.0): PlanVirage {
        val w = n * V / 2
        fun b(s: Double, o: Double = 0.0): List<Pt> { val x = s * w / 2 + o; return joint(seg(x, -5.6, x, -1.6), cub(p(x, -1.6), p(x, 0.4), p(x + s * 0.7, 1.7), p(x + s * 1.7, 3.0)), seg(x + s * 1.7, 3.0, x + s * 4.2, 6.2)) }
        val lignes = (1 until n).filter { it * 2 != n }.map { k -> val o = (k - n / 2.0) * V; b(sign(o), o - sign(o) * w / 2) } + listOf(seg(0.0, -5.6, 0.0, -1.4))
        return PlanVirage(listOf(Rue(b(-1.0), w + 0.1), Rue(b(1.0), w + 0.1)), b(c), lignes = lignes, nez = p(c * (w / 2 + 0.7), 1.7))
    }

    /** L'entrée sur une voie rapide de [n] voies, par la droite. */
    fun insertion(n: Int = 2): PlanVirage {
        val x0 = -0.9; val l = n * V; val x1 = x0 + l / 2 - V / 2; val xe = x0 + l / 2 + V / 2 + 0.06
        val avant = cub(p(4.2, -5.8), p(3.2, -4.0), p(xe + 0.5, -3.0), p(xe, -1.6)); val r = joint(avant, seg(xe, -1.6, xe, 0.6))
        return PlanVirage(
            listOf(Rue(seg(x0, -5.6, x0, 6.0), l + 0.12), Rue(joint(r, cub(p(xe, 0.6), p(xe, 2.4), p(x1, 2.6), p(x1, 4.6))), V + 0.1)),
            joint(avant, cub(p(xe, -1.6), p(xe, 0.4), p(x1, 1.0), p(x1, 3.4)), seg(x1, 3.4, x1, 6.0)),
            lignes = (1 until n).map { k -> (x0 + k * V - l / 2).let { x -> seg(x, -5.6, x, 6.0) } },
            nez = p(xe, -0.6),
        )
    }

    /** Une gare de péage : la route s'élargit, puis se resserre (le nombre de cabines, inconnu, n'est pas dessiné). */
    fun peage() = PlanVirage(
        listOf(Rue(seg(0.0, -5.6, 0.0, -2.6), 2 * V), Rue(seg(0.0, -1.6, 0.0, 2.6), 6.6), Rue(seg(0.0, 3.4, 0.0, 6.0), 2 * V)),
        joint(seg(0.4, -5.6, 0.4, -3.2), cub(p(0.4, -3.2), p(0.4, -2.0), p(1.32, -2.0), p(1.32, -0.6)), seg(1.32, -0.6, 1.32, 1.4), cub(p(1.32, 1.4), p(1.32, 2.8), p(0.4, 2.8), p(0.4, 4.2)), seg(0.4, 4.2, 0.4, 6.0)),
        esplanades = listOf(listOf(p(-V, -3.4), p(V, -3.4), p(3.3, -1.6), p(-3.3, -1.6)), listOf(p(-3.3, 2.6), p(3.3, 2.6), p(V, 4.2), p(-V, 4.2))),
        nez = p(1.32, 0.0),
    )

    /** L'arrivée : la rue, et le trajet qui s'arrête devant le lieu. */
    fun arrivee() = PlanVirage(listOf(Rue(seg(0.0, -5.6, 0.0, 6.0), 2 * V)), seg(V / 2, -5.6, V / 2, 1.6), axes = listOf(seg(0.0, -5.6, 0.0, 6.0)), nez = p(V / 2, 1.6))

    /** Le plan de la jonction [j] ; null : la trame n'en dit pas assez. [virage] : la manœuvre du moment (elle dit s'il s'agit d'une vraie fourche). */
    fun de(j: JonctionTrame, virage: VirageTrame?): PlanVirage? {
        val c = when (j.cote) { "g" -> -1.0; "d" -> 1.0; else -> null }
        val n = j.voies; val sortantes = (j.voiesSortie ?: 1).coerceIn(1, 3)
        val angle = j.angle?.toDouble()?.takeIf { abs(it) in 1.0..180.0 }
        return when (j.modele) {
            // Le rang et l'angle, ou rien : une sortie posée au hasard serait fausse.
            "rond_point" -> j.sortie?.takeIf { it >= 1 && j.angle != null }?.let { rondPoint(j.angle!!.toDouble().coerceIn(-180.0, 180.0), it) }
            "demi_tour" -> demiTour()
            "sortie_droite", "sortie_gauche" -> n?.let { sortie((it - sortantes).coerceIn(1, 5), sortantes, if (j.modele == "sortie_gauche") -1.0 else 1.0) }
            "echangeur" -> if (n == null || c == null) null else sortie((n - sortantes).coerceIn(1, 5), sortantes, 1.0, c.toInt())
            "bifurcation" -> c?.let { bifurcation((n ?: 4).coerceIn(2, 6), it) }
            "insertion" -> insertion((n ?: 2).coerceIn(1, 4))
            "peage" -> peage()
            "preselection" -> preselection(JonctionModele.voies(j.codeVoies ?: virage?.voies), angle)
            "carrefour", "t" -> angle?.let(::virage)
            // Deux branches seulement quand le téléphone a dit « fourche » ; « légèrement à droite » : une seule rue connue.
            "patte_oie" -> if (c != null && virage != null && Pictos.normalise(virage.picto).startsWith("fourche")) fourche(c) else angle?.let(::virage)
            else -> null
        }
    }

    private fun preselection(voies: List<VoieFleche>, angle: Double?): PlanVirage? {
        val prises = voies.indices.filter { voies[it].conseillee }
        if (voies.size !in 2..6 || prises.isEmpty() || voies.any { it.sens.isEmpty() }) return angle?.let(::virage)
        val a = (if (voies[prises[0]].suivre == SensVoie.ToutDroit) 0.0 else angle) ?: return null
        if (abs(a) > 110) return virage(a)
        // Plusieurs voies conviennent : celle du côté où l'on tourne. La rue que l'on prend a son vrai angle, les autres celui de leur flèche.
        val i = if (a <= 0) prises.first() else prises.last()
        val sens = voies.map { v -> v.sens.mapNotNull(::degres).map { d -> if (a != 0.0 && sign(d) == sign(a)) a else d }.distinct() }
        return voies(sens, i, a)
    }

    /** Le sens d'une flèche de voie, comme au croquis 202 : devant, en biais (±40), à angle droit (±90) ; un demi-tour n'annonce aucune rue. */
    private fun degres(s: SensVoie): Double? = when (s) {
        SensVoie.ToutDroit -> 0.0
        SensVoie.LegerGauche -> -40.0
        SensVoie.LegerDroite -> 40.0
        SensVoie.Gauche, SensVoie.FortGauche -> -90.0
        SensVoie.Droite, SensVoie.FortDroite -> 90.0
        SensVoie.DemiTour -> null
    }
}
