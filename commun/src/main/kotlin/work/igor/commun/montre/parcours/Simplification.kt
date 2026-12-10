package work.igor.commun.montre.parcours

import kotlin.math.cos
import kotlin.math.hypot

data class ResumeParcours(val metres: Double, val montee: Double, val descente: Double, val points: Int)

/**
 * Alléger un parcours sans le déformer (conception : atelier, architecture/2026-12-10-gpx-vers-montre.md, § 4). Pas de
 * nombre de points imposé : un point n'est retiré que si le tracé simplifié reste à moins de [TOLERANCE_M] du vrai, et
 * les points à moins de [FUSION_M] du précédent sont fusionnés. Au-delà de [ETAPE_MAX] points restants, l'application
 * propose des étapes ([etapes]), sans les imposer.
 */
object Simplification {
    const val TOLERANCE_M = 3.0
    const val FUSION_M = 1.0
    const val ETAPE_MAX = 20_000
    const val NOM_MAX = 15
    /** La taille des fenêtres de la simplification (voir [simplifie]). */
    const val FENETRE = 2_000
    private const val R = 6_371_000.0

    fun simplifie(p: PointsParcours): PointsParcours {
        if (p.taille <= 2) return p
        // 1. Fusion des points rapprochés (le premier et le dernier restent).
        val garde = BooleanArray(p.taille)
        garde[0] = true
        var dernier = 0
        for (i in 1 until p.taille - 1) {
            if (distanceM(p.lat[dernier], p.lon[dernier], p.lat[i], p.lon[i]) >= FUSION_M) { garde[i] = true; dernier = i }
        }
        garde[p.taille - 1] = true
        val idx = IntArray(garde.count { it }).also { t -> var j = 0; for (i in garde.indices) if (garde[i]) t[j++] = i }
        // 2. Douglas-Peucker itératif (une pile : deux millions de points ne débordent rien). Les angles sont convertis
        // une fois ; la projection locale est faite une fois par segment ; on compare des carrés.
        val rla = DoubleArray(idx.size) { Math.toRadians(p.lat[idx[it]]) }
        val rlo = DoubleArray(idx.size) { Math.toRadians(p.lon[idx[it]]) }
        val tenu = BooleanArray(idx.size)
        tenu[0] = true; tenu[idx.size - 1] = true
        val seuil2 = (TOLERANCE_M / R) * (TOLERANCE_M / R)
        // Par fenêtres de FENETRE points (leurs bornes gardées) : un tracé où presque tout reste (sinueux, bruité) ne
        // coûte plus le carré de sa taille. Le tracé reste à moins de TOLERANCE_M du vrai dans chaque fenêtre.
        val pile = ArrayDeque<Long>()
        var debut = 0
        while (debut < idx.size - 1) {
            val fin = minOf(debut + FENETRE, idx.size - 1)
            tenu[fin] = true
            if (fin - debut > 1) pile.addLast(paire(debut, fin))
            debut = fin
        }
        while (pile.isNotEmpty()) {
            val v = pile.removeLast()
            val a = (v ushr 32).toInt(); val b = (v and 0xFFFFFFFFL).toInt()
            val kx = cos(rla[a])
            val bx = rdLon(rlo[a], rlo[b]) * kx; val by = rla[b] - rla[a]
            val l2 = bx * bx + by * by
            var loin = -1.0; var k = -1
            for (m in a + 1 until b) {
                val px = rdLon(rlo[a], rlo[m]) * kx; val py = rla[m] - rla[a]
                val t = if (l2 == 0.0) 0.0 else ((px * bx + py * by) / l2).coerceIn(0.0, 1.0)
                val dx = px - t * bx; val dy = py - t * by
                val d2 = dx * dx + dy * dy
                if (d2 > loin) { loin = d2; k = m }
            }
            if (k >= 0 && loin > seuil2) {
                tenu[k] = true
                if (k - a > 1) pile.addLast(paire(a, k))
                if (b - k > 1) pile.addLast(paire(k, b))
            }
        }
        // Des entiers bruts (pas de liste d'objets) : des millions de points tiennent en mémoire.
        val finaux = IntArray(tenu.count { it })
        var j = 0
        for (i in idx.indices) if (tenu[i]) finaux[j++] = idx[i]
        return PointsParcours(
            DoubleArray(finaux.size) { p.lat[finaux[it]] },
            DoubleArray(finaux.size) { p.lon[finaux[it]] },
            DoubleArray(finaux.size) { p.ele[finaux[it]] },
        )
    }

