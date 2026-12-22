package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icons as the site sends them (the drawing of each, 24 × 24): the application carries none. */
val LocalIcons = androidx.compose.runtime.staticCompositionLocalOf<Map<String, String>> { emptyMap() }

private val SAFE = Regex("^[MmLlHhVvCcSsQqTtAaZz0-9eE.,+\\- ]{1,12000}$")

/** A path the site sent, read as a drawing only (letters of a path, digits): anything else is not drawn. */
fun iconPath(d: String?): Path? = d?.takeIf(SAFE::matches)?.let { runCatching { PathParser().parsePathString(it).toPath() }.getOrNull() }

@Composable
fun MdiIcon(name: String?, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val icons = LocalIcons.current
    // Croquis 172 : les icônes de la maison ont leur dessin au trait dans l'application (IconesTrait) ; les autres
    // gardent le dessin que le site envoie.
    val auTrait = remember(name) { IconesTrait.de(name) }
    val path = remember(name, icons) { if (auTrait != null) iconPath(auTrait.trait.ifEmpty { "M0 0" }) else iconPath(name?.let(icons::get)) }
    val plein = remember(name) { auTrait?.plein?.takeIf { it.isNotEmpty() }?.let(::iconPath) }
    // Clipped to its place: a drawing sent with wild coordinates never covers the rest of the screen.
    Canvas(modifier.size(size).clipToBounds()) {
        if (path != null) scale(this.size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (auTrait == null) drawPath(path, tint)
            else {
                drawPath(path, tint, style = Stroke(IconesTrait.LARGEUR, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                if (plein != null) drawPath(plein, tint)
            }
        }
        else drawCircle(tint.copy(alpha = .5f), radius = this.size.minDimension * 0.18f, style = Stroke(this.size.minDimension * 0.08f))
    }
}
