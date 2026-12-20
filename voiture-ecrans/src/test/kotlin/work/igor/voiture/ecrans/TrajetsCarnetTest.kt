package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals("312 km · 3 h 05 · éco 84", LignesTrajets.chiffres(t()))
        assertEquals("Péages 24,60 € · gazole ≈ 29,00 € · total ≈ 53,60 €", LignesTrajets.argent(t()))
    }

    @Test fun `what is missing is left out`() {
        assertEquals("Lyon", LignesTrajets.lieux(t(depart = null)))
        assertEquals("Trajet", LignesTrajets.lieux(t(depart = null, arrivee = null)))
        assertEquals("42 min", LignesTrajets.chiffres(t(km = null, eco = null, dureeMin = 42)))
        assertEquals("Péages ≈ 8,40 €", LignesTrajets.argent(t(peages = 8.4, estime = true, carburant = null)))
        assertEquals("gazole ≈ 12,00 €", LignesTrajets.argent(t(peages = null, carburant = 12.0)))
        assertNull(LignesTrajets.argent(t(peages = null, carburant = null)))
    }
}
