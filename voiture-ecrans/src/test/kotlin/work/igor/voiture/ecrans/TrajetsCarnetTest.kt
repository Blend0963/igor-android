package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.voiture.TrajetVu
import java.util.TimeZone

/** Les lignes de l'onglet « Trajets » du carnet (croquis 147, C). */
class TrajetsCarnetTest {
    private val zone = TimeZone.getTimeZone("Europe/Paris")
    private val debut = 1_797_667_200_000L  // 19/12/2026 09:00 à Paris
    private fun t(
        km: Double? = 312.4, depart: String? = "Maison", arrivee: String? = "Lyon", peages: Double? = 24.6, estime: Boolean = false,
        carburant: Double? = 29.0, eco: Double? = 84.0, dureeMin: Long = 185,
    ) = TrajetVu("a", debut, debut + dureeMin * 60_000, km, depart, arrivee, peages, estime, 17.0, carburant, eco, true)

    @Test fun `when, where, and the figures`() {
        assertEquals("19/12 · 09:00", LignesTrajets.quand(t(), zone))
        assertEquals("Maison → Lyon", LignesTrajets.lieux(t()))
        assertEquals("312 km · 3 h 05 · péages 24,60 € · gazole ≈ 29,00 €", LignesTrajets.detail(t()))
        assertEquals(true to "53,60 €", LignesTrajets.prix(t()))
    }

    @Test fun `what is missing is left out`() {
        assertEquals("Lyon", LignesTrajets.lieux(t(depart = null)))
        assertEquals("Trajet", LignesTrajets.lieux(t(depart = null, arrivee = null)))
        assertEquals("42 min", LignesTrajets.detail(t(km = null, peages = null, carburant = null, dureeMin = 42)))
        // Un seul montant connu : le prix le dit, et le détail dit lequel.
        assertEquals("312 km · 3 h 05 · péages", LignesTrajets.detail(t(carburant = null)))
        assertEquals(true to "8,40 €", LignesTrajets.prix(t(peages = 8.4, estime = true, carburant = null)))
        assertEquals(false to "24,60 €", LignesTrajets.prix(t(carburant = null)))
        assertEquals("312 km · 3 h 05 · gazole", LignesTrajets.detail(t(peages = null)))
        assertEquals(true to "12,00 €", LignesTrajets.prix(t(peages = null, carburant = 12.0)))
        assertEquals(false to "", LignesTrajets.prix(t(peages = null, carburant = null)))
    }
}
