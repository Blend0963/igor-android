package work.igor.telephone.page205

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import work.igor.telephone.READING
import work.igor.telephone.cards.LocalCardsShown
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites

/*
 * ===== Ce qui s'ouvre par-dessus une page du socle =====
 *
 * Une page ne tient que la place entre les onglets et la barre. Ce qu'elle ouvre se dessine tout en haut, dans [HoteDessus] :
 *     ParDessus { Feuille(…) { … } }              une feuille, par-dessus la barre du bas
 *     ParDessus(plein = true) { EcranEntier { … } }  un écran entier (une note, un fil) : la page, les onglets et la barre s'effacent
 * Hors du socle (la tablette, une capture d'une vue seule), le contenu se dessine sur place, comme avant.
 */

class DessusSocle {
    internal var feuille by mutableStateOf<Ouvert?>(null)
    internal var entier by mutableStateOf<Ouvert?>(null)
    internal class Ouvert(val qui: Any, val contenu: @Composable () -> Unit)
}

/** Où s'ouvre ce qui passe par-dessus ; null : on n'est pas dans le socle du téléphone. */
val LocalDessusSocle = staticCompositionLocalOf<DessusSocle?> { null }

/** Est-on dans une page du téléphone (croquis 205) ? Sinon les écrans gardent leur dessin d'avant. */
val dansLeSocle: Boolean @Composable get() = LocalDessusSocle.current != null

@Composable
fun ParDessus(plein: Boolean = false, contenu: @Composable () -> Unit) {
    val hote = LocalDessusSocle.current ?: return contenu()
    // Une page qu'on ne regarde plus garde ce qu'elle a d'ouvert, sans le montrer par-dessus une autre.
    if (!LocalCardsShown.current) return
    val qui = remember { Any() }
    SideEffect { val o = DessusSocle.Ouvert(qui, contenu); if (plein) hote.entier = o else hote.feuille = o }
    DisposableEffect(hote) { onDispose { if (hote.entier?.qui === qui) hote.entier = null; if (hote.feuille?.qui === qui) hote.feuille = null } }
}

/** L'écran sous l'hôte : [sous] (les pages, les onglets, la barre) s'efface quand un écran entier est ouvert. */
@Composable
internal fun BoxScope.HoteDessus(hote: DessusSocle, sous: @Composable BoxScope.() -> Unit) {
    val fige = LocalInspectionMode.current || animationsReduites()
    val ouvert = hote.entier != null
    val part = animateFloatAsState(if (ouvert) 0f else 1f, if (fige) tween(0) else tween(260, easing = CourbeIgor), label = "sous")
    Box(
        Modifier.matchParentSize().graphicsLayer { alpha = part.value; clip = false }.then(if (ouvert) Modifier.clearAndSetSemantics {} else Modifier),
        content = sous,
    )
    AnimatedContent(
        hote.entier, contentKey = { it?.qui }, label = "entier", modifier = Modifier.matchParentSize(),
        transitionSpec = {
            if (fige) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
            else (fadeIn(tween(300)) + slideInVertically(tween(320, easing = CourbeIgor)) { it / 24 } togetherWith fadeOut(tween(220))).using(SizeTransform(clip = false))
        },
    ) { o -> if (o != null) Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) {}) { Dernier(o, hote.entier) } }
    AnimatedContent(
        hote.feuille, contentKey = { it?.qui }, label = "feuille", modifier = Modifier.matchParentSize(),
        transitionSpec = {
            if (fige) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
            else (fadeIn(tween(220)) + slideInVertically(tween(320, easing = CourbeIgor)) { it / 6 } togetherWith fadeOut(tween(200)) + slideOutVertically(tween(260, easing = CourbeIgor)) { it / 6 }).using(SizeTransform(clip = false))
        },
    ) { o -> if (o != null) Dernier(o, hote.feuille) }
}

/** Le contenu le plus récent de celui qui est ouvert (il change à chaque lettre tapée) ; celui d'avant pendant qu'il s'en va. */
@Composable
private fun Dernier(depart: DessusSocle.Ouvert, courant: DessusSocle.Ouvert?) {
    var garde by remember { mutableStateOf(depart) }
    if (courant != null && courant.qui === depart.qui && courant !== garde) garde = courant
    garde.contenu()
}

/** Un écran entier d'avant le croquis (une note, un fil, une nuit) : entre les barres d'Android, à la largeur de lecture. */
@Composable
fun EcranEntier(contenu: @Composable () -> Unit) = Box(Modifier.fillMaxSize().margeHaut().margeBas(), contentAlignment = Alignment.TopCenter) {
    Box(Modifier.widthIn(max = READING).fillMaxSize()) { contenu() }
}
