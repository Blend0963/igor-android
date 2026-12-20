package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.explorer.ecrans.etat.PlacesGuidage
import work.igor.explorer.ecrans.etat.PlacesGuidage.Place

/** Explorer et Igor Sport ont chacun leur session de guidage : l'un ne prend ni n'arrête celle de l'autre (retour du 20 décembre). */
class PlacesGuidageTest {
    private class S(val etat: String) { var finie = false }
    private val terminees = mutableListOf<String>()
    private val p = PlacesGuidage<S>({ it.finie }, { it.finie = true; terminees += it.etat })

    @Test fun `opening Igor Sport leaves the Explorer guidance running`() {
        val ville = p.pour(Place.EXPLORER, { it.etat == "ville" }) { S("ville") }
        val sport = p.pour(Place.SPORT, { it.etat == "sport" }) { S("sport") }
        assertFalse(ville.finie)
        assertTrue(terminees.isEmpty())
        assertSame(ville, p.en(Place.EXPLORER))
        assertSame(sport, p.en(Place.SPORT))
    }

    @Test fun `Explorer reopened finds its own state, never the Sport one`() {
        p.pour(Place.SPORT, { true }) { S("sport") }
        assertNull(p.en(Place.EXPLORER))
        val ville = p.pour(Place.EXPLORER, { true }) { S("ville") }
        assertEquals("ville", p.en(Place.EXPLORER)?.etat)
        assertSame(ville, p.pour(Place.EXPLORER, { it.etat == "ville" }) { S("autre") })
    }

    @Test fun `in one place a new state ends the old session, a finished one is forgotten`() {
        val a = p.pour(Place.EXPLORER, { it.etat == "a" }) { S("a") }
        val b = p.pour(Place.EXPLORER, { it.etat == "b" }) { S("b") }
        assertTrue(a.finie)
        assertEquals(listOf("a"), terminees)
        b.finie = true
        assertNull(p.en(Place.EXPLORER))
    }
}
