package work.igor.voiture.ecrans

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.dp
import work.igor.theme.AppuiIgor

/*
 * Le retour du toucher sur l'autoradio (demande de l'utilisateur, 6 décembre) : plus de « carré un peu noir » autour
 * d'une tuile qu'on touche. Sans thème Material, Compose montrait son indication par défaut (un voile noir à 30 % sur
 * tout le rectangle de l'élément touché). À la place, l'appui commun ([AppuiIgor], croquis 176) : la pièce s'enfonce et se
 * creuse, sans le rebond (« même effet, sans le rebond »), et sans vibration (pas de vibreur). Seul le focus d'une molette
 * ou d'un bouton physique, qui n'enfonce rien, l'éclaircit un peu, aux coins arrondis.
 *
 * Posé une fois pour toute la planche ([Planche]) : toutes les cibles ([cible]) en profitent. Au repos, rien n'est calculé
 * ni redessiné sur l'Unisoc.
 */
internal object ToucherIgor : IndicationNodeFactory {
    /** L'éclaircissement quand l'élément a le focus. */
    const val FOCUS = 0.06f

    /** L'arrondi du voile : celui des tuiles (14 ; les cartes, à 16, le coupent elles-mêmes). */
    val ARRONDI = 14.dp

    override fun create(interactionSource: InteractionSource): DelegatableNode = AppuiIgor.avecFocus(interactionSource, FOCUS, ARRONDI)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1_407
}
