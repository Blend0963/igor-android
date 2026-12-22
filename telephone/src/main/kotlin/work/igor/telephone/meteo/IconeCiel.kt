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

/*
 * Le ciel au trait (croquis 172, planche A) : les quatre dessins du croquis (soleil, nuage, pluie, lune) et, dans la
 * même main (grille de 24, bouts ronds), ceux qu'il ne montre pas (éclaircie, brouillard, neige, orage). C'est le
 * dessin de l'écran Météo et des pièces du fil ; la famille « Doux » ([IconeCiel], croquis 166) reste celle du widget.
 */
private const val NUAGE_HAUT = "M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8z"
private const val NUAGE_BAS = "M8.5 19.5a3.8 3.8 0 0 1-.5-7.56A5 5 0 0 1 17.7 12.8a3.4 3.4 0 0 1-.4 6.7z"

/** Le tracé d'un ciel. Les quatorze ciels de main (croquis 166) ont chacun le leur : aucun ne reste sans dessin. */
private fun cielTrait(s: SorteCiel): String = when (s) {
    SorteCiel.SOLEIL -> "M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4"
    SorteCiel.LUNE -> "M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2z"
    SorteCiel.NUAGE -> "M7 18.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z"
    SorteCiel.PEU_NUAGEUX -> "${NUAGE_BAS}M6.2 8.6A3.6 3.6 0 0 1 12.6 6.4M8.5 2v1.4M3 7.5h1.4M4.6 3.6l1 1M13.4 3.6l-1 1"
    // La nuit, l'éclaircie montre un croissant (le même que la lune, en petit) au lieu du soleil.
    SorteCiel.PEU_NUAGEUX_NUIT -> "${NUAGE_BAS}M10.36 7.42A3.36 3.36 0 0 1 6.08 3.14a3.36 3.36 0 1 0 4.28 4.28z"
    SorteCiel.BROUILLARD -> "M4 8.5h16M4 12.5h16M6.5 16.5h11"
    // La bruine : deux gouttes courtes ; la pluie : trois ; la forte pluie : quatre, longues.
    SorteCiel.BRUINE -> "${NUAGE_HAUT}M10 18.5l-0.5 1.3M14.5 18.5l-0.5 1.3"
    SorteCiel.PLUIE -> "${NUAGE_HAUT}M8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5"
    SorteCiel.FORTE_PLUIE -> "${NUAGE_HAUT}M7.5 18l-1.4 3.5M11 18l-1.4 3.5M14.5 18l-1.4 3.5M18 18l-1.4 3.5"
    SorteCiel.PLUIE_NEIGE -> "${NUAGE_HAUT}M8.5 18.5l-1 2.5M16.5 18.5l-1 2.5M12 20h.01"
    SorteCiel.NEIGE -> "${NUAGE_HAUT}M8 19h.01M12 20.5h.01M16 19h.01"
    // La grêle : trois grêlons ronds, au trait.
    SorteCiel.GRELE -> "${NUAGE_HAUT}M7.1 19.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0zM11.1 21a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0zM15.1 19.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0z"
    SorteCiel.ORAGE -> "${NUAGE_HAUT}M12.8 17l-2.3 2.8h3l-2 2.7"
    SorteCiel.VENT -> "M3 9h10.5a2.5 2.5 0 1 0 -2.5 -2.5M3 13h15a2.5 2.5 0 1 1 -2.5 2.5M3 17h7"
}

/** Les ciels qui mouillent (pluie, neige, grêle, orage) : dessinés en bleu sur l'écran Météo et dans les pièces du fil. */
fun SorteCiel.mouille(): Boolean = when (this) {
    SorteCiel.BRUINE, SorteCiel.PLUIE, SorteCiel.FORTE_PLUIE, SorteCiel.PLUIE_NEIGE, SorteCiel.NEIGE, SorteCiel.GRELE, SorteCiel.ORAGE -> true
    else -> false
}

/** Le ciel au trait, de la couleur [couleur] ; [trait] : l'épaisseur sur la grille de 24 (plus fine pour le grand dessin). */
@Composable
fun IconeCielTrait(sorte: SorteCiel, taille: Dp, couleur: Color, modifier: Modifier = Modifier, trait: Float = 1.9f) {
    val chemin = remember(sorte) { work.igor.telephone.iconPath(cielTrait(sorte)) }
    Canvas(modifier.size(taille)) {
        if (chemin != null) scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(chemin, couleur, style = Stroke(trait, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
