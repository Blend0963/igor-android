package work.igor.voiture.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** L'exécuteur ELM327 (essais d'obd2mqtt portés, `ObdCommandExecutorTest`), sur une fausse liaison en octets. */
class Elm327Test {
    private val journal = FauxJournal()

    @Test fun `initialise uses automatic protocol and detects it`() = runTest {
        val liaison = FausseLiaison(mapOf(
            "ATZ" to "ELM327 v1.5", "ATE0" to "OK", "ATL0" to "OK", "ATH0" to "OK", "ATSP0" to "OK", "ATAT1" to "OK",
            "0100" to "SEARCHING...\r41 00 BE 3E B8 11", "ATDPN" to "A5",
        ))
        val elm = Elm327(liaison, journal)
        val trouve = elm.initialise(ObdProtocol.AUTO, null)

        assertEquals(listOf("ATZ", "ATE0", "ATL0", "ATH0", "ATSP0", "ATAT1", "0100", "ATDPN"), liaison.envoyees)
        assertTrue(liaison.delais.getValue("0100") >= 10_000)
        assertEquals(ObdProtocol.ISO_14230_KWP_FAST, trouve)
        assertEquals(ObdProtocol.ISO_14230_KWP_FAST, elm.protocole)
    }

    @Test fun `initialise sends chosen protocol`() = runTest {
        val liaison = FausseLiaison(mapOf("ATZ" to "ELM327 v1.5", "0100" to "41 00 BE 3E B8 11", "ATDPN" to "6"))
        val elm = Elm327(liaison, journal)

        assertEquals(ObdProtocol.ISO_15765_CAN_11_500, elm.initialise(ObdProtocol.ISO_15765_CAN_11_500, null))
        assertTrue("ATSP6" in liaison.envoyees)
    }

    @Test(expected = IOException::class)
    fun `initialise fails when ECU does not answer`() = runTest {
        Elm327(FausseLiaison(mapOf("ATZ" to "ELM327 v1.5", "0100" to "UNABLE TO CONNECT")), journal).initialise(ObdProtocol.AUTO, null)
    }

    @Test(expected = IOException::class)
    fun `initialise fails when the adapter is not an ELM327`() = runTest {
        Elm327(FausseLiaison(mapOf("ATZ" to "?")), journal).initialise(ObdProtocol.AUTO, null)
    }

    @Test fun `a command goes out with a carriage return and the reply is glued back until the prompt`() = runTest {
        val liaison = FausseLiaison(mapOf("010C" to "7E8 04 41 0C 0F A0"), morceau = 3)
        assertEquals("7E8 04 41 0C 0F A0", Elm327(liaison, journal).commande("010C"))
        assertEquals(listOf("010C"), liaison.envoyees)
    }

    @Test fun `silence is a timeout, a closed link an error`() = runTest {
        val muette = FausseLiaison(repond = { null })
        val erreur = runCatching { Elm327(muette, journal).commande("010C") }.exceptionOrNull()
        assertTrue(erreur is IOException)
        assertTrue(journal.lignes.last().contains("✗"))

        val fermee = FausseLiaison().also { it.ferme() }
        assertTrue(runCatching { Elm327(fermee, journal).commande("010C") }.exceptionOrNull() is IOException)
        assertTrue(fermee.envoyees.isEmpty())
    }

    @Test fun `a late reply left by a timed-out command is dropped`() = runTest {
        var tour = 0
        val liaison = FausseLiaison(repond = { c -> if (c == "010C" && tour++ == 0) null else "41 0D 3C" })
        val elm = Elm327(liaison, journal)
        runCatching { elm.commande("010C") }
        assertEquals("41 0D 3C", elm.commande("010D"))
    }

    @Test fun `commands are logged unless the log is turned down`() = runTest {
        val elm = Elm327(FausseLiaison(mapOf("010C" to "41 0C 0F A0")), journal)
        elm.commande("010C")
        assertTrue(journal.lignes.single().startsWith("→ 010C  ← 41 0C 0F A0"))
        elm.detaille = false
        elm.commande("010C")
        assertEquals(1, journal.lignes.size)
    }

