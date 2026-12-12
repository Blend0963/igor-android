package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import work.igor.commun.explorer.Eclairage

/**
 * Le fondu du croquis 119 : la carte s'assombrit en dégradé vers le noir d'Igor là où se posent les cases (en haut, en
 * bas et, sur un écran large comme l'autoradio, à gauche sous la colonne). Les cases gardent leur noir à toute heure ;
 * c'est la carte qui se fond dessous. Le centre reste en pleine lumière, là où l'on regarde la route.
 *
 * Les valeurs (arrêts, forces) sont celles du croquis ; tout ce qui se calcule est pur (FonduTest).
 */
object Fondu {
    /** Le noir d'Igor des cases. */
    const val NOIR = "#0F0E0D"

    /** La force du fondu (son opacité au bord) selon la lumière que la carte montre ; null ou AUTO : celle de la nuit. */
    fun forceFondu(e: Eclairage?): Float = when (e) {
        Eclairage.JOUR -> 0.82f
        Eclairage.AUBE -> 0.72f
        Eclairage.CREPUSCULE -> 0.60f
        Eclairage.NUIT, Eclairage.AUTO, null -> 0.50f
    }

    /**
     * Les arrêts (fraction de la hauteur, opacité) du haut vers le bas. Téléphone : bord = k, 13 % = 0,55 k, 30 % = 0,
     * puis 62 % = 0, 84 % = 0,55 k, 100 % = k. Écran large (autoradio) : le haut à 0,7 k, le bas à k.
     */
    fun vertical(k: Float, large: Boolean): List<Pair<Float, Float>> {
        val h = if (large) 0.7f * k else k
        return listOf(0f to h, 0.13f to 0.55f * h, 0.30f to 0f, 0.62f to 0f, 0.84f to 0.55f * k, 1f to k)
    }

    /** Les arrêts (fraction de la largeur, opacité) depuis la gauche, sous la colonne de l'autoradio : 0 = k, 22 % = 0,6 k, 46 % = 0. */
    fun gauche(k: Float): List<Pair<Float, Float>> = listOf(0f to k, 0.22f to 0.6f * k, 0.46f to 0f)
}

/**
 * Le fondu posé sur la carte : au-dessus d'elle, sous les cases. Il ne fait que dessiner (aucun modificateur de
 * toucher) : les gestes passent à la carte.
 */
@Composable
fun FonduCarte(lumiere: Eclairage?, large: Boolean, modifier: Modifier = Modifier) {
    val k = Fondu.forceFondu(lumiere)
    val noir = hex(Fondu.NOIR)
    Spacer(
        modifier.fillMaxSize().drawBehind {
            val v = Fondu.vertical(k, large).map { (f, a) -> f to noir.copy(alpha = a) }.toTypedArray()
            drawRect(Brush.verticalGradient(*v, startY = 0f, endY = size.height))
            if (large) {
                val g = Fondu.gauche(k).map { (f, a) -> f to noir.copy(alpha = a) }.toTypedArray()
                drawRect(Brush.horizontalGradient(*g, startX = 0f, endX = size.width))
            }
        },
    )
}
