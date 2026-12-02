package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandingTest {
    private fun me(home: String? = null, dashboards: List<String> = listOf("igor-admin"), views: List<String>? = null, admin: Boolean = true) =
        Me("x", "T", "r", false, true, false, admin = admin, views = views, dashboards = dashboards, home = home)

    @Test fun `home names the board and the view`() {
        assertEquals(Landing("igor-admin", "commandes"), Landing.of(me("/igor-admin/commandes")))
        assertEquals(Landing("igor-admin", null), Landing.of(me("/igor-admin")))
    }

    @Test fun `without home, the first board, a home elsewhere is not followed`() {
        assertEquals(Landing("igor-admin", null), Landing.of(me()))
        assertEquals(Landing("igor-admin", null), Landing.of(me("/igor-pc")))
        assertNull(Landing.of(me(dashboards = emptyList())))
    }

    @Test fun `the tablet lands on its own view`() {
        assertEquals(Landing("igor-admin", "commandes"), Landing.of(me(views = listOf("commandes"), admin = false)))
    }
}

class ArrangeTest {
    private val tiles = Card.Tiles(List(9) { TileSpec("light.a", "a", null) }, TileSize.Giant, 3, true)
    private val facts = Card.Facts("f", List(4) { FactRow("r", "sensor.a") })
    private val mini = Card.Mini("sensor.a", "m", null)

    @Test fun `folded, every column one under the other`() {
        assertEquals(listOf(listOf(tiles, facts, mini, mini)), arrange(listOf(listOf(tiles, facts), listOf(mini, mini)), 1))
    }

    @Test fun `open, the view's own columns side by side, two at most`() {
        assertEquals(listOf(listOf(tiles), listOf(facts, mini)), arrange(listOf(listOf(tiles), listOf(facts), listOf(mini)), 2))
    }

    @Test fun `open, a single column is shared in order, the shorter side first`() {
        val w = Card.Weather("weather.a")
        val got = arrange(listOf(listOf(w, facts, mini, Card.Alerts(null), mini)), 2)
        assertEquals(2, got.size)
        assertEquals(listOf(listOf(w, mini, mini), listOf(facts, Card.Alerts(null))), got)
        // Nothing lost, nothing doubled.
        assertEquals(5, got.sumOf { it.size })
    }

    @Test fun `a single big card stays alone, no empty column`() {
        assertEquals(listOf(listOf(tiles)), arrange(listOf(listOf(tiles)), 2))
    }
}

class LockRulesTest {
    @Test fun `a code is 4 to 8 digits`() {
        assertTrue(LockRules.validCode("1234"))
        assertTrue(LockRules.validCode("12345678"))
        assertTrue(!LockRules.validCode("123"))
        assertTrue(!LockRules.validCode("123456789"))
        assertTrue(!LockRules.validCode("12a4"))
    }

    @Test fun `kept salted and stretched, checked without keeping it`() {
        val salt = LockRules.newSalt()
        val kept = LockRules.hash("4321", salt)
        assertTrue(!kept.contains("4321"))
        assertTrue(LockRules.matches("4321", salt, kept))
        assertTrue(!LockRules.matches("4322", salt, kept))
        assertTrue(kept != LockRules.hash("4321", LockRules.newSalt()))
    }

    @Test fun `asked at opening, and after five minutes away`() {
        assertTrue(LockRules.mustAsk(LockMode.Code, unlockedAt = null, awayAt = null, now = 0))
        assertTrue(!LockRules.mustAsk(LockMode.Code, unlockedAt = 1_000, awayAt = 10_000, now = 10_000 + 299_000))
        assertTrue(LockRules.mustAsk(LockMode.Code, unlockedAt = 1_000, awayAt = 10_000, now = 10_000 + 301_000))
        assertTrue(!LockRules.mustAsk(LockMode.Code, unlockedAt = 1_000, awayAt = null, now = 9_999_999))
        assertTrue(!LockRules.mustAsk(LockMode.None, unlockedAt = null, awayAt = null, now = 0))
        assertTrue(LockRules.mustAsk(LockMode.Biometric, unlockedAt = null, awayAt = null, now = 0))
    }

    @Test fun `wrong codes make it wait, longer each time`() {
        assertEquals(0L, LockRules.waitAfter(4))
        assertEquals(30_000L, LockRules.waitAfter(5))
        assertEquals(60_000L, LockRules.waitAfter(6))
        assertEquals(15 * 60_000L, LockRules.waitAfter(50))
    }
}
