package work.igor.telephone.page205.musique

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.PI
import kotlin.math.cos
import work.igor.theme.animationsReduites
import work.igor.voiture.ecrans.musique.EtatMusique

/**
 * La couleur de la pochette vit derrière la page : une lueur à elle en haut à gauche, une de la pochette suivante en bas à
 * droite, qui dérivent lentement tant que la musique joue ([anime]). Immobiles si Android demande de réduire les animations.
 */
@Composable
internal fun FondVivant(e: EtatMusique, anime: Boolean) {
    val reduites = LocalInspectionMode.current || animationsReduites()
    val suivante = e.lecture?.suivants?.firstOrNull()?.image?.let { e.images[it] }
    val voulue2 = remember(suivante, e.teinte) { suivante?.let { runCatching { EtatMusique.couleurDe(it) }.getOrNull() } ?: e.teinte }
    val un by animateColorAsState(e.teinte ?: Color.Transparent, if (reduites) snap() else tween(1_600), label = "lueur")
    val deux by animateColorAsState(voulue2 ?: Color.Transparent, if (reduites) snap() else tween(1_600), label = "lueur suivante")
    var t by remember { mutableFloatStateOf(0f) }
    if (anime && !reduites) LaunchedEffect(Unit) { var avant = 0L; while (true) withFrameNanos { n -> if (avant != 0L) t += ((n - avant) / 1e9f).coerceAtMost(.1f); avant = n } }
    Canvas(Modifier.fillMaxSize()) {
        // Un aller et retour en 34 s pour l'une, en 46 s et à contresens pour l'autre.
        val a = (1 - cos(t * 2 * PI.toFloat() / 34)) / 2; val b = (1 + cos(t * 2 * PI.toFloat() / 46)) / 2
        lueur(un, .55f, .28f, .195f, .4f, .275f, a); lueur(deux, .32f, .79f, .81f, .35f, .25f, b)
    }
}

/** Une ellipse floue : son milieu, ses demi-axes (en parts de l'écran) et sa part [k] du trajet. */
private fun DrawScope.lueur(c: Color, force: Float, x: Float, y: Float, rx: Float, ry: Float, k: Float) {
    if (c.alpha == 0f) return
    val flou = size.width * .17f; val g = 1f + .25f * k
    val a = rx * size.width * g + flou; val h = ry * size.height * g + flou
    val m = Offset(size.width * (x + rx * 2 * (-.08f + .22f * k)), size.height * (y + ry * 2 * (-.06f + .18f * k)))
    val f = force * c.alpha
    scale(1f, h / a, m) { drawCircle(Brush.radialGradient(*(0..12).map { val u = it / 12f; val s = ((u - .25f) / .75f).coerceIn(0f, 1f); u to c.copy(alpha = f * (1f - s * s * (3 - 2 * s))) }.toTypedArray(), center = m, radius = a), a, m) }
}
