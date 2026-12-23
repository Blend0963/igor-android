package work.igor.commun

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Le tableau de la tablette (demande du 23 décembre 2026, à la place de la grille à gauche du croquis 172) : les tuiles
 * se partagent TOUT l'écran, et la feuille d'options d'un appareil s'ouvre à droite par-dessus, l'écran flouté derrière ;
 * elle se ferme seule quand on n'y touche plus.
 */
object TableauTablette {
    /** La marge des bords de l'écran. */
    const val MARGE = 20f
    /** L'écart entre deux tuiles. */
    const val ECART = 12f
    /** Au-dessous de cette hauteur, une tuile ne se lit plus : trop nombreuses, elles défilent. */
    const val TUILE_MIN = 88f
    /** La hauteur d'une tuile du croquis : au-delà, son dessin et ses lettres grandissent avec elle. */
    const val TUILE = 118f
    /** La largeur de la feuille d'options. */
    const val FEUILLE = 366f
    /** Sans un geste sur la feuille pendant ce temps, elle se ferme. */
    const val FERMETURE_MS = 15_000L

    /** [colonnes] tuiles par ligne, de [hauteur] dp ; [echelle] : l'agrandissement de leur contenu (1 à 1,5). */
    data class Grille(val colonnes: Int, val hauteur: Float, val echelle: Float)

    /** La grille de [n] tuiles sur [largeur] × [hauteur] dp (marges ôtées) : des cases proches de la forme d'une tuile, le moins de trous possible. */
    fun grille(n: Int, largeur: Float, hauteur: Float): Grille {
        fun haut(c: Int): Float { val rangs = (n + c - 1) / c; return (hauteur - (rangs - 1) * ECART) / rangs }
        fun large(c: Int): Float = (largeur - (c - 1) * ECART) / c
        val c = if (n <= 1) 1 else (1..n).minBy { c ->
            val trous = ((n + c - 1) / c) * c - n
            abs(ln(maxOf(large(c), 1f) / maxOf(haut(c), 1f) / 1.5f)) + 1.5f * trous / n
        }
        // Un petit écran : jamais plus de colonnes que la largeur n'en porte (130 dp chacune).
        val colonnes = c.coerceAtMost(((largeur + ECART) / (130f + ECART)).toInt().coerceAtLeast(2)).coerceAtLeast(1)
        val h = maxOf(haut(colonnes), TUILE_MIN)
        return Grille(colonnes, h, (h / TUILE).coerceIn(1f, 1.5f))
    }

    /** La feuille d'options à droite, dès que l'écran laisse voir la moitié des tuiles à côté ; sinon, celle du bas. */
    fun feuilleACote(largeur: Float): Boolean = largeur >= 2 * FEUILLE

    /** Une pastille de couleur : la teinte envoyée à la lampe, et sa couleur dessinée (celle du croquis). */
    data class Pastille(val hs: Hs, val argb: Long)

    /** Les sept pastilles du croquis, dans son ordre. */
    val PASTILLES: List<Pastille> = listOf(
        Pastille(Hs(31, 64), 0xFFFFB05C), Pastille(Hs(40, 16), 0xFFFFF1D6), Pastille(Hs(215, 19), 0xFFCFE3FF), Pastille(Hs(222, 53), 0xFF78A0FF),
        Pastille(Hs(280, 50), 0xFFC878F0), Pastille(Hs(357, 58), 0xFFFF6B73), Pastille(Hs(143, 36), 0xFF7FC79A),
    )

    /** La pastille de la couleur en cours ([teinte] en degrés, [saturation] en %), ou null si aucune n'en est proche. */
    fun pastilleChoisie(teinte: Double?, saturation: Double?): Int? {
        if (teinte == null || saturation == null) return null
        return PASTILLES.indexOfFirst { p ->
            val d = abs(((teinte - p.hs.hue) % 360 + 540) % 360 - 180)
            d <= 6 && abs(saturation - p.hs.saturation) <= 8
        }.takeIf { it >= 0 }
    }

    /** La valeur d'un curseur horizontal touché à la [part] de sa largeur (0 à gauche, 1 à droite), au [pas] près. */
    fun valeurCurseur(part: Float, min: Float, max: Float, pas: Float): Float {
        val v = min + part.coerceIn(0f, 1f) * (max - min)
        val cale = if (pas > 0f) min + ((v - min) / pas).roundToInt() * pas else v
        return ((cale * 100).roundToInt() / 100f).coerceIn(min, max)
    }

    /** La part remplie d'un curseur (0 à 1). */
    fun partCurseur(valeur: Float, min: Float, max: Float): Float = if (max <= min) 0f else ((valeur - min) / (max - min)).coerceIn(0f, 1f)

    /** « 2 900 K ». */
    fun kelvins(k: Int): String = (if (k >= 1000) "${k / 1000} ${(k % 1000).toString().padStart(3, '0')}" else "$k") + " K"
}
