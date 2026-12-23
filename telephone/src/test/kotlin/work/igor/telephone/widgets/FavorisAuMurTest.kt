package work.igor.telephone.widgets

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.Delivery
import work.igor.commun.explorer.FavoriTransport

@OptIn(ExperimentalCoroutinesApi::class)
class FavorisAuMurTest {
    private val f = FavoriTransport("Mairie", 45.5, 4.8, "bus", "4", "Centre", "#aa0000")

    @Test fun `envoyes au demarrage et a chaque changement, la liste vide comprise`() = runTest {
        val flux = MutableStateFlow(listOf(f)); val vus = mutableListOf<Int>()
        FavorisAuMur.branche(backgroundScope, flux) { vus += it.size; Delivery.Done }
        runCurrent(); assertEquals(listOf(1), vus)
        flux.value = emptyList(); runCurrent(); assertEquals(listOf(1, 0), vus)
    }

    @Test fun `un appareil sans favori n'efface rien en demarrant`() = runTest {
        val flux = MutableStateFlow(emptyList<FavoriTransport>()); val vus = mutableListOf<Int>()
        FavorisAuMur.branche(backgroundScope, flux) { vus += it.size; Delivery.Done }
        runCurrent(); assertEquals(emptyList<Int>(), vus)
        flux.value = listOf(f); runCurrent(); assertEquals(listOf(1), vus)
    }

    @Test fun `une panne se retente, un refus jamais`() = runTest {
        var n = 0
        FavorisAuMur.branche(backgroundScope, MutableStateFlow(listOf(f))) { n++; if (n < 3) error("hors ligne") else Delivery.Done }
        advanceTimeBy(3_600_000); runCurrent(); assertEquals(3, n)
        var refus = 0
        FavorisAuMur.branche(backgroundScope, MutableStateFlow(listOf(f))) { refus++; Delivery.NotAllowed }
        advanceTimeBy(3_600_000); runCurrent(); assertEquals(1, refus)
    }
}
