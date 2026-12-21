package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.VirageTrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/*
 * La vue de jonction (junction-view.js de l'original) sans le dessin : la route vue depuis la voiture, donnée en
 * géométrie prête à tracer. Deux étages :
 *   - le MODÈLE (ModeleJonction) : chaussées et tracé en mètres dans le plan de la route (x vers la droite, z devant) ;
 *   - le DESSIN (DessinJonction) : les mêmes, projetés par la caméra de l'original, en coordonnées normalisées
 *     (x et y de 0 à 1 du cadre, y vers le bas), pour un cadre de rapport largeur/hauteur donné.
 * Le thème de l'autoradio (« nuit ») n'a ni chevrons ni voiture : seuls le sol, les chaussées, les tirets, l'îlot,
 * les cabines de péage et le tracé (halo et ligne) sont à tracer. Les couleurs sont l'affaire de l'écran.
 */

/** Un point du plan de la route, en mètres. */
data class Pt(val x: Double, val z: Double)

/** Un point du cadre, de 0 à 1. */
data class Pt2(val x: Double, val y: Double)

/** Une chaussée : son axe, son nombre de voies, et ce qu'elle a de particulier. */
data class Chaussee(
    val axe: List<Pt>,
    val voies: Double,
    /** Pas dessinée (le tronc commun d'une bifurcation). */
    val fantome: Boolean = false,
    /** L'anneau d'un rond-point : pas de tirets. */
    val anneau: Boolean = false,
    /** Le passage dans le terre-plein d'un demi-tour : pas de tirets. */
    val passage: Boolean = false,
    /** L'esplanade d'un péage. */
    val esplanade: Boolean = false,
)

data class Ilot(val centre: Pt, val rayon: Double)
data class Cabines(val z: Double, val nombre: Int, val largeur: Double)

/** Un modèle de jonction : ses chaussées et le tracé à suivre. */
data class ModeleJonction(
    val autoroute: Boolean,
    val chaussees: List<Chaussee>,
    val trace: List<Pt>,
    val largeurTrace: Double,
    val ilot: Ilot? = null,
    val cabines: Cabines? = null,
    val camX: Double? = null,
    val camZ: Double? = null,
    /** Les bords (x, en mètres) des voies qui doivent toutes tenir dans le cadre : la caméra s'éloigne s'il le faut. */
    val cadre: Pair<Double, Double>? = null,
    /** Rond-point : un point de chaque sortie, dans l'ordre où la voiture les rencontre (plan de dessus : leurs numéros). */
    val sorties: List<Pt> = emptyList(),
    /** Rond-point : le rang de la sortie à prendre (1 : la première). */
    val rang: Int? = null,
)

/** Les réglages d'un modèle (ceux que l'original lisait dans `publish_junction`). */
data class ParamsJonction(
    val voies: Int? = null,
    val voiesSortie: Int? = null,
    /** « left » ou « right » (bifurcation, échangeur). */
    val cote: String? = null,
    val angle: Int? = null,
    val bras: List<Int> = emptyList(),
    val sortie: Int? = null,
    val branches: Int? = null,
    /** Présélection : le rang de la voie à prendre. */
    val voieAPrendre: Int? = null,
    /** Le nombre de voies du code des voies (présélection, sortie, échangeur, bifurcation : la chaussée en a autant). */
    val voiesCode: Int? = null,
)

/** Un polygone fermé du cadre. */
data class Polygone(val points: List<Pt2>)

/** Le dessin, dans l'ordre où il se trace : bords, chaussées, îlot, tirets, cabines, portique, halo, tracé. */
data class DessinJonction(
    val bords: List<Polygone>,
    val chaussees: List<Polygone>,
    val ilot: Polygone?,
    /** Les lignes de voies, en tirets (lignes ouvertes). */
    val tirets: List<List<Pt2>>,
    val cabines: List<Polygone>,
    val portique: Polygone?,
    /** Le halo du tracé (flou), puis le tracé. */
    val halo: Polygone,
    val trace: Polygone,
    /** Plan de dessus d'un rond-point : où écrire le numéro de chaque sortie (1, 2, 3…) ; [rang] : celle à prendre. */
    val sorties: List<Pair<Pt2, Int>> = emptyList(),
    val rang: Int? = null,
)

/** Un panneau au-dessus de la route (autoroute) : numéro de sortie, écussons, lieux, flèche (-1, 0 tout droit, 1), allumé ou non. */
data class PanneauJonction(val sortie: String, val numeros: List<String>, val textes: List<String>, val fleche: Int, val actif: Boolean)

