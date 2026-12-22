package work.igor.commun.guidage

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Les flèches d'une voie posées dans leur case de la barre des voies (retour du 11 décembre 2026 : la flèche « tourner
 * à gauche » était plus petite que « tout droit », centrée sur son trait montant, la tête débordant jusqu'au bord).
 *
 * La règle, pour toutes les formes (seules ou ensemble, depuis le même pied) :
 *   - la case est la même pour toutes (celle de la barre, `BarreVoies.case` × `hauteur`) ;
 *   - une marge constante ([marge]) : aucune flèche ne touche le bord ;
 *   - la flèche centrée dans son entier : sa boîte, têtes comprises, au centre de la case ;
 *   - le même trait et la même tête pour toutes (ceux de la grille 32 × 36 du croquis 85, à l'échelle de la case) ;
 *   - le dessin du croquis 85 agrandi jusqu'à remplir la place (hauteur ou largeur) : la flèche qui tourne a la même
 *     hauteur que celle qui va tout droit. Seul l'axe est agrandi ; le trait et la tête, recalculés autour (FormePleine),
 *     ne changent pas.
 *
 * Les mesures sont celles de la case (des dp pour l'écran). Pur, sans Android : essayé dans CaseVoieTest. Le site en a
 * une copie à tenir pareille (cards/src/shared/fleches.js, dans le dépôt d'Igor).
 */
object CaseVoie {
    /** La marge : 12 % de la largeur de la case, 4 dp au moins (au-dessus du filet de 3 dp de la voie conseillée). */
    fun marge(largeur: Double): Double = max(0.12 * largeur, 4.0)

    /** L'unité de la grille 32 × 36 dans la case (comme avant : 1,2 dp dans une case de 40 × 48), qui fixe trait et tête. */
    private fun unite(largeur: Double, hauteur: Double): Double = min(largeur / 32.0, hauteur / 36.0) * 0.96

    private val DEJA = object : LinkedHashMap<String, List<Pair<SensVoie, Dessin>>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Pair<SensVoie, Dessin>>>?) = size > 256
    }

    /**
     * Les flèches [sens] d'une voie, dans l'ordre donné (celui de la peinture : `VoieLue.dessus`), chacune un dessin
     * dans la case de [largeur] × [hauteur] (sans miroir : les « à gauche » sont déjà retournées). Calculées une fois.
     */
    fun fleches(sens: List<SensVoie>, largeur: Double, hauteur: Double): List<Pair<SensVoie, Dessin>> {
        if (sens.isEmpty() || largeur <= 0 || hauteur <= 0) return emptyList()
        val cle = "${sens.joinToString("") { it.lettre.toString() }}|$largeur|$hauteur"
        synchronized(DEJA) { DEJA[cle] }?.let { return it }
        val r = calcule(sens, largeur, hauteur)
        synchronized(DEJA) { DEJA[cle] = r }
        return r
    }

    private fun calcule(sens: List<SensVoie>, w: Double, h: Double): List<Pair<SensVoie, Dessin>> {
        val u = unite(w, h)
        val trait = Fleches.VOIE_TRAIT * u; val tete = Fleches.VOIE_TETE * u; val lt = Fleches.VOIE_TETE_LARGEUR * u
        val m = marge(w)
        // La place, un rien plus petite : les points des formes sont arrondis au centième.
        val pw = w - 2 * m - 0.02; val ph = h - 2 * m - 0.02
        // Les axes du croquis 85 (grille 32 × 36), retournés pour les « à gauche ».
        val axes = sens.map { s -> Fleches.axeVoie(s).let { (d, miroir) -> FormePleine.axe(d).let { a -> if (miroir) a.x.map { 32.0 - it } to a.y.toList() else a.x.toList() to a.y.toList() } } }
        fun formes(g: Double, dx: Double, dy: Double) = axes.map { (xs, ys) ->
            val d = StringBuilder()
            for (i in xs.indices) d.append(if (i == 0) 'M' else 'L').append(n(dx + xs[i] * g * u)).append(' ').append(n(dy + ys[i] * g * u))
            val ax = d.toString()
            ax to FormePleine.fleche(ax, trait, tete, lt)
        }
        fun boite(f: List<Pair<String, String>>): DoubleArray {
            var x0 = Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
            for ((_, c) in f) { val a = FormePleine.axe(c); for (i in a.x.indices) { x0 = min(x0, a.x[i]); x1 = max(x1, a.x[i]); y0 = min(y0, a.y[i]); y1 = max(y1, a.y[i]) } }
            return doubleArrayOf(x0, y0, x1, y1)
        }
        fun tient(g: Double): Boolean = boite(formes(g, 0.0, 0.0)).let { b -> b[2] - b[0] <= pw && b[3] - b[1] <= ph }
        // L'agrandissement de l'axe le plus grand qui tient (par dichotomie : la boîte grandit avec lui).
        var bas = 0.05; var haut = 4.0
        if (tient(haut)) bas = haut else repeat(40) { val g = (bas + haut) / 2; if (tient(g)) bas = g else haut = g }
        val b = boite(formes(bas, 0.0, 0.0))
        val dx = w / 2 - (b[0] + b[2]) / 2; val dy = h / 2 - (b[1] + b[3]) / 2
        return sens.zip(formes(bas, dx, dy)).map { (s, f) ->
            s to Dessin(listOf(Forme.Fleche(f.second, f.first, trait, tete, lt, pointe = Fleches.chevron(f.first, tete, lt))), largeur = w, hauteur = h)
        }
    }

    private fun n(v: Double): String = String.format(Locale.ROOT, "%.3f", v)
}
