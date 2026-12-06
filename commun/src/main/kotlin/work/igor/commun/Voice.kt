package work.igor.commun

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sin

/** How loud the voice is now (0: nothing, 1: very loud), and which reading it is (the bars move a little at each). */
data class VoiceLevel(val level: Float, val tick: Int) {
    companion object { val Quiet = VoiceLevel(0f, 0) }
}

/**
 * The microphone's loudness (MediaRecorder's maximum amplitude, 0 to 32 767,
 * read every ~100 ms) turned into a level for the bars: on a logarithmic
 * scale, as the ear hears; quick to rise, slower to fall, so they follow the
 * voice without flickering.
 */
class VoiceMeter {
    private var level = 0f
    private var tick = 0

    fun feed(amplitude: Int): VoiceLevel {
        val a = amplitude.coerceAtLeast(0).toDouble()
        val raw = echelle(a)
        level += (raw - level) * if (raw > level) 0.7f else 0.3f
        if (level < 0.005f) level = 0f
        tick++
        return VoiceLevel(level, tick)
    }

    companion object {
        private const val QUIET = 250.0
        private const val LOUD = 20_000.0

        /** Une amplitude (0 à 32 767) sur l'échelle des barres (0 à 1, logarithmique). */
        fun echelle(amplitude: Double): Float =
            if (amplitude <= QUIET) 0f else ((ln(amplitude) - ln(QUIET)) / (ln(LOUD) - ln(QUIET))).toFloat().coerceIn(0f, 1f)
    }
}

/** The lowest a bar goes (a fraction of its height): a short line, at rest. */
const val BAR_MIN = 0.18f

/**
 * The height of each bar (a fraction, from [BAR_MIN] to 1): the voice's level,
 * the middle above the ends, and a small wobble of its own per bar and per reading.
 */
fun barHeights(v: VoiceLevel, n: Int = 7): List<Float> {
    val level = if (v.level.isNaN()) 0f else v.level.coerceIn(0f, 1f)
    val c = (n - 1) / 2f
    return List(n) { i ->
        val shape = 1f - 0.45f * if (c == 0f) 0f else abs(i - c) / c
        val wobble = 0.8f + 0.2f * sin(v.tick * 1.7f + i * 2.3f)
        (BAR_MIN + (1f - BAR_MIN) * level * shape * wobble).coerceIn(BAR_MIN, 1f)
    }
}
