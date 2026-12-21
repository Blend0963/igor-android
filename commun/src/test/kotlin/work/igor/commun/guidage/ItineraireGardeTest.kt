package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.PointGeo

/** Croquis 154 : l'itinéraire en voiture (avec ses étapes) gardé tant que le trajet n'est pas fini. */
class ItineraireGardeTest {
    private val h = 3_600_000L
    private fun d(nom: String, lat: Double) = Destination(PointGeo(lat, 4.8), nom, emptyList(), emptyList())
    private val lyon = d("Lyon | Part-Dieu", 45.76).copy(
        etapes = listOf(d("Mâcon; centre", 46.3), d("Villefranche", 45.98)), eviter = listOf("tollRoads"),
    )

    @Test fun `relu tel quel avec ses etapes et ses evitements`() {
        val v = ItineraireGarde.ecris(lyon, 1_000)
        assertEquals(lyon, ItineraireGarde.lis(v, 1_000 + 2 * h))
    }

    @Test fun `trop vieux, vide, illisible ou venu du futur, rien`() {
        val v = ItineraireGarde.ecris(lyon, 1_000)
        assertNull(ItineraireGarde.lis(v, 1_000 + ItineraireGarde.GARDE_MS + 1))
        assertNull(ItineraireGarde.lis(v, 1_000 - 10 * 60_000))
        assertNull(ItineraireGarde.lis("", 1_000))
        assertNull(ItineraireGarde.lis(null, 1_000))
        assertNull(ItineraireGarde.lis("{pas du json", 1_000))
        assertNull(ItineraireGarde.lis("""{"t":1000,"d":{"lat":95,"lon":4,"nom":"x"}}""", 1_000))
    }

    @Test fun `au plus 3 etapes et des noms de 80 caracteres`() {
        val long = lyon.copy(nom = "x".repeat(200), etapes = List(5) { d("E$it", 45.0 + it) })
        val r = ItineraireGarde.lis(ItineraireGarde.ecris(long, 0), 0)!!
        assertEquals(3, r.etapes.size)
        assertEquals(80, r.nom.length)
    }
}
