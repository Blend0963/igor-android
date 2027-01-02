package work.igor.voiture.ecrans.bord

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.CarnetVu
import work.igor.voiture.ecrans.PleinVoiture
import work.igor.voiture.ecrans.PleinVu
import work.igor.voiture.ecrans.route.Reservoir

class CarburantReglesTest {
    private val t = 1_767_366_000_000L // 2 janvier 2026
    private val zone = TimeZone.getTimeZone("UTC")
    private fun page(r: Reservoir?, b: BordVu, pleins: List<PleinVu>, eur: Double?) =
        CarburantRegles.vue(b, r, 7.0, CarnetVu(t, 1, emptyList(), eur, emptyList(), pleins, null, emptyList()), null, t, zone)

    @Test fun `le mois compte ses seuls pleins`() {
        val p = page(Reservoir(28, 550), BordVu(autonomieKm = 550.0), listOf(PleinVu("2026-01-02", 45.0, 78.71), PleinVu("2025-12-09", 36.0, 63.43)), 78.71)
        assertEquals("45 L · 1 plein", CarburantRegles.sousMois(p)); assertEquals(38.0, p.litres!!, 0.0); assertTrue(!p.reserve)
        assertEquals("", CarburantRegles.sousMois(page(null, BordVu(), emptyList(), 12.0)))
    }

    @Test fun `sans lecture, rien d'invente, et la reserve sous 100 km`() {
        assertNull(page(null, BordVu(), emptyList(), null).litres); assertEquals("autonomie inconnue", CarburantRegles.source(BordVu(), t))
        assertTrue(page(Reservoir(60, 80), BordVu(autonomieKm = 80.0), emptyList(), null).reserve)
    }

    @Test fun `d'ou viennent les litres et le prix`() {
        val p = PleinVoiture("station des Tilleuls", "Gazole", 1.749, 1, 45.0, gainKm = 640)
        assertEquals("station des Tilleuls · gazole", CarburantRegles.prixDe(p)); assertEquals("dernier prix noté", CarburantRegles.prixDe(p.copy(prixStation = false)))
        assertEquals(1.759, p.changePrix(1).prix!!, 1e-9); assertEquals("1,749 €/L", CarburantRegles.parLitre(45.0, 78.71))
    }
}
