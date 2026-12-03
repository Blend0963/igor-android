package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

class TabScrollTest {
    // A row 300 wide on screen, 1000 of content (max scroll 700), 24 of margin.
    private fun target(scroll: Int, start: Int, end: Int) = TabScroll.target(scroll, viewport = 300, max = 700, start = start, end = end, margin = 24)

    @Test fun `a tab already fully shown does not move the row`() {
        assertEquals(100, target(100, 150, 250))
    }

    @Test fun `a tab cut on the right brings the row left, with the margin`() {
        assertEquals(274, target(100, 450, 550))
    }

    @Test fun `a tab cut on the left brings the row right, with the margin`() {
        assertEquals(376, target(500, 400, 480))
    }

    @Test fun `never past either end`() {
        assertEquals(0, target(300, 10, 80))
        assertEquals(700, target(0, 900, 995))
    }

    @Test fun `a tab wider than the row shows its start`() {
        assertEquals(176, target(0, 200, 700))
    }

    @Test fun `a tab inside but within the margin is brought in`() {
        assertEquals(19, target(0, 200, 295))
    }
}
