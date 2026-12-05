package work.igor.voiture.guidage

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
)

object JonctionModele {
    const val LARGEUR_VOIE = 3.5
    /** Le sens d'une voie de demi-tour (lettre « u » du téléphone), à côté de -1 gauche, 0 tout droit, 1 droite. */
    const val DEMI_TOUR = 2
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
        return m.copy(chaussees = m.chaussees.map { it.copy(axe = f(it.axe)) }, trace = f(m.trace))
    }

    /* ----- le catalogue ----- */

    /** Le modèle [nom] avec ses réglages ; nul pour un nom que le catalogue n'a pas. */
    fun modele(nom: String, o: ParamsJonction = ParamsJonction()): ModeleJonction? = when (nom) {
        "sortie_droite" -> sortieDroite(o.voies ?: 3, o.voiesSortie?.takeIf { it > 0 } ?: 1)
        "sortie_gauche" -> miroir(sortieDroite(o.voies ?: 3, o.voiesSortie?.takeIf { it > 0 } ?: 1))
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

    private fun sortieDroite(n: Int, voiesSortie: Int): ModeleJonction {
        val xr = (n / 2.0 - 0.5) * LW
        val br = dens(listOf(p(xr, -10.0), p(xr, J - 34)), 5.0) + bez(p(xr, J - 34), p(xr + 2, J - 4), p(xr + 34, J + 30), 24).drop(1) +
            dens(listOf(p(xr + 34, J + 30), p(xr + 110, J + 110)), 6.0)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, 260.0)), 6.0), n.toDouble()), Chaussee(br, voiesSortie.toDouble())),
            br, LW * voiesSortie, camX = 0.0)
    }

    private fun bifurcation(o: ParamsJonction): ModeleJonction {
        val n = (o.voies ?: 4).toDouble()
        fun br(sd: Double) = dens(listOf(p(sd * LW, -10.0), p(sd * LW, J - 20)), 5.0) + bez(p(sd * LW, J - 20), p(sd * LW, J + 6), p(sd * 20, J + 40), 20).drop(1) +
            dens(listOf(p(sd * 20, J + 40), p(sd * 52, J + 160)), 6.0).drop(1)
        val g = br(-1.0); val d = br(1.0)
        return ModeleJonction(true, listOf(Chaussee(dens(listOf(p(0.0, -10.0), p(0.0, J - 20)), 6.0), n, fantome = true), Chaussee(g, n / 2), Chaussee(d, n / 2)),
            if (o.cote == "left") g else d, LW * n / 2, camX = 0.0)
    }

    private fun echangeur(o: ParamsJonction): ModeleJonction {
        val m = sortieDroite(o.voies ?: 3, 2)
        val b = m.chaussees[1].axe
        val coupe = b.indexOfFirst { it.z > J + 30 }
        val fin = b[coupe]
        val a = bez(fin, p(fin.x + 14, fin.z + 16), p(fin.x + 22, fin.z + 60), 18) + dens(listOf(p(fin.x + 22, fin.z + 60), p(fin.x + 30, fin.z + 140)), 6.0).drop(1)
        val bb = bez(fin, p(fin.x + 16, fin.z + 16), p(fin.x + 60, fin.z + 40), 16)
        val tronc = b.take(coupe + 1)
        val va = if (o.cote == "right") bb else a
        return m.copy(chaussees = listOf(m.chaussees[0], Chaussee(tronc, 2.0), Chaussee(a, 1.0), Chaussee(bb, 1.0)), trace = tronc + va.drop(1), largeurTrace = LW)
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
        return ModeleJonction(false, chaussees, trace, LW, ilot = Ilot(c, r - LW), camX = 0.0, camZ = 24.0)
    }

    private fun demiTour(): ModeleJonction {
        val g = 5.0
        return ModeleJonction(false, listOf(Chaussee(dens(listOf(p(g / 2 + LW, -10.0), p(g / 2 + LW, 260.0)), 6.0), 2.0),
            Chaussee(dens(listOf(p(-g / 2 - LW, -10.0), p(-g / 2 - LW, 260.0)), 6.0), 2.0), Chaussee(dens(listOf(p(-g / 2, J), p(g / 2, J)), 1.0), 2.0, passage = true)),
            dens(listOf(p(g / 2 + LW / 2, -10.0), p(g / 2 + LW / 2, J - 4)), 4.0) + arc(Pt(0.0, J + 2), g / 2 + LW / 2, 0.0, PI, 24) +
                dens(listOf(p(-g / 2 - LW / 2, J - 4), p(-g / 2 - LW / 2, -10.0)), 4.0), LW)
    }

    private fun preselection(o: ParamsJonction): ModeleJonction {
        // Trois voies avant un carrefour : à gauche, tout droit, à droite ; la voiture prend la sienne.
        val m = carrefour(o.angle ?: -90, listOf(0, 90, -90))
        val va = o.voieAPrendre ?: 0
        val chaussees = m.chaussees.toMutableList()
        chaussees[3] = Chaussee(dens(listOf(p(LW / 2, -10.0), p(LW / 2, J - 9)), 4.0), 3.0)
        chaussees += Chaussee(dens(listOf(p(-LW, -10.0), p(-LW, J - 9)), 4.0), 1.0)
        val x = (va - 1) * LW + LW / 2
        val suite = m.trace.filter { it.z >= J - 9 }
        val trace = dens(listOf(p(x, -10.0), p(x, J - 10)), 4.0) + bez(p(x, J - 10), p(x, J + 4), suite[minOf(suite.size - 1, 14)], 12) + suite.drop(15)
        return m.copy(chaussees = chaussees, trace = trace)
    }

    /* ----- la projection ----- */

    /** Le dessin de [m] dans un cadre de rapport [aspect] (largeur / hauteur), avec la caméra de l'original. */
    fun dessin(m: ModeleJonction, aspect: Double): DessinJonction {
        val hc = if (m.autoroute) 34.0 else 40.0
        val pitch = rad(if (m.autoroute) 32.0 else 42.0)
        val cy = if (m.autoroute) 0.3 else 0.22
        val sp = sin(pitch); val cp = cos(pitch)
        val camX = m.camX ?: (m.trace[0].x * 0.6)
        val camZ = m.camZ ?: (if (m.autoroute) 0.0 else 8.0)
        val zMin = (2 - hc * sp) / cp + camZ
        fun proj(q: Pt): Pt2 {
            val x = q.x - camX; val z = q.z - camZ
            val zc = hc * sp + z * cp; val yc = -hc * cp + z * sp
            return Pt2(0.5 + 0.55 * x / zc, cy - 0.55 * aspect * yc / zc)
        }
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
        fun polygone(poly: List<Pt>): Polygone? = coupe(poly).takeIf { it.size >= 2 }?.let { c -> Polygone(c.map(::proj)) }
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
        )
    }

    /* ----- la lecture de la trame ----- */

    /**
     * Le code des voies de l'original : des voies séparées par des virgules, chacune « flèches*à_suivre » (les
     * flèches sont des lettres ; `*x` : c'est la voie à prendre, dans le sens x). Sens : r, b, d à droite ; l, a, c à
     * gauche ; u demi-tour ([DEMI_TOUR]) ; le reste tout droit. Un code vide ou d'une autre forme ne donne aucune voie.
     * C'est le code que le téléphone écrit (`ConversionGuidage.codeVoies` : s, l, r, a, b, c, d, u), le même alphabet que l'original.
     */
    fun voies(code: String?): List<VoieFleche> = code.orEmpty().split(",").filter { it.isNotEmpty() }.map { q ->
        val parts = q.split("*")
        val suivre = parts.getOrNull(1).orEmpty()
        val lettre = (suivre.ifEmpty { parts[0] }).firstOrNull()
        VoieFleche(suivre.isNotEmpty(), when (lettre) { 'r', 'b', 'd' -> 1; 'l', 'a', 'c' -> -1; 'u' -> DEMI_TOUR; else -> 0 })
    }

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
            voieAPrendre = if (nom == "preselection") voies.indexOfFirst { it.prendre } else null,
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
        return VueJonction(nom, modele(nom, params), panneaux, voies, Mots.metres(max(0.0, m)), mot)
    }
}
