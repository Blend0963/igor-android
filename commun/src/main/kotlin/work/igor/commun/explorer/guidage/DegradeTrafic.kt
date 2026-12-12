package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Troncon
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Le tracé de l'itinéraire coloré selon le trafic, comme sur la carte du site (gps-core.js, jamGradient) : bleu quand
 * c'est fluide, ambre quand ça ralentit (niveau 1), rouge en bouchon (niveau 2), et d'une couleur à l'autre en dégradé
 * sur une courte rampe ([RAMPE_M]), jamais d'un coup. Les tronçons sont ceux de l'itinéraire ([Itineraire.bouchons],
 * par indices de la trace) : aucune autre source.
 *
 * Le résultat sert à « line-gradient » de Mapbox (source avec lineMetrics) : des arrêts en fraction de la ligne
 * dessinée, strictement croissants, de 0 à 1. La fraction est celle de « line-progress », qui se mesure dans la
 * projection de la carte (Mercator) et non en mètres : un long trajet vers le nord serait sinon décalé de plusieurs km.
 *
 * Tout est pur (aucun Android) : essayé dans DegradeTraficTest.
 */
object DegradeTrafic {
    /** La longueur d'une rampe de couleur, en mètres, à chaque bout d'un tronçon (bornée par le bleu autour). */
    const val RAMPE_M = 200.0

    /** Un arrêt du dégradé : [fraction] de la ligne dessinée (0 à 1), [niveau] 0 fluide, 1 ralenti, 2 bouchon. */
    data class Arret(val fraction: Double, val niveau: Int)

    /**
     * Les arrêts du tracé [trace] dessiné à partir de [depuis] mètres (la voiture, en guidage ; 0 sinon) jusqu'au bout.
     * Vide quand rien ne ralentit sur ce qui reste (tout bleu : la couleur unie suffit), ou quand le tracé est nul.
     * Les tronçons qui se chevauchent : le pire l'emporte. Ceux hors du tracé sont coupés ou laissés.
     */
    fun arrets(trace: List<PointGeo>, bouchons: List<Troncon>, depuis: Double = 0.0, rampeM: Double = RAMPE_M): List<Arret> {
        if (trace.size < 2 || bouchons.isEmpty()) return emptyList()
        val metres = Geodesie.cumuls(trace)
        val total = metres.last()
        val de = max(0.0, depuis)
        if (total <= 0.0 || de >= total) return emptyList()
        val n = trace.size - 1

        // Les tronçons en mètres, ramenés au tracé encore à faire.
        val morceaux = bouchons.mapNotNull { b ->
            val d = max(metres[b.debut.coerceIn(0, n)], de)
            val f = min(metres[b.fin.coerceIn(0, n)], total)
            if (f > d) Triple(d, f, if (b.niveau >= 2) 2 else 1) else null
        }
        if (morceaux.isEmpty()) return emptyList()

        // Des paliers sans chevauchement : de borne en borne, le pire niveau qui couvre l'intervalle.
        val bornes = (listOf(de, total) + morceaux.flatMap { listOf(it.first, it.second) }).distinct().sorted()
        val paliers = mutableListOf<Triple<Double, Double, Int>>()
        for (i in 1 until bornes.size) {
            val x = bornes[i - 1]; val y = bornes[i]
            val niv = morceaux.filter { it.first <= x && it.second >= y }.maxOfOrNull { it.third } ?: 0
            val dernier = paliers.lastOrNull()
            if (dernier != null && dernier.third == niv) paliers[paliers.size - 1] = Triple(dernier.first, y, niv)
            else paliers += Triple(x, y, niv)
        }
        if (paliers.none { it.third > 0 }) return emptyList()

        // Les arrêts en mètres : la rampe est prise du côté le moins chargé (le bouchon reste rouge sur toute sa
        // longueur), sur la moitié au plus de ce palier (deux rampes ne se croisent jamais).
        val enMetres = mutableListOf(de to paliers.first().third)
        for (k in 1 until paliers.size) {
            val a = paliers[k - 1]; val b = paliers[k]; val x = b.first
            if (b.third > a.third) {
                val r = min(rampeM, (a.second - a.first) / 2)
                enMetres += (x - r) to a.third; enMetres += x to b.third
            } else {
                val r = min(rampeM, (b.second - b.first) / 2)
                enMetres += x to a.third; enMetres += (x + r) to b.third
            }
        }
        enMetres += total to paliers.last().third

        // En fraction de la ligne dessinée, dans la projection de la carte.
        val proj = mercator(trace)
        fun p(m: Double): Double {
            if (m <= 0.0) return 0.0
            if (m >= total) return proj.last()
            var i = 1
            while (i < n && metres[i] < m) i++
            val l = metres[i] - metres[i - 1]
            return proj[i - 1] + (if (l > 0) (m - metres[i - 1]) / l else 0.0) * (proj[i] - proj[i - 1])
        }
        val p0 = p(de); val longueur = proj.last() - p0
        if (longueur <= 0.0) return emptyList()

        val out = mutableListOf<Arret>()
        for ((m, niv) in enMetres) {
            var f = ((p(m) - p0) / longueur).coerceIn(0.0, 1.0)
            val prec = out.lastOrNull()
            if (prec != null && f <= prec.fraction) {
                if (prec.niveau == niv) continue
                f = prec.fraction + 1e-9
                if (f > 1.0) continue
            }
            out += Arret(f, niv)
        }
        return if (out.size >= 2) out else emptyList()
    }

