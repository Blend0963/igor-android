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
