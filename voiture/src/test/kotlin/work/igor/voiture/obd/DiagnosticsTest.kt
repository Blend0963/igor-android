package work.igor.voiture.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Moniteur
import java.io.IOException

/** Les défauts (essais d'obd2mqtt portés, `DiagnosticsTest`) et l'effacement refusé moteur tournant. */
class DiagnosticsTest {
    private val horloge = FausseHorloge(a = 1_765_000_000_000)
    private fun lecteur(l: FausseLiaison) = LecteurDefauts(Elm327(l, FauxJournal()), horloge)

    @Test fun `decodes the four code families`() {
        assertEquals("P0133", DtcParser.decode(0x01, 0x33))
        assertEquals("P0420", DtcParser.decode(0x04, 0x20))
        assertEquals("C0123", DtcParser.decode(0x41, 0x23))
        assertEquals("B1234", DtcParser.decode(0x92, 0x34))
        assertEquals("U0100", DtcParser.decode(0xC1, 0x00))
        assertEquals("P242F", DtcParser.decode(0x24, 0x2F))
    }

    @Test fun `parses single frame CAN reply with count byte`() {
        assertEquals(listOf("P0133", "P0420"), DtcParser.parse("43 02 01 33 04 20", 0x03, isCan = true))
    }

    @Test fun `parses CAN reply without codes`() {
        assertEquals(emptyList<String>(), DtcParser.parse("43 00", 0x03, isCan = true))
    }

    @Test fun `parses multi-frame CAN reply ignoring padding`() {
        val reponse = "00A\r0: 43 04 01 33 04 20\r1: 01 71 02 99 00 00 00"
        assertEquals(listOf("P0133", "P0420", "P0171", "P0299"), DtcParser.parse(reponse, 0x03, isCan = true))
    }

    @Test fun `parses KWP replies with three codes per line`() {
        val reponse = "43 01 33 04 20 01 71\r43 03 00 00 00 00 00"
        assertEquals(listOf("P0133", "P0420", "P0171", "P0300"), DtcParser.parse(reponse, 0x03, isCan = false))
    }

    @Test fun `guesses framing when protocol is unknown`() {
        assertEquals(listOf("P0301"), DtcParser.parse("43 01 03 01", 0x03, isCan = null))
        assertEquals(listOf("P0301"), DtcParser.parse("43 03 01 00 00 00 00", 0x03, isCan = null))
    }

    @Test fun `pending codes use mode 07 reply`() {
        assertEquals(listOf("P0128"), DtcParser.parse("47 01 01 28", 0x07, isCan = true))
        assertEquals(emptyList<String>(), DtcParser.parse("43 01 01 28", 0x07, isCan = true))
    }

    @Test fun `no data gives no codes`() {
        assertEquals(emptyList<String>(), DtcParser.parse("NO DATA", 0x03, isCan = true))
        assertEquals(emptyList<String>(), DtcParser.parse("SEARCHING...\rUNABLE TO CONNECT", 0x03, isCan = null))
    }

    @Test fun `readiness for a petrol engine`() {
        val (voyant, moniteurs) = ReadinessParser.parse(byteArrayOf(0x82.toByte(), 0x47, 0x61, 0x01))!!
        assertTrue(voyant)
        assertEquals(
            listOf(
                Moniteur("Ratés d'allumage", true), Moniteur("Système carburant", true), Moniteur("Composants", false),
                Moniteur("Catalyseur", false), Moniteur("Sonde lambda", true), Moniteur("Chauffage sonde lambda", true),
            ),
            moniteurs,
        )
    }

    @Test fun `readiness for a diesel engine uses compression names`() {
        val (voyant, moniteurs) = ReadinessParser.parse(byteArrayOf(0x00, 0x08, 0xC0.toByte(), 0x40))!!
        assertFalse(voyant)
        assertEquals(listOf(Moniteur("Filtre à particules", false), Moniteur("EGR / distribution variable", true)), moniteurs)
    }

    @Test fun `reader collects MIL, stored and pending codes, with their descriptions`() = runTest {
        val liaison = FausseLiaison(mapOf("0101" to "41 01 81 07 65 20", "03" to "43 01 03 01 00 00 00 00", "07" to "47 00 00 00 00 00 00"))
        val defauts = lecteur(liaison).lit()

        assertEquals(true, defauts.voyant)
        assertEquals(listOf(CodeDefaut("P0301", "Ratés d'allumage cylindre 1")), defauts.codes)
        assertEquals(emptyList<CodeDefaut>(), defauts.enAttente)
        assertEquals(listOf("Sonde lambda"), defauts.moniteurs.filterNot { it.complet }.map { it.nom })
        assertEquals(1_765_000_000_000, defauts.a)
        assertNull(defauts.effacement)
    }

    @Test fun `a KWP2000 ECU's codes are read three per line once the protocol is known`() = runTest {
        var choisi = "0"
        val liaison = FausseLiaison(repond = { c ->
            if (c.startsWith("ATSP")) choisi = c.removePrefix("ATSP")
            when (c) {
                "ATZ" -> "ELM327 v2.3"
                "0100" -> if (choisi == "5") "41 00 BE 3E B8 11" else "UNABLE TO CONNECT"
                "03" -> "43 13 51 00 00 00 00"
                "07", "0101" -> "NO DATA"
                else -> "OK"
            }
        })
        val elm = Elm327(liaison, FauxJournal())
        elm.initialise(ObdProtocol.AUTO, null)
        val defauts = LecteurDefauts(elm, horloge).lit()

        assertNull(defauts.voyant)
        assertEquals(listOf("P1351"), defauts.codes.map { it.code })
        assertTrue(defauts.codes.single().description.contains("Peugeot"))
    }

