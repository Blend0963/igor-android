package work.igor.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import work.igor.commun.theme.Mouvement

/*
 * L'appui d'Igor (croquis 176 : « ce qu'on touche s'enfonce »), pour TOUTE l'application.
 *
 * Retour du 23 décembre 2026 : un rectangle sombre apparaissait sous le doigt (un onglet de la barre d'Explorer, le bouton
 * « Ajouter » du casier, dont il débordait). Sans thème Material, Compose montre son indication par défaut : un voile noir
 * à 30 % sur tout le rectangle de l'élément touché, quelle que soit sa forme. À la place, une seule indication, posée une
 * fois en haut de chaque application ([SocleIgor]) : la pièce touchée s'enfonce (elle rétrécit à 97 % en 120 ms, puis
 * ressort en 220 ms avec un léger rebond). Elle ne peint RIEN : aucun voile, aucun rectangle, aucun pixel hors de la forme.
 */
object AppuiIgor : IndicationNodeFactory {
    /** La taille de la pièce sous le doigt, et celle du rebond quand elle ressort. */
    const val ENFONCE = 0.97f
    const val REBOND = 1.02f

    override fun create(interactionSource: InteractionSource): DelegatableNode = Noeud(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1_760

    private class Noeud(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        private val echelle = Animatable(1f)
        private var enCours: Job? = null

        override fun onAttach() {
            coroutineScope.launch {
                val presses = mutableListOf<PressInteraction.Press>()
                source.interactions.collect { i ->
                    val avant = presses.isNotEmpty()
                    when (i) {
                        is PressInteraction.Press -> presses += i
                        is PressInteraction.Release -> presses -= i.press
                        is PressInteraction.Cancel -> presses -= i.press
                    }
                    val presse = presses.isNotEmpty()
                    if (presse != avant) {
                        enCours?.cancel()
                        // « Supprimer les animations » (réglage d'Android) : la pièce est enfoncée ou ne l'est pas, sans mouvement.
                        val fige = currentValueOf(LocalAnimationsReduites) ?: animationsSupprimees(currentValueOf(LocalContext))
                        enCours = coroutineScope.launch {
                            if (fige) echelle.snapTo(if (presse) ENFONCE else 1f)
                            else if (presse) echelle.animateTo(ENFONCE, mouvement(Mouvement.APPUI_MS))
                            else {
                                // Un toucher bref : la pièce finit de s'enfoncer avant de ressortir, sinon on ne verrait rien.
                                echelle.animateTo(ENFONCE, mouvement(Mouvement.APPUI_MS))
                                echelle.animateTo(REBOND, mouvement(Mouvement.APPUI_MS))
                                echelle.animateTo(1f, mouvement(Mouvement.ETAT_MS))
                            }
                        }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            val e = echelle.value
            if (e == 1f) drawContent() else scale(e, e, center) { this@draw.drawContent() }
        }
    }
}

/**
 * Le socle d'une application d'Igor : ce qui vaut pour tous ses écrans, posé une fois autour du contenu de chaque
 * activité. L'appui ([AppuiIgor]) et les lueurs vivantes du fond ([FondVivant]) ; les fenêtres et les feuilles ouvertes
 * dedans en héritent.
 */
@Composable
fun SocleIgor(contenu: @Composable () -> Unit) = CompositionLocalProvider(LocalIndication provides AppuiIgor) { FondVivant(contenu) }
