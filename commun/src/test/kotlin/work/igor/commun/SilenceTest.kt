package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

class SilenceTest {
    private fun run(s: Silence, vararg parts: Pair<Int, Long>): Pair<Silence.Verdict, Long> {
        var t = 0L
        for ((amp, ms) in parts) {
            val end = t + ms
            while (t < end) { t += 100; val v = s.feed(amp, t); if (v != Silence.Verdict.Go) return v to t }
        }
        return Silence.Verdict.Go to t
    }

    @Test fun `spoken then quiet, it stops after 1,3 s of quiet`() {
        val (v, t) = run(Silence(), 500 to 800L, 6000 to 1500L, 300 to 3000L)
        assertEquals(Silence.Verdict.Done, v)
        assertEquals(800L + 1500 + 1300 + 100, t)
    }

    @Test fun `a short pause in the middle does not stop it`() {
        assertEquals(Silence.Verdict.Go, run(Silence(), 6000 to 1000L, 300 to 800L, 6000 to 1000L).first)
    }

    @Test fun `nothing heard for six seconds`() {
        assertEquals(Silence.Verdict.Nothing to 6100L, run(Silence(), 800 to 10_000L))
    }

    @Test fun `a click is not a voice`() {
        assertEquals(Silence.Verdict.Nothing, run(Silence(), 9000 to 100L, 300 to 8000L).first)
    }
}
