package work.igor.voiture.obd

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts

/** La trame figée (mode 02), le numéro de série (mode 09) et les codes apparus. Numéros inventés. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuestionsRaresTest {
    private val memoire = FausseMemoire()
    private val journal = FauxJournal()
    private fun defauts(codes: List<String>, attente: List<String> = emptyList()) =
        Defauts(false, codes.map { CodeDefaut(it, "d $it") }, attente.map { CodeDefaut(it, "d $it") }, emptyList(), 5_000, null)

    private val figee = mapOf("020200" to "42 02 00 02 99", "020C00" to "42 0C 00 24 18", "020D00" to "42 0D 00 5A", "020400" to "42 04 00 CC", "020B00" to "NO DATA", "021000" to "42 10 00 0F A0", "020500" to "42 05 00 7B")

    @Test fun `la trame figee du code, ce que la voiture ne dit pas manque`() = runTest {
        val l = FausseLiaison(figee)
        assertEquals(mapOf("0C" to 2310.0, "0D" to 90.0, "04" to 80.0, "10" to 40.0, "05" to 83.0), QuestionsRares(memoire).figee(Elm327(l, journal), "P0299"))
    }

    @Test fun `la trame d'un autre code n'est pas prise`() = runTest {
        val l = FausseLiaison(figee)
        assertTrue(QuestionsRares(memoire).figee(Elm327(l, journal), "P0401").isEmpty())
        assertEquals(listOf("020200"), l.envoyees)
    }

    @Test fun `NO DATA, reponse negative ou silence, trois fois puis plus jamais`() = runTest {
        for (r in listOf("NO DATA", "7F 02 12", null)) {
            val l = FausseLiaison(repond = { r })
            val q = QuestionsRares(memoire); val elm = Elm327(l, journal)
            val t = currentTime
            assertTrue(q.figee(elm, "P0299").isEmpty())
            assertTrue("${currentTime - t}", currentTime - t <= QuestionsRares.DELAI_MS)
            repeat(4) { assertTrue(q.figee(elm, "P0401").isEmpty()) }
            assertEquals("$r", 3, l.envoyees.size)
        }
    }

    @Test fun `un refus passager ne prive pas du code suivant`() = runTest {
        var muet = true
        val l = FausseLiaison(repond = { if (muet) "NO DATA" else figee[it] ?: "NO DATA" })
        val q = QuestionsRares(memoire); val elm = Elm327(l, journal)
        assertTrue(q.figee(elm, "P0299").isEmpty())
        muet = false
        assertEquals(2310.0, q.figee(elm, "P0299")["0C"])
    }

    private val can = "014\r0: 49 02 01 56 46 33\r1: 41 42 43 31 32 33 34\r2: 35 36 37 38 39 30 31"
    private val kwp = "49 02 01 00 00 00 56\r49 02 02 46 33 41 42\r49 02 03 43 31 32 33\r49 02 04 34 35 36 37\r49 02 05 38 39 30 31"

    @Test fun `le numero de serie, CAN et KWP`() {
        assertEquals("VF3ABC12345678901", QuestionsRares.decodeSerie(can))
        assertEquals("VF3ABC12345678901", QuestionsRares.decodeSerie(kwp))
        for (r in listOf("NO DATA", "7F 09 11", "", "49 02 01 00 00 00 56")) assertNull(r, QuestionsRares.decodeSerie(r))
    }

    @Test fun `le numero lu une fois, garde, et jamais au journal`() = runTest {
        val l = FausseLiaison(mapOf("0902" to can)); val elm = Elm327(l, journal)
        QuestionsRares(memoire).run { litSerie(elm); litSerie(elm); assertEquals("VF3ABC12345678901", serie) }
        QuestionsRares(memoire).run { litSerie(elm); assertEquals("VF3ABC12345678901", serie); oublie(); assertNull(serie) }
        assertEquals(listOf("0902"), l.envoyees)
        assertFalse(journal.lignes.any { "56 46" in it || "VF3" in it })
    }

    @Test fun `une voiture muette, une fois par demarrage, trois demarrages`() = runTest {
        val l = FausseLiaison(); val elm = Elm327(l, journal)
        repeat(5) { QuestionsRares(memoire).run { litSerie(elm); litSerie(elm) } }
        assertEquals(3, l.envoyees.size)
    }

    @Test fun `les codes apparus, rien a la premiere lecture de l'application`() {
        assertTrue(CodesApparus.depuis(null, defauts(listOf("P0299"))).isEmpty())
        val vide = CodesApparus.empreinte(defauts(emptyList()))
        val c = CodesApparus.depuis(vide, defauts(listOf("P0299"), listOf("P0299", "P0401")))
        assertEquals(listOf("P0299" to false, "P0401" to true), c.map { it.code to it.attente })
        assertEquals(5_000L, c[0].a)
        assertEquals("d P0299", c[0].description)
        // En attente, puis enregistré : déjà connu
        assertTrue(CodesApparus.depuis(CodesApparus.empreinte(defauts(emptyList(), listOf("P0299"))), defauts(listOf("P0299"))).isEmpty())
    }
}
