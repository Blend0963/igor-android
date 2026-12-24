package work.igor.voiture.ecrans

import androidx.compose.ui.semantics.SemanticsNode

/** La place qui répond au doigt, en pixels de l'écran : le dessin, et ce que le toucher déborde autour (voir [Planche] : 48 dp réels). */
internal fun SemanticsNode.tropPetite(min: Float): Boolean = touchBoundsInRoot.let { it.width < min || it.height < min }
