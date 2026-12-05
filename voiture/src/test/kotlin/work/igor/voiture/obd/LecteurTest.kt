package work.igor.voiture.obd

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** La lecture en boucle (essais d'obd2mqtt portés, `PidPollerTest`) : rapides à la suite, lentes étalées. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LecteurTest {
    private fun hex(pid: Int) = pid.toString(16).padStart(2, '0').uppercase()
    private fun liaisonPour(pids: Collection<Int>) = FausseLiaison(pids.associate { "01${hex(it)}" to "41 ${hex(it)} 10 20" }, morceau = 64)
    private fun elm(l: FausseLiaison) = Elm327(l, FauxJournal()).also { it.detaille = false }

    @Test fun `reads fast pids back to back and spreads slow pids over time`() = runTest {
        val lentes = (0x04..0x07).toList()  // 4 lentes : une toutes les 2,5 s
        val liaison = liaisonPour(lentes + 0x0C)
        val lecteur = Lecteur(elm(liaison), listOf(0x0C), lentes, FausseHorloge { testScheduler.currentTime })

        // Adaptateur instantané : cycles de 100 ms. 0C + première lente, 24 cycles de 0C, puis 0C + deuxième lente.
        val lues = lecteur.mesures().take(2 + 24 + 2).toList()

        assertEquals(28, lues.size)
        assertEquals(listOf("010C", "0104"), liaison.envoyees.take(2))
        assertEquals(List(24) { "010C" }, liaison.envoyees.subList(2, 26))
        assertEquals(listOf("010C", "0105"), liaison.envoyees.subList(26, 28))
        // Chaque mesure porte sa valeur et l'heure de sa lecture.
        assertEquals(0x0C, lues[0].pid); assertEquals(1032.0, lues[0].valeur, 0.0); assertEquals(0L, lues[0].a)
        assertEquals(2_500L, lues[27].a)
    }

    @Test fun `every slow pid is read within the slow interval`() = runTest {
        val lentes = (0x04..0x10).toList()
        val liaison = liaisonPour(lentes)
        Lecteur(elm(liaison), emptyList(), lentes, FausseHorloge { testScheduler.currentTime }).mesures().take(lentes.size).toList()

        assertEquals(lentes.toSet(), liaison.envoyees.map { it.removePrefix("01").toInt(16) }.toSet())
        assertTrue(testScheduler.currentTime < Lecteur.LENTES_MS)
    }

    @Test fun `reports the cycle duration once a cycle has ended`() = runTest {
        val lecteur = Lecteur(elm(liaisonPour(listOf(0x0C, 0x0D))), listOf(0x0C, 0x0D), emptyList(), FausseHorloge { testScheduler.currentTime })
        assertNull(lecteur.cycleMs.value)

        lecteur.mesures().take(2 * 3).toList()

        assertEquals(0L, lecteur.cycleMs.value)  // adaptateur instantané
    }

    @Test fun `the adapter voltage is read with ATRV among the others`() = runTest {
        val liaison = FausseLiaison(mapOf("010C" to "41 0C 0F A0", "ATRV" to "14.1V"), morceau = 64)
        val lues = Lecteur(elm(liaison), listOf(0x0C, PidRegistry.ADAPTER_VOLTAGE), emptyList(), FausseHorloge { testScheduler.currentTime })
            .mesures().take(2).toList()
        assertEquals(listOf(1000.0, 14.1), lues.map { it.valeur })
    }

    @Test fun `five failures in a row mean the link is lost, an unanswered pid does not`() = runTest {
        // « NO DATA » n'est pas une panne : on continue.
        val sansDonnee = FausseLiaison(mapOf("010C" to "41 0C 0F A0"), morceau = 64)
        assertEquals(3, Lecteur(elm(sansDonnee), listOf(0x0C, 0x0D), emptyList(), FausseHorloge { testScheduler.currentTime }).mesures().take(3).toList().size)

        val muette = FausseLiaison(repond = { null })
        val erreur = runCatching { Lecteur(elm(muette), listOf(0x0C), emptyList(), FausseHorloge { testScheduler.currentTime }).mesures().toList() }.exceptionOrNull()
        assertTrue(erreur is IOException)
        assertEquals(5, muette.envoyees.size)
    }
}
