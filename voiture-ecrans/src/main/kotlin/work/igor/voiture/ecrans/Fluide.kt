package work.igor.voiture.ecrans

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transform

/*
 * La fluidité de l'autoradio (demande de l'utilisateur, 6 décembre, après essai sur le vrai autoradio : un Unisoc lent).
 *
 * - Les barres et les jauges glissent d'une valeur à l'autre au lieu de sauter. La valeur animée est lue dans le dessin
 *   (`drawBehind`, `Canvas`) : chaque image redessine la barre seule, sans recomposer l'écran.
 * - Deux rythmes : ce qui vient du pilote de la route (radar, compte-tours du mode sport, comptes à rebours) change une
 *   fois par seconde, et glisse donc en ligne droite pendant une seconde (pas d'arrêt entre deux valeurs) ; ce qui vient
 *   de l'OBD (régime de la carte de vitesse, jauges de la télémétrie) glisse en un quart de seconde.
 * - L'écran ne se recompose pas à chaque relevé de l'OBD (une dizaine par seconde en KWP2000) : [auPlusToutesLes].
 *
 * Avec « mouvements réduits » (réglage d'Android), Compose rend ces animations instantanées.
 */
object Fluidite {
    /** Ce qui change une fois par seconde (le pilote de la route) : glisse sur toute la seconde, en ligne droite. */
    const val SUIVI_MS = 1_000

    /** Ce qui vient de l'OBD : un glissé court. */
    const val COURT_MS = 250

    /** L'écran redessine l'état de la voiture au plus quatre fois par seconde (les barres glissent entre deux). */
    const val ECRAN_MS = 250L
}

/** Une valeur qui suit [cible] en [ms] : en ligne droite pour le rythme d'une seconde, adoucie pour les glissés courts. */
@Composable
fun suit(cible: Float, ms: Int = Fluidite.SUIVI_MS, nom: String = "valeur"): State<Float> =
    animateFloatAsState(cible, tween(ms, easing = if (ms >= Fluidite.SUIVI_MS) LinearEasing else FastOutSlowInEasing), label = nom)

/**
 * Une barre de progression : le fond [fond], la part [part] (0 à 1) de [k] qui glisse en [ms]. [rayon] : l'arrondi de
 * la piste (la part est coupée par la piste, comme avant) ; [rayonPart] : l'arrondi propre de la part, s'il y en a un.
 */
@Composable
fun BarreFluide(
    part: Float, k: Color, modifier: Modifier, fond: Color = work.igor.theme.Matiere.Igor.creux, rayon: Dp = 2.dp, rayonPart: Dp = 0.dp,
    ms: Int = Fluidite.SUIVI_MS,
) {
    val p = suit(part.coerceIn(0f, 1f), ms, "barre")
    Box(
        modifier.clip(RoundedCornerShape(rayon)).background(fond).drawBehind {
            val w = size.width * p.value.coerceIn(0f, 1f)
            if (w <= 0f) return@drawBehind
            if (rayonPart > 0.dp) drawRoundRect(k, size = Size(w, size.height), cornerRadius = CornerRadius(rayonPart.toPx()))
            else drawRect(k, size = Size(w, size.height))
        },
    )
}

/**
 * Au plus une valeur toutes les [ms] : la première tout de suite, puis la plus récente à chaque pas (la dernière n'est
 * jamais perdue). Pour que l'écran ne se recompose pas à chaque relevé de l'OBD.
 */
fun <T> Flow<T>.auPlusToutesLes(ms: Long): Flow<T> = conflate().transform {
    emit(it)
    delay(ms)
}
