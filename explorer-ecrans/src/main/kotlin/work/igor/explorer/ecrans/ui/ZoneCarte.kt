package work.igor.explorer.ecrans.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import work.igor.explorer.ecrans.carte.ObstaclesCarte
import work.igor.explorer.ecrans.carte.RectDp

/*
 * Ce que la mise en page dit à la carte (capture du 10 décembre 2026) : où est la carte, et ce qui la masque. Le zoom de
 * jonction cadre la voiture et le carrefour dans le reste (carte/CadrageJonction.kt), quel que soit l'écran : Fold plié
 * ou déplié, autoradio. Mesuré dans le repère de la fenêtre, en dp.
 */

/** La carte occupe ce morceau de l'écran. */
fun Modifier.carteIci(o: ObstaclesCarte): Modifier = composed {
    val d = LocalDensity.current.density
    DisposableEffect(o) { onDispose { o.carte(null) } }
    onGloballyPositioned { c -> val b = c.boundsInWindow(); o.carte(RectDp(b.left / d.toDouble(), b.top / d.toDouble(), b.right / d.toDouble(), b.bottom / d.toDouble())) }
}

/** Ce morceau de l'interface masque la carte (tant qu'il est à l'écran), sous le nom [cle]. */
fun Modifier.masqueLaCarte(o: ObstaclesCarte, cle: String): Modifier = composed {
    val d = LocalDensity.current.density
    DisposableEffect(o, cle) { onDispose { o.retire(cle) } }
    onGloballyPositioned { c -> val b = c.boundsInWindow(); o.pose(cle, RectDp(b.left / d.toDouble(), b.top / d.toDouble(), b.right / d.toDouble(), b.bottom / d.toDouble())) }
}
