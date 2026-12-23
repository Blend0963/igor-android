package work.igor.voiture.ecrans.parler

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import work.igor.voiture.ecrans.Couleurs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * Croquis 83, proposition 1 (choix de l'utilisateur, 6 décembre 2026) : pendant l'écoute, une courbe lisse suit la
 * voix ; quand Igor écoute un morceau, la pupille devient un disque qui tourne et la courbe se casse en barres rouges
 * d'égaliseur. Partagé par le volet du téléphone et l'écran « Parler » de l'autoradio. Léger : le disque tourne par sa
 * couche (rien n'est redessiné), la courbe et les barres ne se redessinent qu'à chaque mesure du micro (10 par seconde).
 */

/** Le clair des traits (le reflet du disque, la courbe de la voix). */
val CLAIR = Color(0xFFF0ECE4)

/**
 * Le disque : l'anneau de l'œil, une petite pupille, deux sillons et un reflet clair qui tourne. [tourne] : faux pour
 * une image arrêtée (la réponse, les mouvements réduits).
 */
@Composable
fun DisqueMusique(taille: Dp, tourne: Boolean = true, modifier: Modifier = Modifier) {
    val fixe = LocalInspectionMode.current || !tourne
    val t = rememberInfiniteTransition(label = "disque")
    val angle = t.animateFloat(0f, 360f, infiniteRepeatable(tween(2_800, easing = LinearEasing), RepeatMode.Restart), label = "tour")
    Canvas(modifier.size(taille).graphicsLayer { rotationZ = if (fixe) 30f else angle.value }) {
        val d = size.minDimension
        val c = center
        drawCircle(Couleurs.rouge, radius = d * 105f / 256f, center = c, style = Stroke(d * 36f / 256f))
        drawCircle(Couleurs.rouge, radius = d * 0.045f, center = c)
        drawCircle(Couleurs.rouge, radius = d * 0.22f, center = c, style = Stroke(maxOf(1.5f, d * 0.022f)))
        drawCircle(Couleurs.rouge.copy(alpha = 0.5f), radius = d * 0.16f, center = c, style = Stroke(maxOf(1f, d * 0.014f)))
        val r = d * 0.22f
        drawArc(
            CLAIR, -90f, 52f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r),
            style = Stroke(maxOf(1.6f, d * 0.024f), cap = StrokeCap.Round),
        )
    }
}

/** La hauteur (0 à 1) de la barre [i] pour un niveau [niveau] et la mesure [tick] : des bandes qui dansent. */
fun bandeEgaliseur(niveau: Float, tick: Int, i: Int): Float {
    val ph = tick * (0.9f + i * 0.37f) + i * 2.1f
    return (niveau.coerceIn(0f, 1f) * (0.45f + 0.55f * abs(sin(ph)))).coerceIn(0f, 1f)
}

/** L'égaliseur : [barres] barres rouges centrées, qui suivent le niveau du micro ([niveau], [tick]). */
@Composable
fun Egaliseur(niveau: Float, tick: Int, largeur: Dp, hauteur: Dp, barres: Int = 13, couleur: Color = Couleurs.rouge, modifier: Modifier = Modifier) {
    // Un plancher : même une musique douce fait bouger les barres un peu.
    val n = 0.25f + 0.75f * niveau.coerceIn(0f, 1f)
    Canvas(modifier.size(largeur, hauteur)) {
        val pas = size.width / barres
        val lb = maxOf(2.5f, pas * 0.45f)
        for (i in 0 until barres) {
            val h = maxOf(lb, size.height * bandeEgaliseur(n, tick, i))
            drawRoundRect(couleur, Offset(i * pas + (pas - lb) / 2, (size.height - h) / 2), Size(lb, h), CornerRadius(lb / 2))
        }
    }
}

/** L'onde de la voix, en chiffres : sa hauteur est le niveau du micro, rien d'autre ; elle n'ondule que si l'on parle. */
object OndeVoix {
    /** Sous ce niveau, le micro n'entend que la pièce : une ligne droite et fine. */
    const val SILENCE = 0.04f
    fun hauteur(niveau: Float): Float = if (niveau < SILENCE) 0f else niveau.coerceAtMost(1f)
    /** L'onde avance-t-elle ? Jamais au silence, jamais avec les mouvements réduits (elle suit alors le niveau, posée). */
    fun avance(hauteur: Float, reduit: Boolean): Boolean = !reduit && hauteur > 0f
}

/**
 * La courbe de la voix : une onde lisse dont l'amplitude suit [niveau] (0 à 1), lissée ; une ligne droite au silence.
 * [figee] : les mouvements réduits d'Android, l'onde monte et descend avec la voix, sans avancer.
 */
@Composable
fun CourbeVoix(niveau: Float, largeur: Dp, hauteur: Dp, couleur: Color = CLAIR, modifier: Modifier = Modifier, figee: Boolean = false) {
    val fixe = LocalInspectionMode.current || figee
    val n = animateFloatAsState(OndeVoix.hauteur(niveau), tween(120), label = "voix")
    val t = rememberInfiniteTransition(label = "courbe")
    val phase = t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Canvas(modifier.size(largeur, hauteur)) {
        val niv = n.value
        // (La phase n'est lue que si l'onde avance : au silence, rien n'est redessiné.)
        val ph = if (OndeVoix.avance(niv, fixe)) phase.value else 1f
        val p = Path()
        for (k in 0..60) {
            val u = k / 60f
            val env = sin(PI.toFloat() * u)
            val y = size.height / 2 + sin(u * PI.toFloat() * 5 + ph) * size.height / 2 * niv * env * 0.85f +
                sin(u * PI.toFloat() * 11 - ph * 2) * size.height / 7 * niv * env
            if (k == 0) p.moveTo(0f, y) else p.lineTo(u * size.width, y)
        }
        drawPath(p, couleur, style = Stroke(2.4f * density, cap = StrokeCap.Round))
    }
}

/** L'arc clair du compte à rebours, posé autour du disque : il fait le tour en [dureeMs] depuis que [cle] a changé. */
@Composable
fun CompteRebours(taille: Dp, dureeMs: Int, cle: Any, epaisseur: Float = 3f, modifier: Modifier = Modifier) {
    val fixe = LocalInspectionMode.current
    val k = remember(cle) { Animatable(if (fixe) 0.4f else 0f) }
    LaunchedEffect(cle) { if (!fixe) k.animateTo(1f, tween(dureeMs, easing = LinearEasing)) }
    Canvas(modifier.size(taille)) {
        val e = epaisseur * density
        drawArc(CLAIR, -90f, 360f * k.value, false, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), style = Stroke(e, cap = StrokeCap.Round))
    }
}
