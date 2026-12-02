package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bars of the panel follow the microphone (croquis 53). */
class VoiceTest {
    @Test fun `silence keeps the level at nothing, a voice raises it`() {
        val m = VoiceMeter()
        repeat(5) { m.feed(0) }
        assertEquals(0f, m.feed(100).level, 0.001f)
        val v = m.feed(8_000).level
        assertTrue("a voice rises at once: $v", v > 0.4f)
        val louder = VoiceMeter().also { it.feed(8_000) }.feed(30_000).level
        assertTrue(louder > v)
        assertTrue(louder <= 1f)
    }

    @Test fun `it rises fast and falls slowly, so the bars do not flicker`() {
        val m = VoiceMeter()
        val up = m.feed(16_000).level
        val down = m.feed(0).level
        assertTrue("falls: $down < $up", down < up)
        assertTrue("but not at once: $down", down > up * 0.5f)
        var last = down
        repeat(30) { last = m.feed(0).level }
        assertEquals(0f, last, 0.02f)
    }

    @Test fun `each reading moves the bars a little, even at the same loudness`() {
        val m = VoiceMeter()
        val a = m.feed(10_000)
        val b = m.feed(10_000)
        assertNotEquals(a.tick, b.tick)
        assertNotEquals(barHeights(a), barHeights(b))
        assertTrue(VoiceMeter().feed(-5).level == 0f)
    }

    @Test fun `seven bars, all low in silence, taller with the voice, each a little different`() {
        val quiet = barHeights(VoiceLevel.Quiet)
        assertEquals(7, quiet.size)
        assertTrue(quiet.all { it == BAR_MIN })
        val loud = barHeights(VoiceLevel(1f, 3))
        assertTrue(loud.all { it in BAR_MIN..1f })
        assertTrue(loud.toSet().size > 3)
        val half = barHeights(VoiceLevel(0.5f, 3))
        assertTrue(half.average() < loud.average())
        assertTrue(half.average() > quiet.average())
        // The middle stands above the ends: a voice's shape, as on the site.
        assertTrue(loud[3] > loud[0] && loud[3] > loud[6])
        assertEquals(barHeights(VoiceLevel(0.7f, 9)), barHeights(VoiceLevel(0.7f, 9)))
    }

    @Test fun `out of bounds levels are held in`() {
        assertTrue(barHeights(VoiceLevel(5f, 1)).all { it <= 1f })
        assertTrue(barHeights(VoiceLevel(Float.NaN, 1)).all { it == BAR_MIN })
        assertTrue(barHeights(VoiceLevel(-1f, 1)).all { it == BAR_MIN })
    }
}

class ColorWheelTest {
    @Test fun `the wheel, the centre white, the edge full, the angle the hue clockwise from the right`() {
        assertEquals(Hs(0, 0), wheelHs(0f, 0f, 100f))
        assertEquals(Hs(0, 100), wheelHs(100f, 0f, 100f))
        assertEquals(Hs(90, 100), wheelHs(0f, 100f, 100f))   // below, on the screen
        assertEquals(Hs(180, 50), wheelHs(-50f, 0f, 100f))
        assertEquals(Hs(270, 100), wheelHs(0f, -300f, 100f)) // dragged out: held at the edge
    }

    @Test fun `a colour back to its place on the wheel`() {
        for (hs in listOf(Hs(0, 100), Hs(120, 40), Hs(300, 75), Hs(45, 10))) {
            val (x, y) = wheelPoint(hs, 80f)
            assertEquals(hs, wheelHs(x, y, 80f))
        }
    }

    @Test fun `the last four colours, newest first, without twins`() {
        var l = emptyList<Hs>()
        for (h in listOf(0, 60, 120, 180, 240)) l = RecentColors.add(l, Hs(h, 100))
        assertEquals(listOf(240, 180, 120, 60), l.map { it.hue })
        l = RecentColors.add(l, Hs(122, 96))
        assertEquals(listOf(122, 240, 180, 60), l.map { it.hue })
    }

    @Test fun `kept as text, read tolerantly`() {
        val l = listOf(Hs(30, 60), Hs(220, 100))
        assertEquals(l, RecentColors.read(RecentColors.write(l)))
        assertEquals(emptyList<Hs>(), RecentColors.read(null))
        assertEquals(listOf(Hs(10, 100), Hs(359, 0)), RecentColors.read("10,140;x;;5;400,-3;"))
        assertEquals(4, RecentColors.read((1..9).joinToString(";") { "${it * 30},50" }).size)
    }
}
