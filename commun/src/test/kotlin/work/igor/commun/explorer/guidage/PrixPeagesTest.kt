package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.EntreePeage
import work.igor.commun.explorer.GarePeage
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Portion

class PrixPeagesTest {
    // Une ligne droite vers le nord, un point tous les ~1,1 km.
    private val trace = List(41) { PointGeo(48.0 + it * 0.01, 2.0) }
    private fun itineraire(gares: List<GarePeage> = emptyList(), peages: List<Portion> = emptyList(), entrees: List<EntreePeage> = emptyList()) =
        Itineraire(trace, 44_000.0, 1_800.0, 0.0, null, "car", null, emptyList(), emptyList(), peages = peages, garesPeage = gares, entreesPeage = entrees)

    @Test fun `les gares de HERE sont placees sur la trace, avec leur prix, celles trop loin oubliees`() {
        val p = Parcours(itineraire(gares = listOf(
            GarePeage(24.6, PointGeo(48.30, 2.0005), "Gare de Fleury"),
            GarePeage(8.4, PointGeo(48.10, 2.0), ""),
            GarePeage(3.0, PointGeo(48.20, 2.05), "loin"),
        ), peages = listOf(Portion(5, 30))))
        val l = PrixPeages.peages(p)
        assertEquals(listOf("péage" to 8.4, "Gare de Fleury" to 24.6), l.map { it.nom to it.prix })
        assertTrue(l.none { it.estime })
        assertEquals(11_120.0, l[0].a, 100.0)
    }

    @Test fun `sans gare - l'entree sans prix, la sortie avec l'estimation`() {
        val l = PrixPeages.peages(Parcours(itineraire(peages = listOf(Portion(5, 30)))))
        assertEquals(2, l.size)
        assertEquals(null, l[0].prix)
        // ~27,8 km × 0,10 € = 2,78 → 3,00 € (au demi-euro).
        assertEquals(3.0, l[1].prix!!, 0.0)
        assertTrue(l[1].estime)
    }

    @Test fun `une portion sans gare de HERE garde son entree et sa sortie, a cote des gares des autres`() {
        val p = Parcours(itineraire(gares = listOf(GarePeage(8.4, PointGeo(48.10, 2.0), "Gare A")), peages = listOf(Portion(5, 12), Portion(25, 35))))
        val l = PrixPeages.peages(p)
        assertEquals(listOf("Gare A", "péage", "péage"), l.map { it.nom })
        assertEquals(null, l[1].prix)
        assertTrue(l[2].estime)
    }

    @Test fun `l'entree d'un peage ferme est montree sans prix, la gare de sortie avec le sien`() {
        val p = Parcours(itineraire(gares = listOf(GarePeage(11.9, PointGeo(48.30, 2.0), "Macon Sud")),
            entrees = listOf(EntreePeage(PointGeo(48.10, 2.0), "Villefranche"), EntreePeage(PointGeo(48.30, 2.0), "doublon")), peages = listOf(Portion(9, 31))))
        val l = PrixPeages.peages(p)
        assertEquals(listOf("Villefranche" to null, "Macon Sud" to 11.9), l.map { it.nom to it.prix })
    }

    @Test fun `l'etiquette`() {
        assertEquals("8,40 €", PrixPeages.etiquette(8.4, false))
        assertEquals("≈ 3,00 €", PrixPeages.etiquette(3.0, true))
        assertEquals("", PrixPeages.etiquette(null, true))
    }
}
