package work.igor.voiture.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FluideTest {
    /** Une dizaine de relevés par seconde (un toutes les 80 ms), comme l'OBD en KWP2000. */
    private fun releves(n: Int) = flow {
        for (i in 1..n) {
            emit(i)
            delay(80)
        }
    }

    @Test fun laPremiereValeurPartTouteDeSuite() = runTest {
        var a = -1L
        releves(1).auPlusToutesLes(250).collect { a = currentTime }
        assertEquals(0L, a)
    }

    @Test fun auPlusQuatreParSecondeEtLaDerniereNEstJamaisPerdue() = runTest {
        val recus = mutableListOf<Pair<Long, Int>>()
        releves(25).auPlusToutesLes(250).collect { recus += currentTime to it }
        // 25 relevés en 2 s : l'écran en voit 9 ou 10, pas 25.
        assertTrue("reçus : $recus", recus.size in 8..11)
        // Jamais deux plus près que 250 ms.
        recus.zipWithNext().forEach { (x, y) -> assertTrue("$x puis $y", y.first - x.first >= 250) }
        // Toujours le plus récent, et le dernier relevé arrive.
        assertEquals(25, recus.last().second)
        assertEquals(recus.map { it.second }.sorted(), recus.map { it.second })
    }

    @Test fun rienNeSePerdQuandLesRelevesSontRares() = runTest {
        val f = flow { emit(1); delay(600); emit(2); delay(600); emit(3) }
        assertEquals(listOf(1, 2, 3), f.auPlusToutesLes(250).toList())
    }

    @Test fun lesRythmes() {
        // Une seconde pour ce que le pilote donne chaque seconde ; un quart de seconde pour l'OBD.
        assertEquals(1_000, Fluidite.SUIVI_MS)
        assertTrue(Fluidite.COURT_MS < Fluidite.SUIVI_MS)
        assertTrue(Fluidite.ECRAN_MS <= 250L)
    }
}
