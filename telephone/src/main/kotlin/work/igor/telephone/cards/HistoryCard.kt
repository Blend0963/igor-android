package work.igor.telephone.cards

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.HistoryCard
import work.igor.commun.Point
import work.igor.commun.fr
import work.igor.commun.historyNow
import work.igor.commun.historyScales
import work.igor.commun.resample
import work.igor.telephone.IgorColors

/**
 * Each line's last value, in its colour, and the lines over the period:
 * the history up to a week (read every 30 s for a short one, 5 min else),
 * the statistics of each day beyond.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryView(card: HistoryCard, env: CardEnv) {
    val ids = card.series.map { it.entity }.distinct()
    val long = card.hours > 168
    val data = rememberRead("h:${ids.joinToString(",")}:${card.hours}", if (card.hours <= 3) 30_000 else 300_000, env) { src ->
        if (!long) src.history(ids, card.hours)
        else src.statistics(ids, "day", card.hours)?.mapValues { (_, l) -> l.mapNotNull { s -> s.mean?.let { Point(s.at, it, it.toString()) } } }
    }.value
    val colours = card.series.mapIndexed { i, s -> s.color?.let { Color(it) } ?: CardColors.series[i % CardColors.series.size] }
    Frame(card.title ?: "historique") {
        historyNow(card, env.states).zip(colours).forEach { (line, colour) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(line.first, style = text.copy(fontSize = 14.sp, color = colour), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                Text(line.second, style = text.copy(fontSize = 14.sp), maxLines = 1)
            }
        }
        if (data != null) {
            val now = env.now().toInstant().toEpochMilli()
            val lines = card.series.map { resample(data[it.entity] ?: emptyList(), card.hours, 120, now) }
            if (lines.any { it.isNotEmpty() }) {
                val units = card.series.map { env.states[it.entity]?.unit ?: "" }
                val allPct = units.all { it == "%" }
                val ranges = historyScales(lines, allPct, shared = false)
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    lines.forEachIndexed { i, pts ->
                        if (pts.isEmpty() || (allPct && i > 0)) return@forEachIndexed
                        val small = pts.max() - pts.min() < 20 && kotlin.math.abs(pts.max()) < 100
                        val f = { v: Double -> fr(v, if (small) 1 else 0) }
                        Text((if (allPct) "" else (card.series[i].name ?: "") + " ") + "${f(pts.min())} → ${f(pts.max())}" + (units[i].takeIf { it.isNotEmpty() }?.let { " $it" } ?: ""),
                            style = text.copy(fontSize = 11.sp, color = colours[i]))
                    }
                }
                LineChart(lines.zip(colours), ranges, Modifier.padding(top = 4.dp))
                TimeAxis(card.hours)
            }
        }
    }
}
