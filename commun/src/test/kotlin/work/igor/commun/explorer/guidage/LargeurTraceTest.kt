package work.igor.commun.explorer.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class LargeurTraceTest {
    @Test fun `the route line grows with the zoom like the road, doubling each zoom from 16`() {
        assertEquals(0.9, LargeurTrace.facteur(16.0), 1e-9)
        assertEquals(1.8, LargeurTrace.facteur(17.0), 1e-9)
        assertEquals(3.6, LargeurTrace.facteur(18.0), 1e-9)
        assertEquals(0.55, LargeurTrace.facteur(10.0), 1e-9)
        assertEquals(LargeurTrace.facteur(20.0), LargeurTrace.facteur(22.0), 1e-9)
        assertTrue(LargeurTrace.facteur(14.0) in 0.55..0.9)
    }

    @Test fun `the expression keeps the zoom at the top and the fixed width for the other lines`() {
        val e = Json.parseToJsonElement(LargeurTrace.expression(2.2)).jsonArray
        assertEquals("interpolate", e[0].jsonPrimitive.content)
        assertEquals("""["zoom"]""", e[2].toString())
        // Chaque palier : la largeur fixe pour les lignes qui ne suivent pas la route.
        val palier16 = e[e.indexOfFirst { it.toString() == "16" } + 1].toString()
        assertEquals("""["case",["==",["get","echelle"],true],["*",["get","largeur"],1.98],["*",["get","largeur"],2.2]]""", palier16)
    }
}
