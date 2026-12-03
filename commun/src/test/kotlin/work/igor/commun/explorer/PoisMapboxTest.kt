package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoisMapboxTest {
    private val ici = PointGeo(48.8566, 2.3522)

    @Test fun `a Mapbox place becomes a place of Igor - its Maki name read as Igor's kind`() {
        val l = PoisMapbox.lieu("Café de Flore", "cafe", "food_and_drink", "food_and_drink", ici, "12345")!!
        assertEquals("mbx:12345", l.id)
        assertEquals("Café de Flore", l.nom)
        assertEquals("cafe", l.sousClasse)
        assertEquals("restaurant", l.classe)
        assertEquals(ici, l.position)
        assertEquals(Famille.MANGER, Genres.de(l).famille)
        assertEquals("coffee", Genres.de(l).picto)
    }

    @Test fun `without a known Maki name, the class says the kind, then the group`() {
        assertEquals("pharmacy", PoisMapbox.lieu("Pharmacie", "pharmacy", "medical", null, ici, null)!!.sousClasse)
        val parClasse = PoisMapbox.lieu("Musée", "inconnu", "historic", null, ici, null)!!
        assertEquals("monument", parClasse.sousClasse)
        val parGroupe = PoisMapbox.lieu("Truc", null, null, "lodging", ici, null)!!
        assertEquals("hotel", parGroupe.sousClasse)
        val rien = PoisMapbox.lieu("Truc", "xyz", "abc", "def", ici, null)!!
        assertEquals("", rien.sousClasse); assertEquals(Famille.SERVICES, Genres.de(rien).famille)
    }

    @Test fun `without an id the place is named by its position, a blank name stays blank`() {
        val l = PoisMapbox.lieu("  ", "bank", null, null, ici, "")!!
        assertEquals("mbx:48.85660,2.35220", l.id)
        assertEquals("", l.nom)
        assertEquals("bank", l.sousClasse)
    }

    @Test fun `a place out of the world is refused, a long name cut`() {
        assertNull(PoisMapbox.lieu("x", "cafe", null, null, PointGeo(95.0, 2.0), "1"))
        assertNull(PoisMapbox.lieu("x", "cafe", null, null, PointGeo(Double.NaN, 2.0), "1"))
        assertEquals(80, PoisMapbox.lieu("a".repeat(300), "cafe", null, null, ici, "1")!!.nom.length)
    }

    @Test fun `the Maki names of the site are all known`() {
        assertEquals("restaurant", PoisMapbox.MAKI["restaurant-pizza"]); assertEquals("subway", PoisMapbox.MAKI["rail-metro"])
        assertEquals("hotel", PoisMapbox.MAKI["lodging"]); assertEquals("charging_station", PoisMapbox.MAKI["charging-station"])
        assertEquals("place_of_worship", PoisMapbox.CLASSES["religion"])
        assertTrue(PoisMapbox.MAKI.size >= 80); assertEquals("fuel", PoisMapbox.MAKI["fuel"])
    }
}
