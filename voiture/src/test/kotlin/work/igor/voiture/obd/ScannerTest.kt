package work.igor.voiture.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le balayage des mesures (essais d'obd2mqtt portés, `PidScannerTest`) ; le cache vit dans la `Memoire`. */
class ScannerTest {
    private val memoire = FausseMemoire()
    private fun scanner(l: FausseLiaison) = Scanner(Elm327(l, FauxJournal()), memoire)

    @Test fun `support bitmasks give the pids in a few requests`() = runTest {
        // 0100 : PID 04, 05 (octet 0 = 0x18) et 0C, 0D (octet 1 = 0x18) ; 0x20 n'est pas annoncé
        val liaison = FausseLiaison(mapOf("0100" to "41 00 18 18 00 00", "ATRV" to "12.4V"))
        val trouvees = scanner(liaison).mesures()

        assertEquals(setOf(0x04, 0x05, 0x0C, 0x0D, PidRegistry.ADAPTER_VOLTAGE), trouvees)
        assertEquals(listOf("0100", "ATRV"), liaison.envoyees)
        assertEquals(trouvees, ChoixMesures.connues(memoire))
    }

    @Test fun `next bitmask is read only when announced`() = runTest {
        val liaison = FausseLiaison(mapOf("0100" to "41 00 00 10 00 01", "0120" to "41 20 00 02 00 00"))
        assertEquals(setOf(0x0C, 0x2F), scanner(liaison).mesures())
        assertFalse("0140" in liaison.envoyees)
    }

    @Test fun `falls back to probing each pid without bitmask`() = runTest {
        val liaison = FausseLiaison(mapOf("010C" to "41 0C 0F A0", "010D" to "41 0D 3C", "0105" to "41 05 7B", "ATRV" to "12.4V"))
        var dernier = 0 to 0
        val trouvees = Scanner(Elm327(liaison, FauxJournal()), memoire) { fait, total -> dernier = fait to total }.mesures()

        assertEquals(setOf(0x05, 0x0C, 0x0D, PidRegistry.ADAPTER_VOLTAGE), trouvees)
        assertEquals(trouvees, ChoixMesures.connues(memoire))
        assertEquals(249 to 249, dernier)
    }

    @Test fun `cached pids are returned without probing the car, unless forced`() = runTest {
        ChoixMesures.gardeConnues(memoire, setOf(0x0C, 0x0D))
        val liaison = FausseLiaison(mapOf("0100" to "41 00 18 00 00 00"))

        assertEquals(setOf(0x0C, 0x0D), scanner(liaison).mesures())
        assertTrue(liaison.envoyees.isEmpty())
        assertEquals(setOf(0x04, 0x05), scanner(liaison).mesures(force = true))
        assertEquals(setOf(0x04, 0x05), ChoixMesures.connues(memoire))
    }

    @Test fun `slow pids default to every discovered pid that is not fast`() {
        ChoixMesures.gardeConnues(memoire, setOf(0x0C, 0x0D, 0x05, 0x0F, 0x33))

        assertEquals(ChoixMesures.RAPIDES_PAR_DEFAUT, ChoixMesures.rapides(memoire))
        assertEquals(setOf(0x0F, 0x33), ChoixMesures.lentes(memoire))
    }

    @Test fun `a chosen selection replaces the defaults`() {
        ChoixMesures.gardeConnues(memoire, setOf(0x0C, 0x0D, 0x05, 0x0F, 0x33))
        ChoixMesures.garde(memoire, rapides = setOf(0x0C), lentes = setOf(0x33))

        assertEquals(setOf(0x0C), ChoixMesures.rapides(memoire))
        assertEquals(setOf(0x33), ChoixMesures.lentes(memoire))
        // Ce qui est lu : seulement ce que la voiture connaît.
        ChoixMesures.gardeConnues(memoire, setOf(0x0C))
        assertEquals(listOf(0x0C) to emptyList<Int>(), ChoixMesures.aLire(memoire))
    }

    @Test fun `status pids are not kept as measurements`() = runTest {
        // 0100 : 01 (état des moniteurs), 04, 05 (octet 0 = 0x98) ; 12, 13 (octet 2 = 0x60) ; 1C (octet 3 = 0x10)
        assertEquals(setOf(0x04, 0x05), scanner(FausseLiaison(mapOf("0100" to "41 00 98 00 60 10"))).mesures())
    }

    @Test fun `status pids saved by older versions are dropped from the cache`() {
        memoire.ecrit(ChoixMesures.CLE_CONNUES, "1,4,C,12,13,1C,24,4F")
        assertEquals(setOf(0x04, 0x0C, 0x24), ChoixMesures.connues(memoire))
    }

    @Test fun `mode 22 is skipped while its registry is empty, its parser still reads a reply`() = runTest {
        val liaison = FausseLiaison()
        assertTrue(Mode22Scanner(Elm327(liaison, FauxJournal()), memoire).mesures().isEmpty())
        assertTrue(liaison.envoyees.isEmpty())
        assertEquals(listOf(0x5A), Mode22Scanner.extrait("62 F4 05 5A", 0xF405)!!.map { it.toInt() })
        assertEquals(null, Mode22Scanner.extrait("7F 22 31", 0xF405))
        assertEquals(0x1234.toDouble(), Mode22Registry.getOrUnknown(0xF405).formula(byteArrayOf(0x12, 0x34)), 0.0)
    }

    @Test fun `a forced mode 22 scan keeps what answered`() = runTest {
        val liaison = FausseLiaison(mapOf("22F405" to "62 F4 05 5A"))
        val trouve = Mode22Scanner(Elm327(liaison, FauxJournal()), memoire).mesures(force = true)
        assertEquals(setOf(0xF405), trouve.keys)
        assertEquals(256, liaison.envoyees.size)
        // Gardé : le balayage suivant ne redemande rien.
        val autre = FausseLiaison()
        assertEquals(setOf(0xF405), Mode22Scanner(Elm327(autre, FauxJournal()), memoire).mesures().keys)
        assertTrue(autre.envoyees.isEmpty())
    }
}
