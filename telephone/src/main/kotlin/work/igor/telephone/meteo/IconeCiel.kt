package work.igor.telephone.meteo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.telephone.IgorColors
import kotlin.math.cos
import kotlin.math.sin

/** Le ciel dessiné à la main, dans la palette d'Igor (soleil ambre, nuage pâle, pluie cyan) : aucune icône empruntée. */
@Composable
fun IconeCiel(sorte: SorteCiel, taille: Dp = 28.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val w = size.minDimension
        when (sorte) {
            SorteCiel.SOLEIL -> soleil(Offset(w / 2, w / 2), w * 0.22f)
            SorteCiel.LUNE -> {
                drawCircle(IgorColors.pale, w * 0.3f, Offset(w * 0.5f, w * 0.5f))
                drawCircle(IgorColors.fond, w * 0.26f, Offset(w * 0.64f, w * 0.38f))
            }
            SorteCiel.PEU_NUAGEUX -> { soleil(Offset(w * 0.36f, w * 0.36f), w * 0.15f); nuage(w, 0.12f) }
            SorteCiel.NUAGE -> nuage(w, 0f)
            SorteCiel.BROUILLARD -> for (i in 0..2) {
                val y = w * (0.35f + i * 0.15f)
                drawLine(IgorColors.pale, Offset(w * 0.15f, y), Offset(w * 0.85f, y), w * 0.06f, StrokeCap.Round)
            }
            SorteCiel.PLUIE -> {
                nuage(w, -0.1f)
                for (i in 0..2) {
                    val x = w * (0.32f + i * 0.18f)
                    drawLine(IgorColors.cyan, Offset(x, w * 0.68f), Offset(x - w * 0.06f, w * 0.88f), w * 0.055f, StrokeCap.Round)
                }
            }
            SorteCiel.NEIGE -> {
                nuage(w, -0.1f)
                for (i in 0..2) drawCircle(IgorColors.texte, w * 0.04f, Offset(w * (0.32f + i * 0.18f), w * (0.76f + (i % 2) * 0.08f)))
            }
            SorteCiel.ORAGE -> {
                nuage(w, -0.1f)
                val p = Path().apply {
                    moveTo(w * 0.52f, w * 0.6f); lineTo(w * 0.42f, w * 0.78f); lineTo(w * 0.52f, w * 0.78f); lineTo(w * 0.44f, w * 0.95f)
                }
                drawPath(p, IgorColors.ambre, style = Stroke(w * 0.05f, cap = StrokeCap.Round))
            }
        }
    }
}

private fun DrawScope.soleil(c: Offset, r: Float) {
    drawCircle(IgorColors.ambre, r, c)
    for (i in 0 until 8) {
        val a = Math.PI * i / 4
        val d1 = r * 1.4f
        val d2 = r * 1.85f
        drawLine(IgorColors.ambre, Offset(c.x + (cos(a) * d1).toFloat(), c.y + (sin(a) * d1).toFloat()),
            Offset(c.x + (cos(a) * d2).toFloat(), c.y + (sin(a) * d2).toFloat()), r * 0.28f, StrokeCap.Round)
    }
}

/** Un nuage pâle ; [dy] le remonte (pour la pluie dessous) ou le descend (sous le soleil). */
private fun DrawScope.nuage(w: Float, dy: Float) {
    val y = w * (0.55f + dy)
    drawCircle(IgorColors.pale, w * 0.17f, Offset(w * 0.36f, y))
    drawCircle(IgorColors.pale, w * 0.22f, Offset(w * 0.56f, y - w * 0.07f))
    drawCircle(IgorColors.pale, w * 0.15f, Offset(w * 0.72f, y + w * 0.02f))
    drawRoundRect(IgorColors.pale, Offset(w * 0.2f, y), Size(w * 0.66f, w * 0.17f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
}

/*
 * Le ciel au trait (croquis 172, planche A) : les quatre dessins du croquis (soleil, nuage, pluie, lune) et, dans la
 * même main (grille de 24, bouts ronds), ceux qu'il ne montre pas (éclaircie, brouillard, neige, orage).
 */
private const val NUAGE_HAUT = "M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8z"
private val CIEL_TRAIT: Map<SorteCiel, String> = mapOf(
    SorteCiel.SOLEIL to "M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4",
    SorteCiel.LUNE to "M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2z",
    SorteCiel.NUAGE to "M7 18.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z",
    SorteCiel.PEU_NUAGEUX to "M8.5 19.5a3.8 3.8 0 0 1-.5-7.56A5 5 0 0 1 17.7 12.8a3.4 3.4 0 0 1-.4 6.7zM6.2 8.6A3.6 3.6 0 0 1 12.6 6.4M8.5 2v1.4M3 7.5h1.4M4.6 3.6l1 1M13.4 3.6l-1 1",
    SorteCiel.BROUILLARD to "M4 8.5h16M4 12.5h16M6.5 16.5h11",
    SorteCiel.PLUIE to "${NUAGE_HAUT}M8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5",
    SorteCiel.NEIGE to "${NUAGE_HAUT}M8 19h.01M12 20.5h.01M16 19h.01",
    SorteCiel.ORAGE to "${NUAGE_HAUT}M12.8 17l-2.3 2.8h3l-2 2.7",
)

/** Le ciel au trait, de la couleur [couleur] ; [trait] : l'épaisseur sur la grille de 24 (plus fine pour le grand dessin). */
@Composable
fun IconeCielTrait(sorte: SorteCiel, taille: Dp, couleur: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, trait: Float = 1.9f) {
    val chemin = androidx.compose.runtime.remember(sorte) { work.igor.telephone.iconPath(CIEL_TRAIT[sorte]) }
    Canvas(modifier.size(taille)) {
        if (chemin != null) scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(chemin, couleur, style = Stroke(trait, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
