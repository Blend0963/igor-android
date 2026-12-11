// Igor Connect (AGPL-3.0, voir LICENSE) : les données satellites, de bout en bout : la (fausse) montre demande, Igor
// envoie le fichier choisi, Connect le sert. Fichiers fabriqués ici (en-tête vrai, contenu inventé).
package work.igor.connect

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EffacerAgps
import work.igor.connect.contrat.ResultatAgps
import work.igor.connect.montre.FausseMontre
import java.io.File
import java.time.ZoneOffset

class PiloteAgpsTest {
    @get:Rule val dossier = TemporaryFolder()

    private val maintenant = 1_796_500_000_000L
    private val chemin = "/ephemeris/cpe/sony/lle-7day.bin"
    private val adresse = "https://api.gcs.garmin.com$chemin?key=XXX"
    private val cpe = ByteArray(800) { 5 }.also { it[0] = 0x2a; it[1] = 0x12; it[2] = 0xa0.toByte(); it[3] = 0x02 }

    private class Banc(val pilote: Pilote, val liaison: PiloteTest.FausseLiaison, val client: PiloteTest.FauxClient, val journal: Journal) {
        fun dernierEtat() = client.messages.filterIsInstance<AgpsEtat>().lastOrNull()
    }

    private fun TestScope.banc(): Banc {
        val depot = Depot(File(dossier.root, "depot"), { maintenant })
        val liaison = PiloteTest.FausseLiaison()
        val journal = Journal(File(dossier.root, "journal.txt"), { testScheduler.currentTime })
        val pilote = Pilote(depot, liaison, journal, { maintenant }, backgroundScope, StandardTestDispatcher(testScheduler), ZoneOffset.UTC)
        val client = PiloteTest.FauxClient()
        pilote.client = client
        pilote.demarrer()
        return Banc(pilote, liaison, client, journal)
    }

    private fun TestScope.attendre(condition: () -> Boolean) {
        repeat(1_200) {
            if (condition()) return
            advanceTimeBy(100)
            runCurrent()
        }
        assertTrue("condition jamais remplie", condition())
    }

    private fun FausseMontre.reponseBrute(): GdiHttp.RawResourceResponse =
        reponsesProtobuf.last { it.hasConnectIqHttpService() }.connectIqHttpService.rawResourceResponse

    @Test fun demandeFichierPuisService() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }

        // 1. La montre demande : refusée, mais le chemin est noté et dit à Igor.
        montre.demanderRessourceBrute(adresse, demande = 90)
        attendre { b.dernierEtat()?.chemins?.isNotEmpty() == true }
        assertEquals(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT, montre.reponseBrute().status)
        assertEquals(chemin, b.dernierEtat()!!.chemins.single().chemin)
        assertEquals(ResultatAgps.ABSENT, b.dernierEtat()!!.chemins.single().resultat)

        // 2. Igor envoie le fichier choisi par l'utilisateur.
        b.pilote.agps(DonneesAgps(chemin, cpe.size.toLong()), cpe)
        attendre { b.dernierEtat()?.chemins?.single()?.taille == cpe.size.toLong() }

        // 3. La montre redemande : elle le reçoit.
        montre.demanderRessourceBrute(adresse, demande = 91)
        attendre { b.dernierEtat()?.chemins?.single()?.resultat == ResultatAgps.SERVI }
        assertEquals(200, montre.reponseBrute().httpStatusCode)
        assertArrayEquals(cpe, montre.reponseBrute().resourceData.toByteArray())
        assertTrue(b.journal.derniers(50).any { it.evenement == Evenement.AgpsServi })

        // 4. « Retirer » : le fichier s'en va.
        b.pilote.recevoir(EffacerAgps(chemin))
        attendre { b.dernierEtat()?.chemins?.single()?.taille == null }
    }

    @Test fun fichierRefuseDitPourquoi() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        montre.demanderRessourceBrute(adresse, demande = 92)
        attendre { b.dernierEtat() != null }
        b.pilote.agps(DonneesAgps(chemin, 10), ByteArray(10))
        attendre { b.dernierEtat()?.chemins?.single()?.refus == ResultatAgps.FORMAT }
        assertNull(b.dernierEtat()!!.chemins.single().taille)
        assertTrue(b.journal.derniers(50).any { it.evenement == Evenement.AgpsRefuse })
    }

    @Test fun igorRecoitLEtatALaLiaison() = runTest {
        val b = banc()
        b.pilote.annoncer()
        assertTrue(b.client.messages.any { it is AgpsEtat })
    }
}
