package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.VueFrise
import kotlin.math.max
import kotlin.math.min

/**
 * Les couleurs du trajet (croquis 116, qui inverse le 106) : le violet d'Igor vers la prochaine étape, turquoise vers
 * l'arrivée (ou le seul trajet), d'une couleur à l'autre en fondu juste après l'étape, jamais d'un coup. La même règle sert au tracé de la carte, à
 * la flèche de manœuvre, à la voie conseillée, à la barre de progression et à la frise de l'autoradio. Les ralentis
 * (ambre) et les bouchons (rouge) se posent par-dessus, sur leur longueur, avec une rampe douce (comme [DegradeTrafic]).
 *
 * Les dégradés sont des arrêts (fraction de 0 à 1, strictement croissante ; couleur « #rrggbb ») : « line-gradient » de
 * Mapbox pour la carte, un Brush horizontal pour les barres. Tout est pur (aucun Android) : essayé dans CouleursTrajetTest.
 */
object CouleursTrajet {
    /** Vers une étape : le violet d'Igor (l'interface, la frise, la carte sombre). */
    const val ETAPE = PaletteExplorer.VIOLET
    /** Vers l'arrivée (ou le seul trajet) : le turquoise pâle (l'interface, la frise, la carte sombre). */
    const val ARRIVEE = "#8BEBFA"

    /**
     * Les couleurs du tracé sur la carte, pour une lumière : [etape] (vers une étape), [arrivee] (le cœur du tracé vers
     * l'arrivée), [lisere] (le liseré, qui suit le sol) et [lueur] (le halo du tracé vers l'arrivée).
     *
     * Deux paires (croquis 120, variante A, choisie le 12 décembre 2026) : sur la carte claire (jour, aube), le turquoise
     * pâle se perdait dans le blanc et le gris de Mapbox « faded » : le tracé prend le turquoise profond, sa lueur un
     * peu plus sombre, et le violet un ton plus soutenu. Sur la carte sombre (crépuscule, nuit) et sur les photos
     * satellite : la paire pâle. Seule la carte en dépend : la frise, la case de manœuvre, la voie conseillée et
     * l'autoradio, sur fond noir, gardent [ETAPE] et [ARRIVEE].
     */
    data class Teintes(val etape: String, val arrivee: String, val lisere: String, val lueur: String) {
        companion object {
            /** Jour et aube : le turquoise profond et sa lueur, le violet soutenu, un liseré blanc. */
            val CLAIRES = Teintes("#8A5BD6", "#16A6CF", "#FFFFFF", "#1593C2")
            /** Crépuscule, nuit, satellite : la paire pâle de l'interface, un liseré bleu nuit. */
            val SOMBRES = Teintes(ETAPE, ARRIVEE, "#0B1220", ARRIVEE)

            /**
             * La lumière montrée par la carte ; nulle (pas encore résolue) : les teintes sombres. [satellite] : les
             * photos aériennes sont sombres, les teintes sombres à toute heure.
             */
            fun de(e: Eclairage?, satellite: Boolean = false): Teintes = if (e?.clair == true && !satellite) CLAIRES else SOMBRES
        }
    }

    /** Un ralenti (niveau 1) ou un bouchon (niveau 2), de [de] à [a] (fractions de la ligne). */
    data class Bande(val de: Double, val a: Double, val niveau: Int)

    /** Un point du niveau de trafic : [n] de 0 (fluide) à 2 (bouchon), lu en ligne droite entre deux points. */
    data class Niveau(val f: Double, val n: Double)

    /** La longueur du fondu après une étape, sur la carte. */
    const val FONDU_M = 300.0
    /** La longueur du fondu sur une barre (croquis 106 : environ 8 %). */
    const val FONDU_BARRE = 0.08
    /** La rampe d'un ralenti ou d'un bouchon sur une barre, de chaque côté. */
    const val RAMPE_BARRE = 0.015

    /**
     * Le dégradé d'une ligne : [debut] (la couleur du tronçon vers l'étape) jusqu'à [etape], puis le fondu sur [fondu],
     * puis [arrivee]. Sans étape, de [debut] à [arrivee] sur [fondu] depuis le départ (le passage d'une étape : [debut]
     * va de lui-même vers [arrivee]). [trafic] : les niveaux de trafic par-dessus.
     */
    fun degrade(etape: Double?, debut: String, arrivee: String, trafic: List<Niveau>, fondu: Double): List<Pair<Double, String>> {
        val e = etape?.coerceIn(0.0, 1.0)
        val f0 = e ?: 0.0
        val f1 = min(1.0, f0 + fondu)
        fun base(f: Double): String = when {
            f <= f0 -> debut
            f >= f1 || f1 <= f0 -> arrivee
            else -> melange(debut, arrivee, (f - f0) / (f1 - f0))
        }
        val bornes = (listOf(0.0, 1.0, f0, f1) + trafic.map { it.f }).filter { it in 0.0..1.0 }.distinct().sorted()
        val out = mutableListOf<Pair<Double, String>>()
        for (f in bornes) {
            val c = surTrafic(base(f), niveauA(trafic, f))
            if (out.isNotEmpty() && f - out.last().first < 1e-9) continue
            out += f to c
        }
        return out
    }