    @Test fun `clear reports success and ECU refusal`() = runTest {
        assertTrue(lecteur(FausseLiaison(mapOf("04" to "44"))).efface(regime = 0.0).reussi)
        val refuse = lecteur(FausseLiaison(mapOf("04" to "7F 04 22"))).efface(regime = null)
        assertFalse(refuse.reussi)
        assertTrue(refuse.message.contains("coupez le moteur"))
        assertFalse(lecteur(FausseLiaison()).efface(regime = 0.0).reussi)
    }

    @Test fun `clearing is refused while the engine runs, nothing is sent to the car`() = runTest {
        val liaison = FausseLiaison(mapOf("04" to "44"))
        val lecteur = lecteur(liaison)
        val refuse = lecteur.efface(regime = 820.0)

        assertFalse(refuse.reussi)
        assertTrue(refuse.message.contains("Moteur tournant"))
        assertEquals(1_765_000_000_000, refuse.a)
        assertTrue(liaison.envoyees.isEmpty())
        // Moteur arrêté (contact mis) : l'effacement part, avec un délai long.
        assertTrue(lecteur.efface(regime = 0.0).reussi)
        assertEquals(listOf("04"), liaison.envoyees)
        assertEquals(10_000L, liaison.delais["04"])
    }

    @Test fun `the last clearing rides along with the next readings, a dead link is a failed clearing`() = runTest {
        val liaison = FausseLiaison(mapOf("04" to "44", "03" to "43 00"))
        val lecteur = lecteur(liaison)
        val fait = lecteur.efface(regime = null)
        horloge.a += 60_000
        val defauts = lecteur.lit()
        assertEquals(fait, defauts.effacement)
        assertEquals(fait.a + 60_000, defauts.a)

        val panne = lecteur(FausseLiaison(repond = { null })).efface(regime = 0.0)
        assertFalse(panne.reussi)
        assertTrue(panne.message.startsWith("Erreur"))
    }

    @Test fun `describes known codes and falls back by range`() {
        assertEquals("Ratés d'allumage cylindre 1", DtcDescriptions.describe("P0301"))
        assertEquals("Efficacité du catalyseur sous le seuil (banc 1)", DtcDescriptions.describe("P0420"))
        assertEquals("Sonde lambda (banc 1, sonde 2) — chauffage — circuit", DtcDescriptions.describe("P0141"))
        assertEquals("Injecteur cylindre 10 — circuit", DtcDescriptions.describe("P0210"))
        assertEquals("Capteur pression rampe carburant — signal haut", DtcDescriptions.describe("P0193"))
        assertTrue(DtcDescriptions.describe("P1351").contains("Peugeot"))
        assertTrue(DtcDescriptions.describe("U0100").contains("Réseau"))
        assertEquals("Allumage ou ratés d'allumage", DtcDescriptions.describe("P0399"))
    }

    @Test fun `une erreur de l'adaptateur aux modes 03 ou 07 leve une erreur au lieu de dire aucun code`() = runTest {
        for (erreur in listOf("UNABLE TO CONNECT", "BUS ERROR", "CAN ERROR", "BUS INIT: ...ERROR", "SEARCHING...\rUNABLE TO CONNECT")) {
            val au03 = FausseLiaison(mapOf("0101" to "41 01 00 07 65 00", "03" to erreur, "07" to "47 00"))
            assertTrue("03 : $erreur", runCatching { lecteur(au03).lit() }.exceptionOrNull() is IOException)
            val au07 = FausseLiaison(mapOf("0101" to "41 01 00 07 65 00", "03" to "43 00", "07" to erreur))
            assertTrue("07 : $erreur", runCatching { lecteur(au07).lit() }.exceptionOrNull() is IOException)
        }
    }

    @Test fun `un calculateur qui ne repond a rien leve une erreur`() = runTest {
        // « NO DATA » aux trois demandes : le contact est coupé, ce n'est pas « aucun code »
        assertTrue(runCatching { lecteur(FausseLiaison()).lit() }.exceptionOrNull() is IOException)
    }

    @Test fun `NO DATA d'un calculateur qui repond par ailleurs reste l'absence normale de codes`() = runTest {
        // Le voyant est lu : « NO DATA » aux modes 03 et 07 veut dire « rien à signaler » (comme dans obd2mqtt)
        val d = lecteur(FausseLiaison(mapOf("0101" to "41 01 00 07 65 00"))).lit()
        assertEquals(false, d.voyant)
        assertTrue(d.codes.isEmpty() && d.enAttente.isEmpty())
        // Le mode 03 répond « aucun code » : « NO DATA » à 01 01 et au mode 07 (calculateur KWP ancien) n'est pas une erreur
        val kwp = lecteur(FausseLiaison(mapOf("03" to "43 00 00 00 00 00 00"))).lit()
        assertNull(kwp.voyant)
        assertTrue(kwp.codes.isEmpty() && kwp.enAttente.isEmpty())
    }

    @Test fun `le message d'une panne d'effacement ne porte ni adresse Bluetooth ni adresse de site`() = runTest {
        val panne = lecteur(FausseLiaison(repond = { throw IOException("socket aa:bb:cc:dd:ee:ff fermé par 192.0.2.7") })).efface(regime = 0.0)
        assertFalse(panne.reussi)
        assertEquals("Erreur : socket …:EE:FF fermé par (adresse)", panne.message)
    }
}
