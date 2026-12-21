package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo

/** Croquis 161 : la bande des transports prend sa place exacte dans le widget, rien hors de la zone. */
class PlaceFavorisTest {
    private fun ligne() = BandeFavoris.LigneFavori(
        work.igor.commun.explorer.FavoriTransport("Étoile", 48.0, 2.0, "Métro", "1", "La Défense", "#FFCE00"),
        Pastille("1", "#FFCE00", "#111111", false), BandeFavoris.Passage("1 min", true, true, 1), null)

    @Test fun `the band takes its head, one line per favourite and the others line`() {
        assertEquals(0f, PlaceFavoris.hauteur(null))
        val b = BandeFavoris.Bande("Étoile", PointGeo(48.0, 2.0), "à 180 m", listOf(ligne(), ligne()), 0, null, true)
        assertEquals(16f + 20f + 2 * 24f, PlaceFavoris.hauteur(b))
        assertEquals(16f + 20f + 3 * 24f + 16f, PlaceFavoris.hauteur(b.copy(lignes = listOf(ligne(), ligne(), ligne()), autres = 1, autre = "+ 1 autre : …")))
    }

    /** Relecture : sur un petit widget, la bande ne garde que les lignes qui tiennent, les autres vont dans « + N autres ». */
    @Test fun `on a small widget the band keeps what fits and counts the rest`() {
        val b = BandeFavoris.Bande("Étoile", PointGeo(48.0, 2.0), "à 180 m", listOf(ligne(), ligne(), ligne()), 1, "+ 1 autre : …", true)
        assertEquals(b, PlaceFavoris.ajuste(b, 500f))
        val deux = PlaceFavoris.ajuste(b, 16f + 20f + 2 * 24f + 16f)!!
        assertEquals(2, deux.lignes.size)
        assertEquals(2, deux.autres)
        assertEquals("+ 2 autres", deux.autre)
        // Pas même une ligne : pas de bande.
        assertEquals(null, PlaceFavoris.ajuste(b, 50f))
    }
}