    /** Les arrêts en couleurs de la palette d'Igor : [fluide] (le bleu du tracé), l'ambre, le rouge. */
    fun couleurs(arrets: List<Arret>, fluide: String = PaletteExplorer.BLEU): List<Pair<Double, String>> =
        arrets.map { it.fraction to when (it.niveau) { 0 -> fluide; 1 -> PaletteExplorer.AMBRE; else -> PaletteExplorer.ROUGE } }

    /** Le dégradé de [itineraire] dessiné depuis [depuis] mètres, en couleurs ; vide : la couleur unie. */
    fun de(itineraire: Itineraire, depuis: Double = 0.0, fluide: String = PaletteExplorer.BLEU): List<Pair<Double, String>> =
        couleurs(arrets(itineraire.trace, itineraire.bouchons, depuis), fluide)

    /**
     * L'expression « line-gradient » de Mapbox (JSON) pour ces arrêts en couleurs : interpolée le long de
     * « line-progress », dans l'espace Lab ([lab], comme le site) ou en RVB (le repli si le moteur refuse Lab).
     */
    fun expression(couleurs: List<Pair<Double, String>>, lab: Boolean = true): String =
        couleurs.joinToString(",", "[\"${if (lab) "interpolate-lab" else "interpolate"}\",[\"linear\"],[\"line-progress\"],", "]") { (f, c) ->
            "${f.coerceIn(0.0, 1.0)},\"$c\""
        }

    /** La fraction de la ligne [trace] (dans la projection de la carte, comme line-progress) à [m] mètres du départ. */
    fun fraction(trace: List<PointGeo>, m: Double): Double {
        if (trace.size < 2) return 0.0
        val metres = Geodesie.cumuls(trace)
        val proj = mercator(trace)
        val total = proj.last()
        if (total <= 0.0) return 0.0
        if (m <= 0.0) return 0.0
        if (m >= metres.last()) return 1.0
        var i = 1
        while (i < metres.size - 1 && metres[i] < m) i++
        val l = metres[i] - metres[i - 1]
        return (proj[i - 1] + (if (l > 0) (m - metres[i - 1]) / l else 0.0) * (proj[i] - proj[i - 1])) / total
    }

    /** Les longueurs cumulées dans la projection de Mercator (un mètre vaut 1 / cos(latitude)), comme line-progress. */
    internal fun mercator(trace: List<PointGeo>): DoubleArray {
        val c = DoubleArray(trace.size)
        for (i in 1 until trace.size) {
            val a = trace[i - 1]; val b = trace[i]
            val k = cos(Math.toRadians((a.lat + b.lat) / 2)).coerceAtLeast(0.01)
            c[i] = c[i - 1] + Geodesie.distance(a, b) / k
        }
        return c
    }
}
