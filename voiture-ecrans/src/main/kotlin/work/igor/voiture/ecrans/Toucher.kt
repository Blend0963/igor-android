package work.igor.voiture.ecrans

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * Le retour du toucher sur l'autoradio (demande de l'utilisateur, 6 décembre) : plus de « carré un peu noir » autour
 * d'une tuile qu'on touche. Sans thème Material, Compose montrait son indication par défaut (un voile noir à 30 % sur
 * tout le rectangle de l'élément touché). À la place : la tuile elle-même s'éclaircit un peu, aux coins arrondis, tant
 * que le doigt est posé (un peu moins quand elle a le focus d'une molette ou d'un bouton physique).
 *
 * Posé une fois pour toute la planche ([Planche]) : toutes les cibles ([cible]) en profitent. Instantané et sans
 * animation : rien à calculer à chaque image sur l'Unisoc.
 */
internal object ToucherIgor : IndicationNodeFactory {
    /** L'éclaircissement quand le doigt est posé, et quand l'élément a le focus. */
    const val PRESSE = 0.10f
    const val FOCUS = 0.06f

    /** L'arrondi du voile : celui des tuiles (14 ; les cartes, à 16, le coupent elles-mêmes). */
    val ARRONDI = 14.dp

    override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1_407

    private class Noeud(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private var alpha = 0f

        override fun onAttach() {
            coroutineScope.launch {
                val presses = mutableListOf<PressInteraction.Press>()
                val focus = mutableListOf<FocusInteraction.Focus>()
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> presses += i
                        is PressInteraction.Release -> presses -= i.press
                        is PressInteraction.Cancel -> presses -= i.press
                        is FocusInteraction.Focus -> focus += i
                        is FocusInteraction.Unfocus -> focus -= i.focus
                    }
                    val a = if (presses.isNotEmpty()) PRESSE else if (focus.isNotEmpty()) FOCUS else 0f
                    if (a != alpha) { alpha = a; invalidateDraw() }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (alpha > 0f) drawRoundRect(Color.White.copy(alpha = alpha), cornerRadius = CornerRadius(ARRONDI.toPx()))
        }
    }
}
