package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import work.igor.theme.fondIgor

/**
 * Ce que l'autoradio montre VRAIMENT quand on touche « Parler à Igor » (croquis 170, 175 C3 et C4, 176) : la zone du bas
 * ([ZoneParler]), ici seule sur le fond de l'autoradio. L'ancien écran plein ([EcranParler], grand œil sur fond prune)
 * n'est plus appelé par l'application ; les captures de l'écoute, de Deezer, des pièces et de la destination à la voix
 * le montraient encore (retour du 22 déc. 2026) : elles montrent désormais la forme réelle, avec les mêmes états.
 */
@Composable
fun ZoneParlerSeule(
    etat: EtatParler, heure: String, onArreter: () -> Unit, mouvementsReduits: Boolean = false,
    fermeture: Boolean = false, onFermeture: () -> Unit = {}, modifier: Modifier = Modifier,
    onDeezer: (String) -> Unit = {}, onPiece: (GesteRoulant) -> Unit = {}, onEnvoyer: () -> Unit = {},
    musiqueJouait: Boolean = false, onMusique: () -> Unit = {},
) = Box(Modifier.fillMaxSize().fondIgor(autoradio = true)) {
    ZoneParler(etat, heure, onArreter, mouvementsReduits, fermeture, onFermeture, modifier, onDeezer, onPiece, onEnvoyer, musiqueJouait, onMusique)
}
