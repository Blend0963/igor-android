package work.igor.commun

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** A colour as Home Assistant's `hs_color`: hue 0–359°, saturation 0–100 %. */
data class Hs(val hue: Int, val saturation: Int) {
    val argb: Long get() = hsColor(hue.toDouble(), saturation.toDouble())
}

/**
 * The colour under a finger on the wheel (croquis 53), from the wheel's centre:
 * the angle is the hue (red on the right, turning clockwise on the screen), the
 * distance the saturation (white in the middle). Beyond the edge, held at the edge.
 */
fun wheelHs(dx: Float, dy: Float, radius: Float): Hs {
    if (radius <= 0f) return Hs(0, 0)
    val sat = (hypot(dx, dy) / radius * 100).coerceIn(0f, 100f).roundToInt()
    if (sat == 0) return Hs(0, 0)
    val deg = Math.toDegrees(atan2(dy, dx).toDouble())
    return Hs(((deg.roundToInt() % 360) + 360) % 360, sat)
}

/** Where a colour sits on the wheel, from its centre. */
fun wheelPoint(hs: Hs, radius: Float): Pair<Float, Float> {
    val r = radius * hs.saturation.coerceIn(0, 100) / 100f
    val a = Math.toRadians(hs.hue.toDouble())
    return (r * cos(a)).toFloat() to (r * sin(a)).toFloat()
}

/** The last colours chosen on this phone, newest first, kept as text (« 30,60;220,100 »). */
object RecentColors {
    const val MAX = 4

    /** Chosen: first, and a colour close to it (a few degrees off) is no twin to keep. */
    fun add(list: List<Hs>, hs: Hs): List<Hs> = (listOf(hs) + list.filterNot { close(it, hs) }).take(MAX)

    fun write(list: List<Hs>): String = list.take(MAX).joinToString(";") { "${it.hue},${it.saturation}" }

    fun read(text: String?): List<Hs> = text.orEmpty().split(';').mapNotNull { part ->
        val bits = part.split(',')
        if (bits.size != 2) return@mapNotNull null
        val h = bits[0].trim().toIntOrNull() ?: return@mapNotNull null
        val s = bits[1].trim().toIntOrNull() ?: return@mapNotNull null
        Hs(h.coerceIn(0, 359), s.coerceIn(0, 100))
    }.take(MAX)

    private fun close(a: Hs, b: Hs): Boolean {
        val dh = Math.abs(a.hue - b.hue).let { minOf(it, 360 - it) }
        return dh <= 8 && Math.abs(a.saturation - b.saturation) <= 10
    }
}
