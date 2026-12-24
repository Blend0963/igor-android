package work.igor.voiture.ecrans

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Le passage d'un mode à l'autre de la page Route (demande du propriétaire, 23 déc. 2026) : jamais brusque, et le même
 * partout. Ce qui part s'efface en 150 ms ; ce qui vient paraît en 250 ms, 80 ms plus tard, en montant de 8 points.
 */
object PassageMode {
    const val SORTIE_MS = 150
    const val ENTREE_MS = 250
    const val ATTEND_MS = 80
    const val TOTAL_MS = ATTEND_MS + ENTREE_MS
    val GLISSE = 8.dp

    /** Ce qui part tient d'abord, puis lâche ; ce qui vient monte vite, puis se pose : à deux, l'écran n'est jamais vide. */
    val PART = Easing { it * it }
    val VIENT = Easing { 1f - (1f - it) * (1f - it) }

    fun opaciteSortie(ms: Int): Float = 1f - PART.transform((ms / SORTIE_MS.toFloat()).coerceIn(0f, 1f))
    fun opaciteEntree(ms: Int): Float = VIENT.transform(((ms - ATTEND_MS) / ENTREE_MS.toFloat()).coerceIn(0f, 1f))
}

/**
 * Montre [contenu] pour [valeur], et passe en fondu ([PassageMode]) quand [cle] change ; une même clé met le contenu à jour
 * sur place, sans fondu. Seules l'opacité et la place sont animées, dans une couche graphique : rien n'est recomposé à
 * chaque image. Si la clé change encore pendant le passage, il repart de l'image affichée. Animations réduites : direct.
 */
@Composable
fun <T> FonduModes(valeur: T, cle: (T) -> Any?, modifier: Modifier = Modifier, glisse: Dp = PassageMode.GLISSE, alignement: Alignment = Alignment.TopStart, contenu: @Composable (T) -> Unit) {
    val reduits = work.igor.theme.animationsReduites()
    AnimatedContent(
        valeur, modifier, transitionSpec = { (EnterTransition.None togetherWith ExitTransition.None).using(null) },
        contentAlignment = alignement, contentKey = cle, label = "mode",
    ) { v ->
        val part = transition.animateFloat(
            transitionSpec = {
                if (reduits) snap()
                else if (targetState == EnterExitState.Visible) tween(PassageMode.ENTREE_MS, PassageMode.ATTEND_MS, PassageMode.VIENT)
                else tween(PassageMode.SORTIE_MS, easing = PassageMode.PART)
            }, label = "opacité",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        Box(Modifier.layout { m, c ->
            // La couche déborde de [AIR] de chaque côté : pendant le fondu, les ombres ne sont pas coupées à son bord.
            val a = AIR.roundToPx(); val p = m.measure(c.offset(2 * a, 2 * a))
            layout((p.width - 2 * a).coerceAtLeast(0), (p.height - 2 * a).coerceAtLeast(0)) { p.place(-a, -a) }
        }.graphicsLayer {
            val p = part.value
            if (p < 1f) { alpha = p; if (transition.targetState == EnterExitState.Visible) translationY = glisse.toPx() * (1f - p) }
        }.padding(AIR)) { contenu(v) }
    }
}

private val AIR = 40.dp