    private fun paire(a: Int, b: Int): Long = (a.toLong() shl 32) or b.toLong()

    /** Des étapes de longueur égale, chacune d'au plus [ETAPE_MAX] points, qui se touchent (un point commun). */
    fun etapes(p: PointsParcours): List<IntRange> {
        if (p.taille <= ETAPE_MAX) return listOf(0 until p.taille)
        val n = (p.taille - 1 + ETAPE_MAX - 2) / (ETAPE_MAX - 1)
        // Les coupures au plus près de chaque n-ième de la longueur, sans dépasser le maximum par étape.
        val cumul = DoubleArray(p.taille)
        for (i in 1 until p.taille) cumul[i] = cumul[i - 1] + distanceM(p.lat[i - 1], p.lon[i - 1], p.lat[i], p.lon[i])
        val total = cumul.last()
        val r = mutableListOf<IntRange>()
        var debut = 0
        for (k in 1 until n) {
            val cible = total * k / n
            var i = debut + 1
            while (i < p.taille - 1 && cumul[i] < cible) i++
            val restant = n - k
            i = i.coerceAtMost(debut + ETAPE_MAX - 1).coerceAtLeast(p.taille - 1 - restant * (ETAPE_MAX - 1))
            r += debut..i
            debut = i
        }
        r += debut until p.taille
        return r
    }

    fun resume(p: PointsParcours): ResumeParcours {
        var m = 0.0; var haut = 0.0; var bas = 0.0
        var e: Double? = null
        for (i in 0 until p.taille) {
            if (i > 0) m += distanceM(p.lat[i - 1], p.lon[i - 1], p.lat[i], p.lon[i])
            val x = p.ele[i]
            if (x.isNaN()) continue
            e?.let { if (x > it) haut += x - it else bas += it - x }
            e = x
        }
        return ResumeParcours(m, haut, bas, p.taille)
    }

    private val INVISIBLES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")

    /** Le nom pour la montre : sans caractère de contrôle ni invisible, [NOM_MAX] caractères au plus. */
    fun nomCourt(nom: String?, repli: String = "Parcours"): String {
        val n = nom.orEmpty().replace(INVISIBLES, "").replace(Regex("\\s+"), " ").trim()
        if (n.isEmpty()) return repli
        val cp = n.codePoints().limit(NOM_MAX.toLong()).toArray()
        return String(cp, 0, cp.size).trim()
    }

    /** L'écart de longitude, ramené à −180..180 (un tracé qui passe l'antiméridien). */
    private fun dLon(a: Double, b: Double): Double { var d = b - a; if (d > 180) d -= 360 else if (d < -180) d += 360; return d }

    private fun rdLon(a: Double, b: Double): Double { var d = b - a; if (d > Math.PI) d -= 2 * Math.PI else if (d < -Math.PI) d += 2 * Math.PI; return d }

    fun distanceM(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val x = Math.toRadians(dLon(lo1, lo2)) * cos(Math.toRadians((la1 + la2) / 2))
        val y = Math.toRadians(la2 - la1)
        return R * hypot(x, y)
    }

    /** La distance d'un point au segment [a, b], en projection équirectangulaire locale (exacte à mieux que le cm ici). */
    fun distanceAuSegmentM(la: Double, lo: Double, la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val k = cos(Math.toRadians(la1))
        val px = Math.toRadians(dLon(lo1, lo)) * k * R; val py = Math.toRadians(la - la1) * R
        val bx = Math.toRadians(dLon(lo1, lo2)) * k * R; val by = Math.toRadians(la2 - la1) * R
        val l2 = bx * bx + by * by
        if (l2 == 0.0) return hypot(px, py)
        val t = ((px * bx + py * by) / l2).coerceIn(0.0, 1.0)
        return hypot(px - t * bx, py - t * by)
    }
}