/** La vue de jonction entière : le modèle (nul si son nom est inconnu : rien n'est montré), les panneaux, la barre du bas. */
data class VueJonction(
    val nom: String,
    val modele: ModeleJonction?,
    val panneaux: List<PanneauJonction>,
    val voies: List<VoieFleche>,
    /** « 300 m ». */
    val distance: String,
    /** « sortie 12 · Pontoise », « 2e sortie », « restez à droite », ou vide. */
    val mot: String,
    /** La distance à la jonction (m, négative une fois dedans) : place la voiture sur le plan de dessus. */
    val metres: Double = 0.0,
) {
    /** La caméra : le plan vu de dessus (ronds-points, carrefours compliqués), sinon la perspective (croquis 88). */
    val dessus: Boolean get() = JonctionModele.planDessus(nom)
}

object JonctionModele {
    const val LARGEUR_VOIE = 3.5
    /** Où se tient la jonction, devant la voiture (m). */
    const val J = 46.0
    private const val LW = LARGEUR_VOIE

    val NOMS: List<String> = listOf("sortie_droite", "sortie_gauche", "bifurcation", "echangeur", "insertion", "fin_de_voie", "peage",
        "carrefour", "t", "patte_oie", "rond_point", "demi_tour", "preselection")

    /* ----- les outils ----- */
    private fun rad(d: Double) = d * PI / 180
    /** Un cap : 0 devant, 90 à droite. */
    private fun dir(b: Double) = Pt(sin(rad(b)), cos(rad(b)))
    private fun add(a: Pt, b: Pt, k: Double = 1.0) = Pt(a.x + b.x * k, a.z + b.z * k)
    private fun p(x: Double, z: Double) = Pt(x, z)

    internal fun bez(p0: Pt, p1: Pt, p2: Pt, n: Int): List<Pt> = (0..n).map { i ->
        val t = i.toDouble() / n; val u = 1 - t
        Pt(u * u * p0.x + 2 * u * t * p1.x + t * t * p2.x, u * u * p0.z + 2 * u * t * p1.z + t * t * p2.z)
    }

    internal fun dens(pts: List<Pt>, pas: Double): List<Pt> {
        val o = mutableListOf(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val n = max(1, ceil(hypot(b.x - a.x, b.z - a.z) / pas).toInt())
            for (k in 1..n) o += Pt(a.x + (b.x - a.x) * k / n, a.z + (b.z - a.z) * k / n)
        }
        return o
    }

    internal fun decale(pts: List<Pt>, d: Double): List<Pt> = pts.mapIndexed { i, q ->
        val a = pts[max(0, i - 1)]; val b = pts[minOf(pts.size - 1, i + 1)]
        val dx = b.x - a.x; val dz = b.z - a.z
        val l = hypot(dx, dz).takeIf { it != 0.0 } ?: 1.0
        Pt(q.x + dz / l * d, q.z - dx / l * d)
    }

    internal fun arc(c: Pt, r: Double, a0: Double, a1: Double, n: Int): List<Pt> = (0..n).map { i ->
        val a = a0 + (a1 - a0) * i / n
        Pt(c.x + r * cos(a), c.z + r * sin(a))
    }

    private fun bras(b: Double, longueur: Double, n: Double, depuis: Pt = Pt(0.0, J)) =
        Chaussee(dens(listOf(depuis, add(depuis, dir(b), longueur)), 4.0), n)

    private fun miroir(m: ModeleJonction): ModeleJonction {
        fun f(l: List<Pt>) = l.map { Pt(-it.x, it.z) }
        return m.copy(chaussees = m.chaussees.map { it.copy(axe = f(it.axe)) }, trace = f(m.trace), cadre = m.cadre?.let { (a, b) -> -b to -a })
    }

    /* ----- le catalogue ----- */

    /** Le modèle [nom] avec ses réglages ; nul pour un nom que le catalogue n'a pas. */
    fun modele(nom: String, o: ParamsJonction = ParamsJonction()): ModeleJonction? = when (nom) {
        "sortie_droite" -> sortieDroite(principales(o, 1), o.voiesSortie?.takeIf { it > 0 } ?: 1)
        "sortie_gauche" -> miroir(sortieDroite(principales(o, 1), o.voiesSortie?.takeIf { it > 0 } ?: 1))
        "bifurcation" -> bifurcation(o)
        "echangeur" -> echangeur(o)
        "insertion" -> insertion(o)
        "fin_de_voie" -> finDeVoie(o)
        "peage" -> peage(8, 2)
        "carrefour" -> carrefour(o.angle, o.bras)
        "t" -> carrefour(o.angle?.takeIf { it != 0 } ?: -90, listOf(90, -90))
        "patte_oie" -> patteOie(o)
        "rond_point" -> rondPoint(o)
        "demi_tour" -> demiTour()
        "preselection" -> preselection(o)
        else -> null
    }

    /**
     * Les voies de la route principale d'une sortie : celles du code des voies moins celles de la sortie (la voie de
     * sortie fait partie de la chaussée jusqu'au biseau) ; sans code, `voies` (3 par défaut).
     */
    private fun principales(o: ParamsJonction, sortie: Int): Int =
        o.voiesCode?.let { max(1, it - max(sortie, o.voiesSortie ?: 0)) } ?: (o.voies ?: 3)

