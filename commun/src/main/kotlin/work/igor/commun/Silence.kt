package work.igor.commun

/**
 * When to stop recording, from the microphone's loudness read every ~100 ms.
 * The room's own noise is learnt first (a fan, a car, a quiet phone differ
 * by ten times), then a voice is what rises clearly above it. Once a voice
 * was heard, 1.2 s back near the noise ends the sentence; nothing heard in
 * 6 s, it stops too (and says so); 20 s of talk at most.
 */
class Silence(
    private val pauseMs: Long = 1_200,
    private val nothingMs: Long = 6_000,
    private val longestMs: Long = 20_000,
) {
    enum class Verdict { Go, Done, Nothing }

    private var start = -1L
    private var last = -1L
    private var floor = -1.0
    private var heardMs = 0L
    private var quietSince = -1L
    private var heard = false

    private fun loud(): Double = maxOf(floor * 2.5, floor + 500, 700.0)
    private fun quiet(): Double = maxOf(floor * 1.6, floor + 250)

    fun feed(amplitude: Int, atMs: Long): Verdict {
        val a = amplitude.coerceAtLeast(0).toDouble()
        if (start < 0) { start = atMs; last = atMs; floor = a }
        val step = (atMs - last).coerceAtLeast(0)
        last = atMs
        // The noise floor follows the quiet moments: fast down, slow up (a voice never becomes the floor).
        if (a < floor) floor = floor * 0.6 + a * 0.4
        else if (a < quiet()) floor = floor * 0.97 + a * 0.03
        val elapsed = atMs - start
        if (elapsed < 300) return Verdict.Go
        when {
            a >= loud() -> { heardMs += step; quietSince = -1; if (heardMs >= 300) heard = true }
            a <= quiet() -> if (quietSince < 0) quietSince = atMs
            else -> {}
        }
        if (!heard && a <= quiet()) heardMs = 0
        return when {
            heard && quietSince >= 0 && atMs - quietSince >= pauseMs -> Verdict.Done
            heard && elapsed >= longestMs -> Verdict.Done
            !heard && elapsed >= nothingMs -> Verdict.Nothing
            else -> Verdict.Go
        }
    }
}
