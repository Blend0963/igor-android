package work.igor.explorer.ecrans.sport.appli

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import work.igor.commun.explorer.TransitionsSport
import work.igor.commun.sport.OngletSport

/** Ce que montre Igor Sport par-dessus la carte : une page, la séance (volet, à droite, ou en pleine page), ou rien. */
enum class SorteEcran { PAGE, CARTE, SEANCE_VOLET, SEANCE_LARGE, SEANCE_PAGE }

/** Un écran d'Igor Sport : en changer est animé (croquis 164, planche D). */
data class EcranSport(val sorte: SorteEcran, val onglet: OngletSport, val vue: VueSeance, val sorties: Boolean, val bilan: Boolean)

/**
 * Le passage d'un écran à l'autre : fondu et léger glissement vers le haut en 300 ms ; animations coupées dans Android,
 * un fondu court seul (TransitionsSport).
 */
fun transitionEcran(reduites: Boolean): ContentTransform {
    val ms = TransitionsSport.dureeEcranMs(reduites)
    val entree = if (TransitionsSport.glisseEcran(reduites)) fadeIn(tween(ms)) + slideInVertically(tween(ms)) { it / 12 } else fadeIn(tween(ms))
    return entree togetherWith fadeOut(tween(ms))
}
