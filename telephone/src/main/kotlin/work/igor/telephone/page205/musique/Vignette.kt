package work.igor.telephone.page205.musique

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.telephone.page205.Traits205
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites
import work.igor.voiture.ecrans.musique.CommandeLecteur

/** Ce que décide un doigt levé de la vignette. */
internal enum class GesteVignette { Rien, Suivant, Precedent, Ranger }

internal object ReglesVignette {
    /** Au-delà de cette part du côté, le geste vaut ; un lancer bref vaut aussi. */
    const val PART = .28f
    const val LANCER_DP = 700f

    /** [dx], [dy] : le chemin du doigt, en parts du côté ; [vx], [vy] : sa vitesse, en points par seconde. */
    fun decide(cote: Boolean, dx: Float, dy: Float, vx: Float, vy: Float): GesteVignette = when {
        cote && (dx < -PART && vx < LANCER_DP || dx < 0 && vx < -LANCER_DP) -> GesteVignette.Suivant
        cote && (dx > PART && vx > -LANCER_DP || dx > 0 && vx > LANCER_DP) -> GesteVignette.Precedent
        !cote && (dy > PART && vy > -LANCER_DP || dy > 0 && vy > LANCER_DP) -> GesteVignette.Ranger
        else -> GesteVignette.Rien
    }
}

/** Le chemin de la page vers le bas, que la vignette conduit ; toute la page la suit. */
internal class Rangement { val y = Animatable(0f); var cote = 1f; val part: Float get() = (y.value / cote).coerceIn(0f, 1f) }

/**
 * La pochette de ce qui joue, en vignette. Glissée à gauche ou à droite : le morceau suivant ou le précédent, dont la
 * pochette arrive à côté ; vers le bas : [onRange], le lecteur se range (null : il n'a pas où). [enHaut] : la page n'est pas défilée ; sinon le geste la remonte.
 */
@Composable
internal fun Vignette(g: Gestes, cote: Dp, rangement: Rangement, onRange: (() -> Unit)?, enHaut: () -> Boolean = { true }) {
    val e = g.e; val portee = rememberCoroutineScope(); val reduites = animationsReduites()
    val x = remember { Animatable(0f) }
    // La pochette du morceau d'avant : elle revient d'elle-même à côté quand on glisse à droite.
    var avant by remember { mutableStateOf<ImageBitmap?>(null) }; var derniere by remember { mutableStateOf(e.pochette) }
    /** Celle qu'un geste vient d'amener, en attendant que le morceau change vraiment. */
    var venue by remember { mutableStateOf<ImageBitmap?>(null) }; var attend by remember { mutableStateOf(false) }
    LaunchedEffect(e.pochette) { if (e.pochette !== derniere) { avant = derniere; derniere = e.pochette; attend = false } }
    LaunchedEffect(attend) { if (attend) { delay(ATTENTE_MS); attend = false } }
    val suivante = e.lecture?.suivants?.firstOrNull()?.let { imageDe(g, it) }
    val ecart = 24.dp
    val geste by rememberUpdatedState { quoi: GesteVignette, largeur: Float ->
        portee.launch {
            if (quoi == GesteVignette.Ranger && onRange != null) { onRange(); return@launch }
            when (quoi) {
                GesteVignette.Suivant, GesteVignette.Precedent -> {
                    val sens = if (quoi == GesteVignette.Suivant) -1 else 1
                    val vient = if (sens < 0) suivante else avant ?: e.pochette
                    g.commande(if (sens < 0) CommandeLecteur.Suivant else CommandeLecteur.Precedent)
                    if (!reduites) x.animateTo(sens * largeur, tween(220, easing = CourbeIgor))
                    venue = vient; attend = true; x.snapTo(0f)
                }
                else -> { launch { x.animateTo(0f, spring(dampingRatio = .8f, stiffness = 400f)) }; rangement.y.animateTo(0f, spring(dampingRatio = .85f, stiffness = 400f)) }
            }
        }
        Unit
    }
    Box(
        Modifier.size(cote).semantics {
            contentDescription = "Pochette"
            customActions = listOfNotNull(
                CustomAccessibilityAction("Morceau suivant") { g.commande(CommandeLecteur.Suivant); true }, CustomAccessibilityAction("Morceau précédent") { g.commande(CommandeLecteur.Precedent); true },
                onRange?.let { f -> CustomAccessibilityAction("Ranger le lecteur") { f(); true } },
            )
        }.pointerInput(cote, onRange != null) {
            val l = size.width.toFloat(); val saut = l + ecart.toPx(); rangement.cote = l
            awaitEachGesture {
                val d = awaitFirstDown(requireUnconsumed = false); var deCote = false
                // Vers le haut, le geste n'est pas pour la vignette : la page défile.
                val pris = awaitTouchSlopOrCancellation(d.id) { c, o -> if (abs(o.x) > abs(o.y)) { deCote = true; c.consume() } else if (o.y > 0 && onRange != null && enHaut()) c.consume() } ?: return@awaitEachGesture
                val v = VelocityTracker(); v.addPointerInputChange(pris); var dx = 0f; var dy = 0f
                val fini = drag(pris.id) { c ->
                    v.addPointerInputChange(c); val p = c.positionChange(); c.consume()
                    if (deCote) { dx = (dx + p.x).coerceIn(-saut, saut); portee.launch { x.snapTo(dx) } } else { dy = (dy + p.y).coerceAtLeast(0f); portee.launch { rangement.y.snapTo(dy) } }
                }
                val q = v.calculateVelocity()
                geste(if (fini) ReglesVignette.decide(deCote, dx / l, dy / l, q.x / density, q.y / density) else GesteVignette.Rien, saut)
            }
        },
    ) {
        @Composable fun Une(image: ImageBitmap?, place: Int) = Pochette(image, Traits205.note, Modifier.fillMaxSize().graphicsLayer {
            val saut = size.width + ecart.toPx(); val ou = x.value + place * saut; translationX = ou
            val loin = (abs(ou) / saut).coerceIn(0f, 1f); scaleX = 1f - .08f * loin; scaleY = scaleX; alpha = if (place != 0 && x.value == 0f) 0f else 1f - .4f * loin
        }, 28.c, 90.c)
        Une(suivante, 1); Une(avant ?: e.pochette, -1)
        Une(if (attend) venue else e.pochette, 0)
    }
}

/** La page suit la vignette vers le bas, et s'efface. */
internal fun Modifier.suitLeRangement(r: Rangement): Modifier = graphicsLayer { translationY = r.y.value; alpha = 1f - .75f * r.part }

private const val ATTENTE_MS = 4_000L
