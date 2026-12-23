package work.igor.theme

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import work.igor.commun.theme.Mouvement

/** La courbe unique du croquis 176 : départ vif, arrivée douce. */
val CourbeIgor = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** Le réglage « supprimer les animations » d'Android (l'échelle des animations à zéro), lu dans [ctx]. */
fun animationsSupprimees(ctx: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f

/** Impose la réponse de [animationsReduites] (les essais, les captures) ; null : le réglage d'Android. */
val LocalAnimationsReduites = androidx.compose.runtime.compositionLocalOf<Boolean?> { null }

/** Vrai quand Android demande de réduire les animations (échelle des animations à zéro) : tout devient un fondu court. */
@Composable
fun animationsReduites(): Boolean {
    LocalAnimationsReduites.current?.let { return it }
    val ctx = LocalContext.current
    return remember(ctx) { animationsSupprimees(ctx) }
}

/** Une animation d'Igor de [ms] millisecondes (une des durées de [Mouvement]), sur [CourbeIgor]. */
fun <T> mouvement(ms: Int, reduit: Boolean = false): AnimationSpec<T> = tween(Mouvement.duree(ms, reduit), easing = CourbeIgor)

/**
 * Le retour haptique d'Igor : de petites vibrations fournies par Android, sans permission. Elles suivent le réglage
 * « vibration au toucher » du système et ne font rien sur un appareil sans vibreur (l'autoradio). Jamais décoratives :
 * chacune répond à un geste ou confirme un résultat.
 */
class Retour(private val vue: View) {
    private fun joue(constante: Int) { runCatching { vue.performHapticFeedback(constante) } }

    /** Un appui sur un bouton, une tuile, un onglet. */
    fun appui() = joue(HapticFeedbackConstants.VIRTUAL_KEY)
    /** Un appui long qui vient d'être reconnu (la feuille d'options s'ouvre). */
    fun appuiLong() = joue(HapticFeedbackConstants.LONG_PRESS)
    /** Un cran d'un curseur ou d'une roue, sous le doigt. */
    fun cran() = joue(if (Build.VERSION.SDK_INT >= 27) HapticFeedbackConstants.TEXT_HANDLE_MOVE else HapticFeedbackConstants.CLOCK_TICK)
    /** La butée d'un curseur, ou un interrupteur qui arrive au bout de sa course. */
    fun bascule() = joue(HapticFeedbackConstants.CLOCK_TICK)
    /** La maison a confirmé (l'état demandé est arrivé) ou une action importante est faite. */
    fun confirme() = joue(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    /** Refus : code faux, ordre refusé. Rien avant Android 11, plutôt qu'une vibration qui dirait « oui ». */
    fun refus() { if (Build.VERSION.SDK_INT >= 30) joue(HapticFeedbackConstants.REJECT) }

    /** Le curseur est passé de [avant] à [apres] (de 0 à 1) : un cran s'il en a franchi un, la butée s'il y arrive. */
    fun curseur(avant: Float, apres: Float, pas: Float = 0.1f) {
        if (Mouvement.buteeAtteinte(avant, apres)) bascule() else if (Mouvement.cranFranchi(avant, apres, pas)) cran()
    }
}

/** Le retour haptique de l'écran en cours. */
@Composable
fun retour(): Retour { val vue = LocalView.current; return remember(vue) { Retour(vue) } }

/**
 * L'appui du croquis 176 : tant que le doigt est posé ([source] est celle du `clickable`), la pièce s'enfonce (elle
 * rétrécit à 97 % en 120 ms) ; au relâcher elle ressort en 220 ms, avec un léger rebond sauf si [rebond] est faux
 * (autoradio) ou si les animations sont réduites. Avec [vibre], une petite vibration marque le début de l'appui.
 */
fun Modifier.appui(source: InteractionSource, rebond: Boolean = true, vibre: Boolean = true): Modifier = composed {
    val presse by source.collectIsPressedAsState()
    val reduit = animationsReduites()
    val retour = retour()
    val echelle = remember { Animatable(1f) }
    LaunchedEffect(presse) {
        if (presse) {
            if (vibre) retour.appui()
            echelle.animateTo(0.97f, mouvement(Mouvement.APPUI_MS, reduit))
        } else if (echelle.value != 1f) {
            if (rebond && !reduit) echelle.animateTo(1.02f, mouvement(Mouvement.APPUI_MS))
            echelle.animateTo(1f, mouvement(Mouvement.ETAT_MS, reduit))
        }
    }
    graphicsLayer { scaleX = echelle.value; scaleY = echelle.value }
}