    /**
     * La sortie à droite : [n] voies principales et [voiesSortie] voies de sortie EN PLUS, à droite, le long de la
     * chaussée jusqu'au biseau, puis la bretelle. Toutes les voies tiennent dans le cadre.
     */
    private fun sortieDroite(n: Int, voiesSortie: Int): ModeleJonction {
        val bord = n * LW / 2
        val xr = bord + voiesSortie * LW / 2
        val biseau = J - 34
        val br = dens(listOf(p(xr, -10.0), p(xr, biseau)), 5.0) + bez(p(xr, biseau), p(xr + 2, J - 4), p(xr + 34, J + 30), 24).drop(1) +
            dens(listOf(p(xr + 34, J + 30), p(xr + 110, J + 110)), 6.0)
        val total = n + voiesSortie
        // Les tirets de toutes les voies, celle de sortie comprise, jusqu'au biseau (une chaussée qui ne se peint pas).
        val ensemble = Chaussee(dens(listOf(p(voiesSortie * LW / 2, -10.0), p(voiesSortie * LW / 2, biseau)), 6.0), total.toDouble(), fantome = true)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, 260.0)), 6.0), n.toDouble()), Chaussee(br, voiesSortie.toDouble()), ensemble),
            br, LW * voiesSortie, camX = voiesSortie * LW / 2, cadre = -bord to bord + voiesSortie * LW)
    }

    private fun bifurcation(o: ParamsJonction): ModeleJonction {
        val n = (o.voiesCode ?: o.voies ?: 4).toDouble()
        fun br(sd: Double) = dens(listOf(p(sd * LW, -10.0), p(sd * LW, J - 20)), 5.0) + bez(p(sd * LW, J - 20), p(sd * LW, J + 6), p(sd * 20, J + 40), 20).drop(1) +
            dens(listOf(p(sd * 20, J + 40), p(sd * 52, J + 160)), 6.0).drop(1)
        val g = br(-1.0); val d = br(1.0)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, J - 20)), 6.0), n, fantome = true), Chaussee(g, n / 2), Chaussee(d, n / 2)),
            if (o.cote == "left") g else d, LW * n / 2, camX = 0.0, cadre = -n * LW / 2 to n * LW / 2)
    }

    private fun echangeur(o: ParamsJonction): ModeleJonction {
        val m = sortieDroite(principales(o, 2), 2)
        val b = m.chaussees[1].axe
        val coupe = b.indexOfFirst { it.z > J + 30 }
        val fin = b[coupe]
        val a = bez(fin, p(fin.x + 14, fin.z + 16), p(fin.x + 22, fin.z + 60), 18) + dens(listOf(p(fin.x + 22, fin.z + 60), p(fin.x + 30, fin.z + 140)), 6.0).drop(1)
        val bb = bez(fin, p(fin.x + 16, fin.z + 16), p(fin.x + 60, fin.z + 40), 16)
        val tronc = b.take(coupe + 1)
        val va = if (o.cote == "right") bb else a
        return m.copy(chaussees = listOf(m.chaussees[0], Chaussee(tronc, 2.0), Chaussee(a, 1.0), Chaussee(bb, 1.0), m.chaussees[2]), trace = tronc + va.drop(1), largeurTrace = LW)
    }

    private fun insertion(o: ParamsJonction): ModeleJonction {
        val n = o.voies ?: 3
        val xr = (n / 2.0 - 0.5) * LW; val xo = xr + LW + 3
        val rampe = dens(listOf(p(xo, -10.0), p(xo, J - 20)), 5.0) + bez(p(xo, J - 20), p(xo, J + 4), p(xr + LW, J + 18), 14)
        val joint = bez(p(xr + LW, J + 18), p(xr + LW * 0.6, J + 32), p(xr, J + 44), 12)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, 260.0)), 6.0), n.toDouble()),
            Chaussee(rampe + dens(listOf(p(xr + LW, J + 18), p(xr + LW, J + 50)), 5.0), 1.0)),
            rampe + joint.drop(1) + dens(listOf(p(xr, J + 44), p(xr, 220.0)), 6.0), LW, camX = xr)
    }

    private fun finDeVoie(o: ParamsJonction): ModeleJonction {
        val n = o.voies ?: 3
        val xr = (n / 2.0 - 0.5) * LW
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(-LW / 2, -10.0), p(-LW / 2, 260.0)), 6.0), n - 1.0), Chaussee(dens(listOf(p(xr, -10.0), p(xr, J + 10)), 6.0), 1.0)),
            dens(listOf(p(xr, -10.0), p(xr, J - 24)), 4.0) + bez(p(xr, J - 24), p(xr, J - 6), p(xr - LW, J + 14), 12) + dens(listOf(p(xr - LW, J + 14), p(xr - LW, 220.0)), 6.0), LW)
    }

    private fun peage(k: Int, voie: Int): ModeleJonction {
        val l = (voie - (k - 1) / 2.0) * LW
        val trace = dens(listOf(p(0.0, -10.0), p(0.0, J - 34)), 4.0) + bez(p(0.0, J - 34), p(0.0, J - 20), p(l, J - 8), 10) + dens(listOf(p(l, J - 8), p(l, J + 8)), 4.0) +
            bez(p(l, J + 8), p(l, J + 20), p(0.0, J + 32), 10) + dens(listOf(p(0.0, J + 32), p(0.0, 220.0)), 6.0)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, J - 30)), 6.0), 3.0),
            Chaussee(dens(listOf(p(0.0, J - 30), p(0.0, J + 20)), 4.0), k.toDouble(), esplanade = true), Chaussee(dens(listOf(p(0.0, J + 20), p(0.0, 260.0)), 6.0), 3.0)),
            trace, LW, cabines = Cabines(J, k, LW * k))
    }

    private fun carrefour(angle: Int?, brasLus: List<Int>): ModeleJonction {
        val vise = (angle?.takeIf { it != 0 } ?: 90).toDouble()
        val bras0 = (if (brasLus.isNotEmpty()) brasLus else listOf(0, 90, -90)).map { it.toDouble() }.filter { abs(abs(it) - 180) > 25 }.toMutableList()
        var a = vise
        // La sortie : le vrai bras le plus proche de l'angle du virage.
        if (brasLus.isNotEmpty()) bras0.toList().forEach { b -> if (abs(b - vise) < abs(a - vise) || (a == vise && a !in bras0)) a = b }
        // Sans les bras lus (le téléphone ne les envoie pas) : le virage prend la branche du carrefour la plus proche, à
        // 45° près ; sinon le tracé partait sur une cinquième route et coupait la transversale (retour du 20 décembre 2026).
        else bras0.minByOrNull { abs(it - vise) }?.takeIf { abs(it - vise) <= 45 }?.let { a = it }
        if (a !in bras0) bras0 += a
        val chaussees = (bras0 + 180.0).map { b -> bras(b, if (b == 180.0) J + 10 else 160.0, 2.0) }
        val d = dir(a)
        val sortie = add(add(Pt(0.0, J), d, 10.0), Pt(d.z * LW / 2, -d.x * LW / 2))
        val trace = dens(listOf(p(LW / 2, -10.0), p(LW / 2, J - 9)), 4.0) +
            bez(p(LW / 2, J - 9), p(LW / 2 + (if (a < 0) 0 else 1), J + (if (a < 0) 2.0 else -LW / 2)), sortie, 18) + dens(listOf(sortie, add(sortie, d, 140.0)), 6.0)
        return ModeleJonction(false, chaussees, trace, LW)
    }

    private fun patteOie(o: ParamsJonction): ModeleJonction {
        val a = (o.angle?.takeIf { it != 0 } ?: 30).toDouble()
        val d = dir(a); val cote = Pt(d.z * LW / 2, -d.x * LW / 2)
        val pres = add(add(Pt(0.0, J), d, 22.0), cote); val loin = add(add(Pt(0.0, J), d, 160.0), cote)
        return ModeleJonction(false, listOf(bras(180.0, J + 10, 2.0), bras(0.0, 160.0, 2.0), bras(a, 160.0, 2.0)),
            dens(listOf(p(LW / 2, -10.0), p(LW / 2, J - 6)), 4.0) + bez(p(LW / 2, J - 6), p(LW / 2, J + 6), pres, 14) + dens(listOf(pres, loin), 6.0), LW)
    }

    private fun rondPoint(o: ParamsJonction): ModeleJonction {
        val nb = o.branches?.takeIf { it > 0 } ?: 4
        var ex = max(1, o.sortie?.takeIf { it != 0 } ?: 2)
        val r = 14.0; val c = Pt(0.0, J + r)
        val chaussees = mutableListOf(Chaussee(arc(c, r, 0.0, PI * 2, 72), 2.0, anneau = true))
        var caps = listOf(180.0) + (1 until nb).map { 180.0 - it * 360.0 / nb }
        // Les vraies branches (lues sur la carte du téléphone), dans l'ordre où la voiture les rencontre en tournant.
        if (o.bras.isNotEmpty()) caps = listOf(180.0) + o.bras.map { it.toDouble() }.filter { abs(abs(it) - 180) > 20 }.sortedBy { ((180 - it) % 360 + 360) % 360 }
        if (ex >= caps.size) ex = caps.size - 1
        caps.forEach { b -> chaussees += bras(b, if (b == 180.0) J + 10 else 140.0, 2.0, add(c, dir(b), r)) }
        // En France : on tourne autour de l'îlot par la droite.
        val th0 = -PI / 2; val thx = th0 + rad(180 - caps[ex]) + 0.0001; val rr = r + LW * 0.5
        val b2 = caps[ex]; val d2 = dir(b2)
        val ep = add(c, d2, r + 4); val cote = Pt(d2.z * LW / 2, -d2.x * LW / 2)
        val ta = th0 + 0.5; val tb = thx - 0.5
        val s0 = Pt(c.x + rr * cos(ta), c.z + rr * sin(ta)); val e0 = Pt(c.x + rr * cos(tb), c.z + rr * sin(tb))
        val tE = Pt(-sin(tb), cos(tb)); val x1 = add(add(ep, cote), d2, 6.0)
        val trace = dens(listOf(p(LW / 2, -10.0), p(LW / 2, J - 9)), 4.0) + bez(p(LW / 2, J - 9), p(LW / 2, s0.z - 2), s0, 14).drop(1) + arc(c, rr, ta, tb, 48).drop(1) +
            bez(e0, add(e0, tE, 5.0), x1, 14).drop(1) + dens(listOf(x1, add(add(c, d2, r + 140), cote)), 6.0).drop(1)
        return ModeleJonction(false, chaussees, trace, LW, ilot = Ilot(c, r - LW), camX = 0.0, camZ = 24.0,
            sorties = caps.drop(1).map { add(c, dir(it), r + 12) }, rang = ex)
    }

    private fun demiTour(): ModeleJonction {
        val g = 5.0
        return ModeleJonction(false, listOf(Chaussee(dens(listOf(p(g / 2 + LW, -10.0), p(g / 2 + LW, 260.0)), 6.0), 2.0),
            Chaussee(dens(listOf(p(-g / 2 - LW, -10.0), p(-g / 2 - LW, 260.0)), 6.0), 2.0), Chaussee(dens(listOf(p(-g / 2, J), p(g / 2, J)), 1.0), 2.0, passage = true)),
            dens(listOf(p(g / 2 + LW / 2, -10.0), p(g / 2 + LW / 2, J - 4)), 4.0) + arc(Pt(0.0, J + 2), g / 2 + LW / 2, 0.0, PI, 24) +
                dens(listOf(p(-g / 2 - LW / 2, J - 4), p(-g / 2 - LW / 2, -10.0)), 4.0), LW)
    }

    /**
     * La présélection avant un carrefour : la chaussée a autant de voies que le code des voies ([ParamsJonction.voiesCode],
     * 3 sans code), plus une voie en face ; la voiture part de la sienne ([ParamsJonction.voieAPrendre], 0 la plus à
     * gauche) et tourne vers [ParamsJonction.angle]. Toutes les voies tiennent dans le cadre.
     */
    private fun preselection(o: ParamsJonction): ModeleJonction {
        val n = (o.voiesCode ?: 3).coerceIn(1, CodeVoies.MAX_VOIES)
        val va = (o.voieAPrendre ?: 0).coerceIn(0, n - 1)
        val m = carrefour(o.angle ?: -90, listOf(0, 90, -90))
        val a = (o.angle?.takeIf { it != 0 } ?: -90).toDouble().let { vise -> listOf(0.0, 90.0, -90.0).minByOrNull { abs(it - vise) }!! }
        val arret = J - 9
        // Nos voies de 0 à n × LW, celle d'en face de −LW à 0 ; la chaussée d'approche du carrefour est remplacée.
        val chaussees = m.chaussees.filterNot { it.axe.last().z < J - 1 }.toMutableList()
        chaussees += Chaussee(dens(listOf(p(n * LW / 2, -10.0), p(n * LW / 2, arret)), 4.0), n.toDouble())
        chaussees += Chaussee(dens(listOf(p(-LW / 2, -10.0), p(-LW / 2, J)), 4.0), 1.0)
        val x = (va + 0.5) * LW
        val d = dir(a)
        // La sortie, au-delà des voies d'approche quand on tourne à droite.
        val loin = if (a > 0) max(10.0, n * LW + 4) else 10.0
        val sortie = add(add(Pt(0.0, J), d, loin), Pt(d.z * LW / 2, -d.x * LW / 2))
        val coin = if (abs(a) < 30) Pt(x, J) else Pt(x, sortie.z)
        val trace = dens(listOf(p(x, -10.0), p(x, arret - 3)), 4.0) + bez(p(x, arret - 3), coin, sortie, 18).drop(1) + dens(listOf(sortie, add(sortie, d, 140.0)), 6.0).drop(1)
        return m.copy(chaussees = chaussees, trace = trace, camX = n * LW / 2 - LW / 2, cadre = -LW to n * LW)
    }

    /* ----- la projection ----- */

    /** Le dessin de [m] dans un cadre de rapport [aspect] (largeur / hauteur), avec la caméra de l'original. */
    fun dessin(m: ModeleJonction, aspect: Double): DessinJonction {
        val pitch = rad(if (m.autoroute) 32.0 else 42.0)
        val cy = if (m.autoroute) 0.3 else 0.22
        val sp = sin(pitch); val cp = cos(pitch)
        val camX = m.camX ?: (m.trace[0].x * 0.6)
        val camZ = m.camZ ?: (if (m.autoroute) 0.0 else 8.0)
        val hc = hauteurCamera(m, aspect)
        val zMin = (2 - hc * sp) / cp + camZ
        fun proj(q: Pt): Pt2 {
            val x = q.x - camX; val z = q.z - camZ
            val zc = hc * sp + z * cp; val yc = -hc * cp + z * sp
            return Pt2(0.5 + 0.55 * x / zc, cy - 0.55 * aspect * yc / zc)
        }
        return trace(m, zMin, ::proj)
    }

    /** Le dessin de [m] par une projection [proj], coupé devant la caméra à la profondeur [zMin]. */
    private fun trace(m: ModeleJonction, zMin: Double, proj: (Pt) -> Pt2): DessinJonction {
        fun coupe(poly: List<Pt>): List<Pt> {
            val out = mutableListOf<Pt>()
            for (i in poly.indices) {
                val a = poly[i]; val b = poly[(i + 1) % poly.size]
                val ia = a.z >= zMin; val ib = b.z >= zMin
                if (ia) out += a
                if (ia != ib) { val t = (zMin - a.z) / (b.z - a.z); out += Pt(a.x + (b.x - a.x) * t, zMin) }
            }
            return out
        }
        fun polygone(poly: List<Pt>): Polygone? = coupe(poly).takeIf { it.size >= 2 }?.let { c -> Polygone(c.map(proj)) }
        fun ruban(pts: List<Pt>, w: Double): Polygone? = polygone(decale(pts, -w / 2) + decale(pts, w / 2).reversed())
        fun lignes(pts: List<Pt>): List<List<Pt2>> {
            val o = mutableListOf<List<Pt2>>(); var cur = mutableListOf<Pt2>()
            pts.forEach { q -> if (q.z >= zMin) cur += proj(q) else if (cur.isNotEmpty()) { o += cur; cur = mutableListOf() } }
            if (cur.isNotEmpty()) o += cur
            return o.filter { it.size > 1 }
        }
        val visibles = m.chaussees.filter { !it.fantome }
        fun largeur(c: Chaussee) = c.voies * LW + if (m.autoroute && !c.esplanade) 1.2 else 0.4
        val tirets = mutableListOf<List<Pt2>>()
        m.chaussees.filter { !it.anneau && !it.passage }.forEach { c ->
            var j = 1
            while (j < c.voies) { tirets += lignes(decale(c.axe, (j - c.voies / 2) * LW)); j++ }
        }
        val cab = m.cabines
        val rw = m.largeurTrace * 0.86
        val vide = Polygone(emptyList())
        return DessinJonction(
            bords = visibles.mapNotNull { ruban(it.axe, largeur(it) + 0.5) },
            chaussees = visibles.mapNotNull { ruban(it.axe, largeur(it)) },
            ilot = m.ilot?.let { polygone(arc(it.centre, it.rayon, 0.0, PI * 2, 60)) },
            tirets = tirets,
            cabines = cab?.let { c -> (0..c.nombre).mapNotNull { k -> val bx = (k - c.nombre / 2.0) * LW; ruban(dens(listOf(p(bx, c.z - 2), p(bx, c.z + 2)), 1.0), 0.8) } }.orEmpty(),
            portique = cab?.let { c -> ruban(dens(listOf(p(-c.largeur / 2 - 1, c.z + 3), p(c.largeur / 2 + 1, c.z + 3)), 2.0), 1.2) },
            halo = ruban(m.trace, rw * 1.9) ?: vide,
            trace = ruban(m.trace, rw) ?: vide,
            sorties = m.sorties.mapIndexed { i, q -> proj(q) to i + 1 },
            rang = m.rang,
        )
    }

    /* ----- la seconde caméra : le plan vu de dessus (croquis 88) ----- */

    /** Les modèles vus de dessus sur l'autoradio : le rond-point et le carrefour compliqué (sous ses noms de carrefour). */
    val PLAN_DESSUS: Set<String> = setOf("rond_point", "carrefour", "patte_oie", "t")

    fun planDessus(nom: String): Boolean = nom in PLAN_DESSUS

    /** Le haut de la vue de dessus (part de la hauteur) ; le bas est [BAS_DE_VUE], au-dessus de la barre. */
    const val HAUT_DESSUS = 0.05

    /** Le cadre du plan de dessus : son centre (m) et son échelle ([k] : part de la hauteur du cadre par mètre). */
    data class CadreDessus(val cx: Double, val cz: Double, val k: Double)

    /** Le centre de la jonction : l'îlot du rond-point, ou le carrefour. */
    private fun centre(m: ModeleJonction): Pt = m.ilot?.centre ?: Pt(0.0, J)

    /**
     * Le cadre du plan de dessus : l'anneau (ou le carrefour), le tracé de 30 m avant à 30 m après, et les sorties,
     * tiennent avec leur marge, entre [HAUT_DESSUS] et [BAS_DE_VUE] (la barre du bas reste libre), quel que soit le gabarit.
     */
    fun cadreDessus(m: ModeleJonction, aspect: Double): CadreDessus {
        val c = centre(m)
        val anneau = m.ilot?.let { it.rayon + LW * 2 } ?: (LW * 2)
        val portee = anneau + 30
        val pts = m.trace.filter { hypot(it.x - c.x, it.z - c.z) <= portee } + m.sorties +
            listOf(Pt(c.x - anneau, c.z - anneau), Pt(c.x + anneau, c.z + anneau)) +
            // Un carrefour : chaque route sur 20 m, pour qu'il ne soit plus collé en haut, la route d'en face coupée
            // (retour du 20 décembre 2026).
            (if (m.ilot == null) m.chaussees.mapNotNull { ch -> ch.axe.lastOrNull { hypot(it.x - c.x, it.z - c.z) <= BRAS_DESSUS_M } } else emptyList())
        val x0 = pts.minOf { it.x } - LW; val x1 = pts.maxOf { it.x } + LW
        val z0 = pts.minOf { it.z } - LW; val z1 = pts.maxOf { it.z } + LW
        val k = minOf((BAS_DE_VUE - HAUT_DESSUS) / (z1 - z0), (1 - 2 * MARGE_DESSUS) * aspect / (x1 - x0))
        return CadreDessus((x0 + x1) / 2, (z0 + z1) / 2, k)
    }

    /** La longueur de chaque route d'un carrefour gardée dans le plan de dessus (m). */
    const val BRAS_DESSUS_M = 20.0

    /** La marge de chaque côté du plan de dessus (part de la largeur). */
    const val MARGE_DESSUS = 0.08

    /** Le point du cadre d'un point de la route, vu de dessus (le sens d'arrivée vers le haut, comme la carte du téléphone). */
    fun projetteDessus(c: CadreDessus, aspect: Double, q: Pt): Pt2 =
        Pt2(0.5 + (q.x - c.cx) * c.k / aspect, (HAUT_DESSUS + BAS_DE_VUE) / 2 - (q.z - c.cz) * c.k)

    /** Le dessin de [m] vu de dessus, dans un cadre de rapport [aspect] (rien n'est coupé : l'écran borne le dessin). */
    fun dessinDessus(m: ModeleJonction, aspect: Double): DessinJonction {
        val c = cadreDessus(m, aspect)
        return trace(m, Double.NEGATIVE_INFINITY) { projetteDessus(c, aspect, it) }
    }

    /**
     * La voiture sur le plan de dessus, à [metres] de la jonction (négatif : dedans), posée sur le tracé : son point
     * et son cap à l'écran (degrés, 0 vers le haut, 90 vers la droite). Le point de la jonction est l'entrée de l'anneau
     * (ou le carrefour).
     */
    fun voitureDessus(m: ModeleJonction, aspect: Double, metres: Double): Pair<Pt2, Double> {
        val c = cadreDessus(m, aspect)
        val t = m.trace
        val longueurs = DoubleArray(t.size)
        for (i in 1 until t.size) longueurs[i] = longueurs[i - 1] + hypot(t[i].x - t[i - 1].x, t[i].z - t[i - 1].z)
        val i0 = m.ilot?.let { il -> t.indexOfFirst { hypot(it.x - il.centre.x, it.z - il.centre.z) <= il.rayon + LW * 1.6 } }?.takeIf { it >= 0 }
            ?: t.indexOfFirst { it.z >= J - 9 }.takeIf { it >= 0 } ?: 0
        fun en(s: Double): Pair<Pt2, Double> {
            var i = 1
            while (i < t.size - 1 && longueurs[i] < s) i++
            val a = t[i - 1]; val b = t[i]
            val l = (longueurs[i] - longueurs[i - 1]).takeIf { it > 0 } ?: 1.0
            val f = ((s - longueurs[i - 1]) / l).coerceIn(0.0, 1.0)
            return projetteDessus(c, aspect, Pt(a.x + (b.x - a.x) * f, a.z + (b.z - a.z) * f)) to Math.toDegrees(kotlin.math.atan2(b.x - a.x, b.z - a.z))
        }
        var s = (longueurs[i0] - metres).coerceIn(0.0, longueurs.last())
        // Encore loin : la voiture attend au bas de la vue, sur l'approche, au-dessus de la barre (la distance y est écrite).
        while (s < longueurs[i0] && en(s).first.y > BAS_DE_VUE) s += 1.0
        return en(s)
    }

    /** Où le bas de la vue (au-dessus de la barre des voies) coupe la route : les voies doivent y tenir. */
    const val BAS_DE_VUE = 0.78
    /** La marge de chaque côté du cadre (part de sa largeur). */
    const val MARGE_CADRE = 0.04

    /** Le point du cadre d'un point de la route, pour une caméra à [hc] m de haut (la projection de [dessin]). */
    internal fun projette(m: ModeleJonction, aspect: Double, hc: Double, q: Pt): Pt2 {
        val pitch = rad(if (m.autoroute) 32.0 else 42.0)
        val cy = if (m.autoroute) 0.3 else 0.22
        val sp = sin(pitch); val cp = cos(pitch)
        val camX = m.camX ?: (m.trace[0].x * 0.6)
        val camZ = m.camZ ?: (if (m.autoroute) 0.0 else 8.0)
        val x = q.x - camX; val z = q.z - camZ
        val zc = hc * sp + z * cp; val yc = -hc * cp + z * sp
        return Pt2(0.5 + 0.55 * x / zc, cy - 0.55 * aspect * yc / zc)
    }

    /** La profondeur (m) où la route passe au bas de la vue ([BAS_DE_VUE]). */
    internal fun zBas(m: ModeleJonction, aspect: Double, hc: Double): Double {
        var z = -10.0
        while (z < 200 && projette(m, aspect, hc, Pt(0.0, z)).y > BAS_DE_VUE) z += 0.5
        return z
    }

    /**
     * La hauteur de la caméra : celle de l'original, ou plus haut (la vue s'éloigne) tant que les voies de
     * [ModeleJonction.cadre] ne tiennent pas, avec leur marge, au bas de la vue.
     */
    fun hauteurCamera(m: ModeleJonction, aspect: Double): Double {
        val base = if (m.autoroute) 34.0 else 40.0
        val (g, d) = m.cadre ?: return base
        var hc = base
        while (hc < base * 4) {
            val z = zBas(m, aspect, hc)
            val a = projette(m, aspect, hc, Pt(g, z)).x
            val b = projette(m, aspect, hc, Pt(d, z)).x
            if (a >= MARGE_CADRE && b <= 1 - MARGE_CADRE) return hc
            hc += 2
        }
        return hc
    }

    /* ----- la lecture de la trame ----- */

    /** Le code des voies (« l,s,s,sr*r ») : toutes les voies, toutes leurs flèches (`CodeVoies.lire`). */
    fun voies(code: String?): List<VoieFleche> = CodeVoies.lire(code)

    /**
     * La vue de la jonction [j] à [m] mètres (distance prolongée). La sortie, ses écussons, ses lieux, les voies et la
     * route qui continue viennent de la jonction (compléments du contrat) ; à défaut, du [virage] (trames d'avant).
     */
    fun vue(j: JonctionTrame, m: Double, virage: VirageTrame?): VueJonction {
        val gauche = j.cote == "g"
        val voies = voies(j.codeVoies ?: virage?.voies)
        val nom = j.modele
        val sortieOuEchangeur = nom.startsWith("sortie") || nom.startsWith("echangeur")
        val params = ParamsJonction(
            voies = j.voies, voiesSortie = j.voiesSortie,
            cote = if (nom.startsWith("sortie")) null else when (j.cote) { "g" -> "left"; "d" -> "right"; else -> null },
            angle = j.angle, bras = j.bras, sortie = j.sortie, branches = j.branches,
            voieAPrendre = if (nom == "preselection") voies.indexOfFirst { it.conseillee }.takeIf { it >= 0 } else null,
            voiesCode = voies.size.takeIf { it > 0 },
        ).let { if (nom == "preselection") it.copy(voies = null) else it }
        val lieux = (j.vers ?: virage?.direction).orEmpty().removePrefix("direction ").split(Regex(",\\s*|\\s*/\\s*")).filter { it.isNotEmpty() }.take(2)
        val villes = lieux.joinToString(" · ")
        val numero = (j.sortieNumero ?: virage?.sortie).orEmpty()
        val ecussons = j.numeros.ifEmpty { virage?.numeros.orEmpty() }
        var panneaux = emptyList<PanneauJonction>()
        if (sortieOuEchangeur || nom.startsWith("bifurcation")) {
            val sortie = PanneauJonction(if (nom == "bifurcation") "" else numero, ecussons.take(2), listOf(villes.ifEmpty { "sortie" }), if (gauche) -1 else 1, true)
            val suite = PanneauJonction("", j.route.take(2), listOf(j.ville ?: "toutes directions"), if (nom == "bifurcation") (if (gauche) 1 else -1) else 0, false)
            panneaux = if (gauche) listOf(sortie, suite) else listOf(suite, sortie)
        }
        val rang = j.sortie ?: 0
        val mot = when {
            sortieOuEchangeur && numero.isNotEmpty() -> "sortie $numero" + (lieux.firstOrNull()?.let { " · $it" } ?: "")
            nom == "rond_point" && rang > 0 -> "$rang${if (rang == 1) "re" else "e"} sortie"
            nom == "bifurcation" -> if (gauche) "restez à gauche" else "restez à droite"
            else -> ""
        }
        return VueJonction(nom, modele(nom, params), panneaux, voies, Mots.metres(max(0.0, m)), mot, m)
    }
}
