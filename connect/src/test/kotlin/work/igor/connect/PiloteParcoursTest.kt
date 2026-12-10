// Igor Connect (AGPL-3.0, voir LICENSE) : un parcours d'Igor, envoyé à la (fausse) montre par le pilote.
package work.igor.connect

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.EtapeParcours
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.PointsFichier
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.fit.ParcoursFit
import work.igor.connect.montre.FausseMontre
import java.io.File
import java.time.ZoneOffset

class PiloteParcoursTest {
    @get:Rule val dossier = TemporaryFolder()

    private val maintenant = 1_796_500_000_000L
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"
    private val M = 1.0 / 111_195.0

    private val lat = DoubleArray(300) { 45.1234567 + it * 10 * M }
    private val lon = DoubleArray(300) { 5.7654321 + 0.0003 * Math.sin(it / 9.0) }
    private val ele = DoubleArray(300) { 1000.0 + it }
    private val octets = PointsFichier.ecris(lat, lon, ele)
    private val demande = EnvoyerParcours(id, "Lac Blanc", true, 300)

    private class Banc(val pilote: Pilote, val liaison: PiloteTest.FausseLiaison, val client: PiloteTest.FauxClient, val journal: Journal) {
        fun etats() = client.messages.filterIsInstance<ParcoursEtat>()
    }

    private fun TestScope.banc(relire: (ByteArray, DoubleArray, DoubleArray) -> Boolean = ParcoursFit::relis): Banc {
        val depot = Depot(File(dossier.root, "depot"), { maintenant })
        val liaison = PiloteTest.FausseLiaison()
        val journal = Journal(File(dossier.root, "journal.txt"), { testScheduler.currentTime })
        val io = StandardTestDispatcher(testScheduler)
        val pilote = Pilote(depot, liaison, journal, { maintenant }, backgroundScope, io, ZoneOffset.UTC, relire = relire)
        val client = PiloteTest.FauxClient()
        pilote.client = client
        pilote.demarrer()
        etatsVus = { client.messages.filterIsInstance<ParcoursEtat>().toString() }
        return Banc(pilote, liaison, client, journal)
    }

    private var etatsVus: () -> String = { "" }
    private fun TestScope.attendre(condition: () -> Boolean) {
        repeat(1_200) {
            if (condition()) return
            advanceTimeBy(100)
            runCurrent()
        }
        assertTrue("condition jamais remplie : " + etatsVus(), condition())
    }

    private fun TestScope.brancher(b: Banc, parcours: Boolean = true): FausseMontre {
        val montre = FausseMontre(capacitesEnPlus = if (parcours) setOf(GarminCapability.COURSE_DOWNLOAD) else emptySet())
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        // La synchronisation de la connexion d'abord (la fausse montre la laisse filer jusqu'au délai).
        attendre { b.journal.derniers(50).any { it.evenement == Evenement.SynchroFinie } }
        return montre
    }

    @Test fun parcoursEnvoye() = runTest {
        val b = banc()
        val montre = brancher(b)
        b.pilote.parcours(demande, octets)
        attendre { b.etats().lastOrNull()?.etape == EtapeParcours.Envoye }
        // Arrivé sur la montre : un FIT de parcours qui se relit point par point.
        assertEquals(1, montre.fichiersRecus.size)
        assertTrue(ParcoursFit.relis(montre.fichiersRecus.single(), PointsFichier.lis(octets, 300)!!.first, PointsFichier.lis(octets, 300)!!.second))
        assertEquals(listOf(Triple(128, 6, montre.fichiersRecus.single().size)), montre.creations)
        // D'abord l'envoi, qui progresse, puis « envoyé ».
        val e = b.etats()
        assertEquals(EtapeParcours.Envoi, e.first().etape)
        assertTrue(e.all { it.id == id })
        assertEquals(e.map { it.pourcent }.sorted(), e.map { it.pourcent })
        assertTrue(b.journal.derniers(200).any { it.evenement == Evenement.ParcoursEnvoye })
    }

    @Test fun pointsIllisibles() = runTest {
        val b = banc()
        val montre = brancher(b)
        b.pilote.parcours(demande, octets.copyOf(100))
        attendre { b.etats().isNotEmpty() }
        assertEquals(ParcoursEtat(id, EtapeParcours.Refuse, raison = RaisonParcours.INVALIDE), b.etats().single())
        assertTrue(montre.creations.isEmpty())
        b.pilote.parcours(demande, null)
        attendre { b.etats().size == 2 }
        assertEquals(RaisonParcours.INVALIDE, b.etats().last().raison)
    }

    @Test fun sansMontre() = runTest {
        val b = banc()
        b.pilote.parcours(demande, octets)
        attendre { b.etats().isNotEmpty() }
        assertEquals(RaisonParcours.MONTRE_ABSENTE, b.etats().single().raison)
        assertTrue(b.journal.derniers(200).any { it.evenement == Evenement.ParcoursRefuse })
    }

    @Test fun montreSansParcours() = runTest {
        val b = banc()
        val montre = brancher(b, parcours = false)
        b.pilote.parcours(demande, octets)
        attendre { b.etats().any { it.etape == EtapeParcours.Refuse } }
        assertEquals(RaisonParcours.NON_PRIS, b.etats().last().raison)
        assertTrue(montre.creations.isEmpty())
    }

    @Test fun relectureRateeNeEnvoieRien() = runTest {
        val b = banc(relire = { _, _, _ -> false })
        val montre = brancher(b)
        b.pilote.parcours(demande, octets)
        attendre { b.etats().isNotEmpty() }
        assertEquals(RaisonParcours.INVALIDE, b.etats().single().raison)
        assertTrue(montre.creations.isEmpty())
    }

    @Test fun deuxDemandes() = runTest {
        val b = banc()
        val montre = brancher(b)
        montre.muetteAu = 1
        b.pilote.parcours(demande, octets)
        val autre = demande.copy(id = "1f8fad5b-d9cb-469f-a165-70867728950e")
        b.pilote.parcours(autre, octets)
        attendre { b.etats().any { it.id == autre.id } }
        assertEquals(ParcoursEtat(autre.id, EtapeParcours.Refuse, raison = RaisonParcours.OCCUPE), b.etats().single { it.id == autre.id })
        attendre { b.etats().any { it.id == id && it.etape == EtapeParcours.Refuse } }
        assertEquals(RaisonParcours.COUPURE, b.etats().last { it.id == id }.raison)
    }

    @Test fun journalSansCoordonnees() = runTest {
        val b = banc()
        brancher(b)
        b.pilote.parcours(demande, octets)
        attendre { b.etats().lastOrNull()?.etape == EtapeParcours.Envoye }
        val texte = File(dossier.root, "journal.txt").takeIf { it.exists() }?.readText().orEmpty() +
            b.journal.derniers(200).joinToString { it.evenement.texte }
        assertFalse(texte.contains("45.12") || texte.contains("5.76") || texte.contains("Lac Blanc"))
    }
}
