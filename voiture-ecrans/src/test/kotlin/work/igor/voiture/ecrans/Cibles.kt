package work.igor.voiture.ecrans

import androidx.compose.ui.semantics.SemanticsNode

/** Au bord d'une liste qui défile, une ligne n'est vue qu'en partie : sa taille ne dit rien, elle n'est pas comptée. La place qui répond au doigt, en pixels de l'écran : le dessin, et ce que le toucher déborde autour (voir [Planche] : 48 dp réels). */
internal fun SemanticsNode.tropPetite(min: Float): Boolean = boundsInRoot.height >= size.height - 1f && touchBoundsInRoot.let { it.width < min || it.height < min }