    /** Ne répond à 0100 qu'une fois [bon] choisi, comme un calculateur PSA sur la ligne K. */
    private fun parProtocole(bon: String): FausseLiaison {
        var choisi = "0"
        return FausseLiaison(repond = { c ->
            if (c.startsWith("ATSP")) choisi = c.removePrefix("ATSP")
            when {
                c == "ATZ" -> "ELM327 v2.3"
                c == "0100" && choisi == bon -> "41 00 BE 3E B8 11"
                c == "0100" -> "SEARCHING...\rUNABLE TO CONNECT"
                else -> "OK"
            }
        })
    }

    @Test fun `the 407 answers in KWP2000 fast init once the adapter search has failed`() = runTest {
        val liaison = parProtocole("5")
        val elm = Elm327(liaison, journal)

        assertEquals(ObdProtocol.ISO_14230_KWP_FAST, elm.initialise(ObdProtocol.AUTO, null))
        assertEquals(listOf("ATSP0", "ATSP5"), liaison.envoyees.filter { it.startsWith("ATSP") })
        // La session ratée est fermée avant l'essai suivant, et le protocole forcé n'est pas redemandé à l'adaptateur.
        assertTrue(liaison.envoyees.indexOf("ATPC") in liaison.envoyees.indexOf("ATSP0")..liaison.envoyees.indexOf("ATSP5"))
        assertFalse("ATDPN" in liaison.envoyees)
        assertFalse(elm.protocole!!.estCan)
        assertTrue(journal.lignes.any { it.contains("Essai du protocole") && it.contains("KWP2000") })
    }

    @Test fun `a silent ECU during the search counts as no answer, the next protocol is tried`() = runTest {
        var choisi = "0"
        val liaison = FausseLiaison(repond = { c ->
            if (c.startsWith("ATSP")) choisi = c.removePrefix("ATSP")
            when {
                c == "ATZ" -> "ELM327 v2.3"
                c == "0100" -> if (choisi == "5") "41 00 BE 3E B8 11" else null
                else -> "OK"
            }
        })
        assertEquals(ObdProtocol.ISO_14230_KWP_FAST, Elm327(liaison, journal).initialise(ObdProtocol.AUTO, null))
    }

    @Test fun `protocol that worked last time is tried first`() = runTest {
        val liaison = parProtocole("3")
        assertEquals(ObdProtocol.ISO_9141_2, Elm327(liaison, journal).initialise(ObdProtocol.AUTO, ObdProtocol.ISO_9141_2))
        assertEquals(listOf("ATSP3"), liaison.envoyees.filter { it.startsWith("ATSP") })
    }

    @Test fun `forced protocol is the only one tried`() = runTest {
        val liaison = parProtocole("5")
        val erreur = runCatching { Elm327(liaison, journal).initialise(ObdProtocol.ISO_15765_CAN_11_500, ObdProtocol.ISO_14230_KWP_FAST) }.exceptionOrNull()

        assertTrue(erreur is IOException)
        assertEquals(listOf("ATSP6"), liaison.envoyees.filter { it.startsWith("ATSP") })
    }

    @Test fun `battery voltage is read from the adapter only`() = runTest {
        val liaison = FausseLiaison(mapOf("ATRV" to "12.4V"))
        val elm = Elm327(liaison, journal)
        assertEquals(12.4, elm.tension()!!, 0.001)
        assertEquals(listOf("ATRV"), liaison.envoyees)
        assertFalse(Elm327.moteurTourne(12.4))
        assertTrue(Elm327.moteurTourne(14.1))
    }

    @Test fun `resetting the adapter wakes no ECU`() = runTest {
        val liaison = FausseLiaison(mapOf("ATZ" to "ELM327 v2.3"))
        Elm327(liaison, journal).reinitialise()
        assertEquals(listOf("ATZ", "ATE0", "ATL0", "ATH0"), liaison.envoyees)
    }
}
