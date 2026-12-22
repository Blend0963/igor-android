package work.igor.telephone.cards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Level
import work.igor.telephone.IgorColors

/** The wall's colours for what is fine, to watch, wrong; its accent. */
object CardColors {
    val ok = Color(0xFF5CC28F)
    val acc = Color(0xFF59D0E0)
    val bad = Color(0xFFE0675F)
    val series = listOf(Color(0xFF6CC4F5), Color(0xFFD9A441), Color(0xFF5CC28F), Color(0xFFE0675F))
    val nets = listOf(0xFF59D0E0, 0xFF5CC28F, 0xFFE0A33A, 0xFFB48CE0, 0xFFE08AA8, 0xFF8FB8F0, 0xFFD0D070, 0xFFF0906A).map { Color(it) }
}

fun levelColor(l: Level, plain: Color = IgorColors.texte): Color = when (l) {
    Level.Ok -> CardColors.ok
    Level.Warn -> IgorColors.ambre
    Level.Bad -> CardColors.bad
    Level.Off -> IgorColors.sourd
    Level.None -> plain
}

/** Lines over time, each with its filled area, each on its own low and high. */
@Composable
fun LineChart(lines: List<Pair<List<Double>, Color>>, ranges: List<Pair<Double, Double>>, modifier: Modifier = Modifier, height: Dp = 110.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        lines.forEachIndexed { i, (pts, colour) ->
            if (pts.isEmpty()) return@forEachIndexed
            val (lo, hi) = ranges.getOrElse(i) { 0.0 to 1.0 }
            val span = (hi - lo).takeIf { it != 0.0 } ?: 1.0
            fun x(k: Int) = if (pts.size == 1) size.width else k * size.width / (pts.size - 1)
            fun y(v: Double) = (size.height * (0.98 - (v - lo) / span * 0.94)).toFloat().coerceIn(0f, size.height)
            val line = Path().apply { pts.forEachIndexed { k, v -> if (k == 0) moveTo(x(k), y(v)) else lineTo(x(k), y(v)) } }
            val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(area, colour.copy(alpha = 0.10f))
            drawPath(line, colour, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

/** Bars side by side (the day's power); `now`: the one marked. */
@Composable
fun BarChart(values: List<Double?>, now: Int, modifier: Modifier = Modifier, height: Dp = 64.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val max = values.maxOfOrNull { it ?: 0.0 }?.coerceAtLeast(1.0) ?: 1.0
        val w = size.width / values.size.coerceAtLeast(1)
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val h = (v / max * size.height * 0.94).toFloat()
            drawRoundRect(if (i == now) CardColors.acc else CardColors.acc.copy(alpha = 0.45f), Offset(i * w + w * 0.1f, size.height - h), Size(w * 0.8f, h), CornerRadius(2f, 2f))
        }
    }
}

/** A sensor's day in one small line. */
@Composable
fun Sparkline(values: List<Double>, colour: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(64.dp, 24.dp)) {
        if (values.size < 2) return@Canvas
        val lo = values.min(); val hi = values.max(); val span = (hi - lo).takeIf { it != 0.0 } ?: 1.0
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = i * size.width / (values.size - 1); val y = (size.height * (0.92 - (v - lo) / span * 0.84)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, colour, style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** A thin bar, filled to `share`. */
@Composable
fun Meter(share: Float, colour: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(work.igor.theme.Matiere.Igor.creux)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(colour))
    }
}

/** A signal in four bars. */
@Composable
fun SignalBars(bars: Int, modifier: Modifier = Modifier) {
    val colour = when { bars >= 3 -> CardColors.ok; bars == 2 -> IgorColors.ambre; else -> CardColors.bad }
    Row(modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 1..4) Box(Modifier.width(3.dp).height((3 * i + 2).dp).background(if (i <= bars) colour else IgorColors.trait))
    }
}

/** The time axis under a chart: « -24 h · -12 h · maintenant ». */
@Composable
fun TimeAxis(hours: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val half = if (hours % 2 == 0) "${hours / 2}" else work.igor.commun.fr(hours / 2.0, 1)
        listOf(if (hours >= 48 && hours % 24 == 0) "-${hours / 24} j" else "-$hours h", if (hours >= 48 && hours % 48 == 0) "-${hours / 48} j" else "-$half h", "maintenant").forEach {
            Text(it, style = text.copy(fontSize = 10.sp, color = IgorColors.sourd))
        }
    }
}
