package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailTest {
    private val start = Trail.of(Place("igor-admin", "pieces"))

    @Test fun `a board opened from a card, then back where one was`() {
        val t = start.at("musique").follow(Go.Board("igor-banque", null))
        assertEquals(Place("igor-banque", null), t.here)
        assertTrue(t.canGoBack)
        val back = t.back()!!
        // Back on the tab one had left, not the first.
        assertEquals(Place("igor-admin", "musique"), back.here)
        assertFalse(back.canGoBack)
        assertNull(back.back())
    }

    @Test fun `a page of the same board is a tab, not a step`() {
        val t = start.follow(Go.Board("igor-banque", null)).follow(Go.View("budgets"))
        assertEquals(Place("igor-banque", "budgets"), t.here)
        assertEquals(Place("igor-admin", "pieces"), t.back()!!.here)
        // The board one is on, named again: its page, no new step.
        assertEquals(1, start.follow(Go.Board("igor-admin", "commandes")).places.size)
    }

    @Test fun `a board already in the trail, back to it, no loop`() {
        val t = start.follow(Go.Board("igor-banque", null)).follow(Go.Board("igor-pc", null)).follow(Go.Board("igor-admin", null))
        assertEquals(listOf(Place("igor-admin", "pieces")), t.places)
    }

    @Test fun `the trail stays short`() {
        var t = start
        for (i in 1..20) t = t.follow(Go.Board("igor-b$i", null))
        assertEquals(Trail.MAX, t.places.size)
        assertEquals("igor-admin", t.places.first().board)
    }
}