    /** Les niveaux de trafic de [bandes] : chacune pleine sur sa longueur, une rampe de [rampe] de chaque côté ; le pire l'emporte. */
    fun niveaux(bandes: List<Bande>, rampe: Double = RAMPE_BARRE): List<Niveau> {
        val ok = bandes.filter { it.a > it.de && it.niveau > 0 }
        if (ok.isEmpty()) return emptyList()
        fun n(f: Double) = ok.maxOf { b ->
            val w = when {
                f in b.de..b.a -> 1.0
                f < b.de -> 1 - (b.de - f) / rampe
                else -> 1 - (f - b.a) / rampe
            }
            b.niveau.coerceAtMost(2) * w.coerceIn(0.0, 1.0)
        }
        val bornes = (listOf(0.0, 1.0) + ok.flatMap { listOf(it.de - rampe, it.de, it.a, it.a + rampe) })
            .map { it.coerceIn(0.0, 1.0) }.distinct().sorted()
        return bornes.map { Niveau(it, n(it)) }
    }

    /**
     * Le tracé de la carte : [etapeM] le long de [itineraire] (la prochaine étape ; null : aucune). Vide : uni.
     * [halo] : le dégradé de sa lueur (la même chose, [Teintes.lueur] à la place de [Teintes.arrivee]).
     */
    fun ligne(itineraire: Itineraire, etapeM: Double?, t: Teintes, halo: Boolean = false): List<Pair<Double, String>> {
        val arrivee = if (halo) t.lueur else t.arrivee
        val trafic = DegradeTrafic.arrets(itineraire.trace, itineraire.bouchons).map { Niveau(it.fraction, it.niveau.toDouble()) }
        val trace = itineraire.trace
        val e = etapeM?.takeIf { trace.size >= 2 }?.let { DegradeTrafic.fraction(trace, it) }
        if (e == null && trafic.isEmpty()) return emptyList()
        val fondu = if (e != null && etapeM != null) DegradeTrafic.fraction(trace, etapeM + FONDU_M) - e else 0.0
        return degrade(e, if (e != null) t.etape else arrivee, arrivee, trafic, fondu)
    }

    /** La barre de progression : la prochaine étape et les ralentis / bouchons des repères (ceux qui ont une fin). */
    fun barre(reperes: List<Repere>, debut: String, arrivee: String): List<Pair<Double, String>> {
        val etape = reperes.filter { it.sorte == "etape" }.minByOrNull { it.part }?.part
        val bandes = reperes.mapNotNull { r ->
            val fin = r.fin ?: return@mapNotNull null
            when (r.sorte) { "bouchon" -> Bande(r.part, fin, 2); "ralenti" -> Bande(r.part, fin, 1); else -> null }
        }
        return degrade(etape, debut, arrivee, niveaux(bandes), FONDU_BARRE)
    }

    /**
     * La route d'une frise (l'autoradio, la barre d'Explorer en voiture), de [Frise.ICI] à [Frise.BOUT] : violet
     * jusqu'à l'étape si elle est dans la frise (au-delà : violet partout), sinon turquoise. [debut] : la couleur du
     * tronçon en cours (animée au passage). [avecTrafic] : les tronçons de la frise par-dessus (l'autoradio les peint à part).
     */
    fun frise(v: VueFrise, debut: String, arrivee: String, avecTrafic: Boolean): List<Pair<Double, String>> {
        val l = Frise.BOUT - Frise.ICI
        fun f(x: Double) = ((x - Frise.ICI) / l).coerceIn(0.0, 1.0)
        val trafic = if (avecTrafic) niveaux(v.troncons.map { Bande(f(it.de), f(it.a), it.niveau) }) else emptyList()
        return when {
            v.etapeX != null -> degrade(f(v.etapeX), debut, arrivee, trafic, FONDU_BARRE)
            v.versEtape -> degrade(null, debut, debut, trafic, FONDU_BARRE)
            else -> degrade(null, debut, arrivee, trafic, FONDU_BARRE)
        }
    }

    /** Ce que le trafic fait à [c] au niveau [n] : ambre à 1, rouge à 2, en ligne droite entre. */
    private fun surTrafic(c: String, n: Double): String = when {
        n <= 0.0 -> c
        n < 1.0 -> melange(c, PaletteExplorer.AMBRE, n)
        n == 1.0 -> PaletteExplorer.AMBRE
        n < 2.0 -> melange(PaletteExplorer.AMBRE, PaletteExplorer.ROUGE, n - 1)
        else -> PaletteExplorer.ROUGE
    }

    private fun niveauA(l: List<Niveau>, f: Double): Double {
        if (l.isEmpty()) return 0.0
        val i = l.indexOfFirst { it.f >= f - 1e-12 }
        if (i < 0) return l.last().n
        if (i == 0 || l[i].f - f < 1e-12) return l[i].n
        val a = l[i - 1]; val b = l[i]
        return a.n + (b.n - a.n) * (f - a.f) / max(1e-12, b.f - a.f)
    }

    /** [a] vers [b] (« #rrggbb ») à [k], en ligne droite : du violet au turquoise par le bleu, sans gris. */
    fun melange(a: String, b: String, k: Double): String {
        fun p(h: String) = listOf(1, 3, 5).map { h.substring(it, it + 2).toInt(16) }
        val x = p(a); val y = p(b); val q = k.coerceIn(0.0, 1.0)
        return "#" + x.indices.joinToString("") { i -> Math.round(x[i] + (y[i] - x[i]) * q).toInt().coerceIn(0, 255).toString(16).padStart(2, '0') }
    }
}
