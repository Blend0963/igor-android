package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

class SilenceTest {
    /** Feeds `amp` every 100 ms for `ms`, part after part; the verdict and when. */
    private fun run(s: Silence, vararg parts: Pair<Int, Long>): Pair<Silence.Verdict, Long> {
        var t = 0L
        for ((amp, ms) in parts) {
            val end = t + ms
            while (t < end) { t += 100; val v = s.feed(amp, t); if (v != Silence.Verdict.Go) return v to t }
        }
        return Silence.Verdict.Go to t
    }

    @Test fun `a quiet room, a voice, then quiet, it stops after the pause`() {
        val (v, t) = run(Silence(), 300 to 600L, 4000 to 1500L, 300 to 3000L)
        assertEquals(Silence.Verdict.Done, v)
        assertEquals(600L + 1500 + 100 + 1200, t)
    }

    @Test fun `a noisy room (a fan, a car) is learnt, the voice above it still heard`() {
        val (v, _) = run(Silence(), 2500 to 600L, 9000 to 1500L, 2500 to 3000L)
        assertEquals(Silence.Verdict.Done, v)
    }

    @Test fun `a soft voice on a quiet phone is heard too`() {
        assertEquals(Silence.Verdict.Done, run(Silence(), 120 to 600L, 1100 to 1200L, 150 to 3000L).first)
    }

    @Test fun `a short pause in the middle does not stop it`() {
        assertEquals(Silence.Verdict.Go, run(Silence(), 300 to 600L, 5000 to 1000L, 300 to 700L, 5000 to 1000L).first)
    }

    @Test fun `nothing heard for six seconds`() {
        assertEquals(Silence.Verdict.Nothing, run(Silence(), 800 to 10_000L).first)
    }

    @Test fun `a click is not a voice`() {
        assertEquals(Silence.Verdict.Nothing, run(Silence(), 300 to 600L, 9000 to 100L, 300 to 8000L).first)
    }

    @Test fun `talking on and on ends at the limit`() {
        assertEquals(Silence.Verdict.Done to 20_100L, run(Silence(), 300 to 600L, 5000 to 30_000L))
    }

    @Test fun `dans la voiture, un micro faible entend une voix basse que le telephone n'entendrait pas`() {
        // Bruit de 200, voix à 600 : sous le seuil du téléphone (200 + 500 et 700 au moins), au-dessus de celui de la voiture
        assertEquals(Silence.Verdict.Nothing, run(Silence(), 200 to 600L, 600 to 1500L, 200 to 6000L).first)
        assertEquals(Silence.Verdict.Done, run(Silence.voiture(), 200 to 600L, 600 to 1500L, 200 to 3000L).first)
        // Moteur tournant (bruit de 3000) : la voix doit monter de 1,8 fois au moins
        assertEquals(Silence.Verdict.Nothing, run(Silence.voiture(), 3000 to 600L, 4800 to 1500L, 3000 to 6000L).first)
        assertEquals(Silence.Verdict.Done, run(Silence.voiture(), 3000 to 600L, 6000 to 1500L, 3000 to 3000L).first)
    }

    // La dictée du fil et des notes (demande 13) : on réfléchit en parlant ; 3 s de calme, 2 min au plus, rien en 8 s.

    @Test fun `la dictee ne finit ni sur une pause de 1,5 s ni sur une de 2,5 s`() {
        assertEquals(Silence.Verdict.Go, run(Silence.dictee(), 300 to 600L, 4000 to 1500L, 300 to 1500L, 4000 to 1000L).first)
        assertEquals(Silence.Verdict.Go, run(Silence.dictee(), 300 to 600L, 4000 to 1500L, 300 to 2500L, 4000 to 1000L).first)
    }

    @Test fun `la dictee finit apres 3 s de calme`() {
        assertEquals(Silence.Verdict.Done to 600L + 1500 + 100 + 3000, run(Silence.dictee(), 300 to 600L, 4000 to 1500L, 300 to 6000L))
    }

    @Test fun `la dictee dure 2 min au plus`() {
        assertEquals(Silence.Verdict.Done to 120_100L, run(Silence.dictee(), 300 to 600L, 5000 to 200_000L))
    }

    @Test fun `la dictee attend 8 s avant de dire qu'elle n'a rien entendu`() {
        assertEquals(Silence.Verdict.Go, run(Silence.dictee(), 800 to 7_000L).first)
        assertEquals(Silence.Verdict.Nothing to 8_100L, run(Silence.dictee(), 800 to 10_000L))
    }

    @Test fun `on sait si une voix a ete entendue`() {
        val s = Silence.dictee()
        run(s, 300 to 600L)
        assertEquals(false, s.entendu)
        run(s, 4000 to 1000L)
        assertEquals(true, s.entendu)
    }

    @Test fun `in the car, 0,9 s of quiet ends it, 12 s at most`() {
        val s = Silence.voiture()
        var t = 0L
        var v = Silence.Verdict.Go
        for (i in 1..6) { t += 100; v = s.feed(200, t) }
        for (i in 1..15) { t += 100; v = s.feed(3000, t) }
        val calme = t
        while (v == Silence.Verdict.Go) { t += 100; v = s.feed(200, t) }
        assertEquals(Silence.Verdict.Done, v)
        assertEquals(1_000L, t - calme)
        val l = Silence.voiture(); var u = 0L; var w = Silence.Verdict.Go
        while (w == Silence.Verdict.Go && u < 30_000) { u += 100; w = l.feed(if (u < 600) 200 else 3000, u) }
        assertEquals(Silence.Verdict.Done, w); assertEquals(12_100L, u) // 12 s après la première lecture (100 ms)
    }
}
