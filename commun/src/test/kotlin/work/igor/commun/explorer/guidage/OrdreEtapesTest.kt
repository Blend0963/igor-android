package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Croquis 152 : les étapes dans l'ordre du moins de chemin, depuis la position, jusqu'à la destination. */
class OrdreEtapesTest {
    // Sur une ligne est-ouest : 0,01° de longitude vaut environ 1 km ici.
    private fun p(x: Double) = PointGeo(45.0, x)
    private val ici = p(0.0)
    private val arrivee = p(1.0)

    @Test fun `the nearest step comes first even when entered last`() {
        val loin = p(0.6)
        val pres = p(0.2)
        assertEquals(listOf(pres, loin), OrdreEtapes.auMoinsDeChemin(ici, listOf(loin, pres), arrivee) { it })
    }

    @Test fun `three steps are put in the order of the road`() {
        val a = p(0.8); val b = p(0.1); val c = p(0.5)
        assertEquals(listOf(b, c, a), OrdreEtapes.auMoinsDeChemin(ici, listOf(a, b, c), arrivee) { it })
    }

    @Test fun `a step behind the car is taken first rather than coming back for it`() {
        val derriere = p(-0.03)
        val surLaRoute = p(0.4)
        assertEquals(listOf(derriere, surLaRoute), OrdreEtapes.auMoinsDeChemin(ici, listOf(surLaRoute, derriere), arrivee) { it })
    }

    @Test fun `without a position the order stays as given`() {
        val a = p(0.8); val b = p(0.1)
        assertEquals(listOf(a, b), OrdreEtapes.auMoinsDeChemin(null, listOf(a, b), arrivee) { it })
    }

    @Test fun `zero or one step is unchanged`() {
        assertEquals(emptyList<PointGeo>(), OrdreEtapes.auMoinsDeChemin<PointGeo>(ici, emptyList(), arrivee) { it })
        assertEquals(listOf(p(0.3)), OrdreEtapes.auMoinsDeChemin(ici, listOf(p(0.3)), arrivee) { it })
    }

    @Test fun `moving a step up or down swaps it with its neighbour`() {
        val l = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), OrdreEtapes.deplace(l, 1, -1))
        assertEquals(listOf("a", "c", "b"), OrdreEtapes.deplace(l, 1, +1))
        // Aux bords, ou hors de la liste : rien ne bouge.
        assertEquals(l, OrdreEtapes.deplace(l, 0, -1))
        assertEquals(l, OrdreEtapes.deplace(l, 2, +1))
        assertEquals(l, OrdreEtapes.deplace(l, 5, -1))
    }
}
