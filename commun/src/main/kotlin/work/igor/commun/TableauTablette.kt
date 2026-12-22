package work.igor.commun

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Le tableau de la tablette (croquis 172, planche B) : les tuiles restent à gauche, à la taille du croquis, et la
 * feuille d'options d'un appareil s'ouvre à droite sans les couvrir. Les mesures sont celles du croquis (1 px = 1 dp).
 */
object TableauTablette {
    /** La marge des bords de l'écran. */
    const val MARGE = 28f
    /** L'écart entre deux tuiles. */
    const val ECART = 12f
    /** La largeur d'une tuile du croquis (quatre sur 702), au-dessous de laquelle une colonne s'en va. */
    const val TUILE = 166f
    /** Au-delà, une tuile serait trop étirée : une colonne s'ajoute. */
    const val TUILE_MAX = 240f
    /** La largeur de la feuille d'options. */
    const val FEUILLE = 366f
    /** L'espace entre la grille et la feuille. */
    const val ENTRE = 56f
    /** Le nombre de colonnes du croquis. */
    const val COLONNES = 4

    /** [colonnes] tuiles par ligne sur [grille] dp de large ; [feuilleACote] : la feuille tient à droite des tuiles. */
    data class Partage(val colonnes: Int, val grille: Float, val feuilleACote: Boolean)

    /** Le partage d'un écran de [largeur] dp : la feuille à droite dès que trois tuiles du croquis tiennent à sa gauche. */
    fun partage(largeur: Float): Partage {
        val aGauche = largeur - 2 * MARGE - ENTRE - FEUILLE
        val aCote = aGauche >= 3 * TUILE + 2 * ECART
        val grille = (if (aCote) aGauche else largeur - 2 * MARGE).coerceAtLeast(0f)
        val tiennent = ((grille + ECART) / (TUILE + ECART)).toInt()
        val sansEtirer = ceil((grille + ECART) / (TUILE_MAX + ECART)).toInt()
        return Partage(maxOf(minOf(tiennent, COLONNES), sansEtirer, 2), grille, aCote)
    }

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
