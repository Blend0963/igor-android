package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.etat.EtatItineraires

/** Croquis 152 : l'ordre des étapes dans l'état des itinéraires. */
class OrdreEtapesEtatTest {
    private fun p(x: Double) = PointGeo(45.0, x)
    private fun etat(): EtatItineraires = EtatItineraires().apply {
        ici = { p(0.0) }
        allerVers(p(1.0), "Maison")
    }
    private fun EtatItineraires.noms() = destination.value!!.etapes.map { it.nom }

    @Test fun `a step added last but nearest becomes the next one`() {
        val e = etat()
        e.ajouteEtape(p(0.6), "Loin")
        e.ajouteEtape(p(0.2), "Pres")
        assertEquals(listOf("Pres", "Loin"), e.noms())
        assertFalse(e.ordreManuel.value)
    }

    @Test fun `moving a step by hand keeps the chosen order for the next additions`() {
        val e = etat()
        e.ajouteEtape(p(0.2), "A"); e.ajouteEtape(p(0.6), "B")
        e.deplaceEtape(1, -1)
        assertEquals(listOf("B", "A"), e.noms())
        assertTrue(e.ordreManuel.value)
        e.ajouteEtape(p(0.1), "C")
        assertEquals(listOf("B", "A", "C"), e.noms())
        // L'ordre automatique revient sur demande.
        e.ordreAuto()
        assertEquals(listOf("C", "A", "B"), e.noms())
        assertFalse(e.ordreManuel.value)
    }

    @Test fun `the head unit order is applied only on the list it saw`() {
        val e = etat()
        e.ajouteEtape(p(0.2), "A"); e.ajouteEtape(p(0.6), "B"); e.ajouteEtape(p(0.4), "C")
        assertEquals(listOf("A", "C", "B"), e.noms())
        assertTrue(e.ordonne(3, listOf(2, 0)))
        assertEquals(listOf("B", "A"), e.noms())
        assertTrue(e.ordreManuel.value)
        // La liste a changé entre-temps : refusé, rien ne bouge.
        assertFalse(e.ordonne(3, listOf(0, 1)))
        assertEquals(listOf("B", "A"), e.noms())
    }

    @Test fun `a new destination starts again in automatic order`() {
        val e = etat()
        e.ajouteEtape(p(0.2), "A"); e.ajouteEtape(p(0.6), "B")
        e.deplaceEtape(0, +1)
        e.allerVers(p(2.0), "Ailleurs")
        assertFalse(e.ordreManuel.value)
    }
}
