package work.igor.telephone.meteo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Le ciel, famille « Doux » du croquis 166 : dégradés, halos, gouttes en larmes ; la variante mini sous 32 dp
 * ([PictosDoux.formes]). Immobile. Rien d'emprunté : les dessins sont ceux du croquis.
 */
@Composable
fun IconeCiel(sorte: SorteCiel, taille: Dp = 28.dp, modifier: Modifier = Modifier) {
    val formes = remember(sorte, PictosDoux.mini(taille.value)) { PictosDoux.formes(sorte, taille.value).map(::prepare) }
    Canvas(modifier.size(taille)) {
        val k = size.minDimension / PictosDoux.COTE
        scale(k, k, pivot = Offset.Zero) { formes.forEach { dessine(it) } }
    }
}

/** Une forme prête à tracer : son chemin (pour un cercle, aucun) et sa boîte, calculés une fois. */
private class FormePrete(val forme: FormeDoux, val chemin: Path?, val boite: Rect)

private fun prepare(f: FormeDoux): FormePrete = when (val t = f.trace) {
    is TraceDoux.Cercle -> FormePrete(f, null, Rect(t.cx - t.r, t.cy - t.r, t.cx + t.r, t.cy + t.r))
    is TraceDoux.Chemin -> PathParser().parsePathString(t.d).toPath().let { FormePrete(f, it, it.getBounds()) }
}

private fun brosse(p: PeintureDoux, b: Rect): Brush = when (p) {
    is PeintureDoux.Uni -> androidx.compose.ui.graphics.SolidColor(Color(p.argb))
    is PeintureDoux.Lineaire -> Brush.linearGradient(
        *p.arrets.map { it.position to Color(it.argb) }.toTypedArray(),
        start = Offset(b.left + p.x1 * b.width, b.top + p.y1 * b.height), end = Offset(b.left + p.x2 * b.width, b.top + p.y2 * b.height),
    )
    is PeintureDoux.Radiale -> Brush.radialGradient(
        *p.arrets.map { it.position to Color(it.argb) }.toTypedArray(),
        center = Offset(b.left + p.cx * b.width, b.top + p.cy * b.height), radius = (p.r * maxOf(b.width, b.height)).coerceAtLeast(0.01f),
    )
}

private fun DrawScope.dessine(fp: FormePrete) {
    val f = fp.forme
    translate(f.tx, f.ty) {
        scale(f.echelle, f.echelle, pivot = Offset.Zero) {
            val trace = f.trace
            f.remplissage?.let { p ->
                val b = brosse(p, fp.boite)
                if (trace is TraceDoux.Cercle) drawCircle(b, trace.r, Offset(trace.cx, trace.cy), alpha = f.opacite)
                else drawPath(fp.chemin!!, b, alpha = f.opacite)
            }
            f.trait?.let { p ->
                val b = brosse(p, fp.boite)
                val s = Stroke(f.epaisseur, cap = StrokeCap.Round, join = StrokeJoin.Round)
                if (trace is TraceDoux.Cercle) drawCircle(b, trace.r, Offset(trace.cx, trace.cy), alpha = f.opacite, style = s)
                else drawPath(fp.chemin!!, b, alpha = f.opacite, style = s)
            }
        }
    }
}
