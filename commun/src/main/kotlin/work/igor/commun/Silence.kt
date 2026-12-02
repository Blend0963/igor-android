package work.igor.commun

/**
 * When to stop recording, from the microphone's loudness read every ~100 ms:
 * once a voice was heard, after 1.3 s of quiet; nothing heard after 6 s, stop
 * too (and say so). A recording never passes 30 s anyway.
 */
class Silence(
    private val loud: Int = 2_500,
    private val quiet: Int = 1_500,
    private val quietMs: Long = 1_300,
    private val nothingMs: Long = 6_000,
) {
    enum class Verdict { Go, Done, Nothing }

    private var start = -1L
    private var heardMs = 0L
    private var last = -1L
    private var quietSince = -1L

    fun feed(amplitude: Int, atMs: Long): Verdict {
        if (start < 0) { start = atMs; last = atMs }
        val step = (atMs - last).coerceAtLeast(0)
        last = atMs
        if (amplitude >= loud) { heardMs += step; quietSince = -1 }
        val heard = heardMs >= 200
        if (amplitude < quiet) { if (quietSince < 0) quietSince = atMs } else if (amplitude >= loud) quietSince = -1
        return when {
            heard && quietSince >= 0 && atMs - quietSince >= quietMs -> Verdict.Done
            !heard && atMs - start >= nothingMs -> Verdict.Nothing
            else -> Verdict.Go
        }
    }
}
