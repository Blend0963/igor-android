package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Les ombres d'Explorer, dessinées sans flou (ni Modifier.blur, ni RenderEffect) : la méthode du socle
 * (theme-ecrans, `ombrePortee`, qui y est privée) reprise ici. Des dégradés, pas des paliers empilés : chaque point
 * n'est peint qu'une fois, à son alpha entier, et aucune marche ne se voit, même sur une carte de jour.
 */

/** La part d'une ombre gaussienne encore présente à la distance [d] de son bord (écart-type [sigma]) : 1 dedans, 0,5 au bord, 0 loin. */
private fun partOmbre(d: Float, sigma: Float): Float {
    val x = d / (sigma * 1.41421356f); val ax = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * ax)
    val erf = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * kotlin.math.exp(-ax * ax)
    return 0.5f * (1f - if (x >= 0f) erf else -erf)
}

/**
 * Une ombre de CSS (« dx dy flou étalement couleur ») en dégradés : quatre bords droits, quatre coins ronds, un cœur
 * plein, sur une cloche de Gauss d'écart-type flou / 2. [etalement] négatif : l'ombre part d'une forme rentrée
 * d'autant, et une forme devenue plus petite que son flou n'atteint jamais la pleine ombre — sous un bouton de 50 dp
 * (« 0 16px 30px -14px » : 22 dp de côté, flou 30) il en reste un quart, comme sous un vrai flou.
 */
internal fun DrawScope.ombreEnDegrades(c: Color, dy: Float, flou: Float, etalement: Float, rayon: Float, dx: Float = 0f) {
    val retrait = -etalement
    val x0 = kotlin.math.round(dx + retrait); val y0 = kotlin.math.round(dy + retrait)
    val x1 = kotlin.math.round(dx + size.width - retrait); val y1 = kotlin.math.round(dy + size.height - retrait)
    if (x1 <= x0 || y1 <= y0) return
    val demi = minOf(x1 - x0, y1 - y0) / 2f
    val f = kotlin.math.round(flou.coerceAtLeast(1f))
    val sigma = f / 2
    // Le flou arrondit les coins : la bande fondue rentre du plus grand des deux, rayon ou flou, sans passer le milieu.
    val m = kotlin.math.floor(maxOf(rayon - retrait, f).coerceAtMost(demi)).coerceAtLeast(0f)
    // Une forme plus petite que son flou n'atteint jamais la pleine ombre. Le long de son petit côté, le fondu est
    // celui d'une bande floutée (ses deux bords comptent) ; son grand côté l'affaiblit s'il est court lui aussi. Pour
    // un carré (un bouton rond) comme pour une grande plaque, c'est le calcul exact le long des axes.
    fun plein(demiCote: Float) = 1f - 2f * partOmbre(demiCote, sigma)
    val force = c.alpha * plein(maxOf(x1 - x0, y1 - y0) / 2f)
    val n = 18
    val arrets = Array(n + 1) { i ->
        val d = -m + (m + f) * i / n
        (i.toFloat() / n) to c.copy(alpha = if (i == n) 0f else (force * (partOmbre(d, sigma) - partOmbre(d + 2 * demi, sigma))).coerceIn(0f, 1f))
    }
    val ix0 = x0 + m; val iy0 = y0 + m; val ix1 = x1 - m; val iy1 = y1 - m
    val t = m + f
    if (ix1 > ix0 && iy1 > iy0) drawRect(arrets[0].second, Offset(ix0, iy0), Size(ix1 - ix0, iy1 - iy0))
    if (ix1 > ix0) {
        drawRect(Brush.verticalGradient(*arrets, startY = iy0, endY = iy0 - t), Offset(ix0, iy0 - t), Size(ix1 - ix0, t))
        drawRect(Brush.verticalGradient(*arrets, startY = iy1, endY = iy1 + t), Offset(ix0, iy1), Size(ix1 - ix0, t))
    }
    if (iy1 > iy0) {
        drawRect(Brush.horizontalGradient(*arrets, startX = ix0, endX = ix0 - t), Offset(ix0 - t, iy0), Size(t, iy1 - iy0))
        drawRect(Brush.horizontalGradient(*arrets, startX = ix1, endX = ix1 + t), Offset(ix1, iy0), Size(t, iy1 - iy0))
    }
    for ((cx, gx) in listOf(ix0 to ix0 - t, ix1 to ix1)) for ((cy, gy) in listOf(iy0 to iy0 - t, iy1 to iy1))
        drawRect(Brush.radialGradient(*arrets, center = Offset(cx, cy), radius = t), Offset(gx, gy), Size(t, t))
}

/**
 * Le relief d'une tuile translucide (« e-tu on », « e-rt on » : 6 6 14 noir à 52 %, −5 −5 12 blanc à 7 %), dessiné
 * HORS de la forme seulement, comme une ombre de CSS : la tuile choisie s'éclaire sans perdre son relief, et rien ne
 * se voit à travers elle.
 */
fun Modifier.reliefDehors(rayon: Dp): Modifier = drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    // Les petites pièces ont des ombres plus courtes que les cartes (comme le relief du socle).
    val k = (size.minDimension / 64.dp.toPx()).coerceIn(0.45f, 1f)
    val forme = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
    clipPath(forme, ClipOp.Difference) {
        ombreEnDegrades(Color.Black.copy(alpha = 0.52f), 6.dp.toPx() * k, 14.dp.toPx() * k, 0f, r, dx = 6.dp.toPx() * k)
        ombreEnDegrades(Color.White.copy(alpha = 0.07f), -5.dp.toPx() * k, 12.dp.toPx() * k, 0f, r, dx = -5.dp.toPx() * k)
    }
}

/**
 * Une cible tactile arrondie qui ne rogne pas ce qu'elle porte : seule l'onde de l'appui est découpée à [forme]. Un
 * relief posé dedans (le bouton « + » d'une ligne) déborde de la cible sans être coupé, ce que `clip().clickable()`
 * ne permet pas. Les mots du contenu restent ceux de la cible pour la lecture d'écran.
 */
@Composable
fun CibleArrondie(
    forme: Shape, modifier: Modifier = Modifier, actif: Boolean = true, role: Role = Role.Button, dit: String? = null,
    contentAlignment: Alignment = Alignment.TopStart, onClick: () -> Unit, contenu: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(modifier.clickable(interactionSource = source, indication = null, enabled = actif, onClickLabel = dit, role = role, onClick = onClick), contentAlignment = contentAlignment) {
        Box(Modifier.matchParentSize().clip(forme).indication(source, LocalIndication.current))
        contenu()
    }
}

/** Un rond pour [CibleArrondie]. */
internal val Rond: Shape = RoundedCornerShape(50)
