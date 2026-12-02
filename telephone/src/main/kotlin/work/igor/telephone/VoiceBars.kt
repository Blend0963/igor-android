package work.igor.telephone

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.VoiceLevel
import work.igor.commun.barHeights

/**
 * The voice's bars (croquis 53): while Igor listens, they follow the
 * microphone's real loudness, smoothed between two readings; at rest
 * (Igor thinks), short and dim.
 */
@Composable
fun VoiceBars(voice: VoiceLevel, active: Boolean, height: Dp = 30.dp, barWidth: Dp = 3.5.dp, gap: Dp = 4.dp) {
    val heights = barHeights(if (active) voice else VoiceLevel.Quiet)
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(height)) {
        heights.forEachIndexed { i, target ->
            // A reading comes every ~100 ms: each bar goes to its new height in that time.
            val h by animateFloatAsState(target, tween(110, easing = LinearEasing), label = "barre$i")
            Box(Modifier.width(barWidth).height(height * h).clip(RoundedCornerShape(barWidth / 2)).background(if (active) IgorColors.texte else IgorColors.sourd))
        }
    }
}

/** Igor thinks: a ring turns around the eye (drawn over it, a little larger). */
@Composable
fun ThinkingRing(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "réflexion")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "anneau")
    Canvas(modifier.size(size)) {
        val w = 3.dp.toPx()
        rotate(turn) {
            drawArc(IgorColors.texte, startAngle = -90f, sweepAngle = 100f, useCenter = false, style = Stroke(w, cap = StrokeCap.Round),
                topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w))
        }
    }
}
