// Igor Connect (AGPL-3.0, voir LICENSE) : l'historique de Gadgetbridge, rejoué fichier par fichier.
package work.igor.connect

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.ImportEtat
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.RaisonImport
import work.igor.connect.contrat.Sorte
import work.igor.connect.fit.FabriqueFit
import java.io.File
import java.time.ZoneOffset

class PiloteImportTest {
    @get:Rule val dossier = TemporaryFolder()

    private val maintenant = 1_796_500_000_000L
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"

    private class Banc(val pilote: Pilote, val client: PiloteTest.FauxClient, val depot: Depot, val journal: Journal, val liaison: PiloteTest.FausseLiaison) {
        fun etats() = client.messages.filterIsInstance<ImportEtat>()
    }

    private fun TestScope.banc(): Banc {
        val depot = Depot(File(dossier.root, "depot"), { maintenant })
        val journal = Journal(File(dossier.root, "journal.txt"), { maintenant })
        val io = StandardTestDispatcher(testScheduler)
        val liaison = PiloteTest.FausseLiaison()
        val pilote = Pilote(depot, liaison, journal, { maintenant }, backgroundScope, io, ZoneOffset.UTC)
        val client = PiloteTest.FauxClient()
        pilote.client = client
        pilote.demarrer()
        return Banc(pilote, client, depot, journal, liaison)
    }

    private fun TestScope.attendre(condition: () -> Boolean) {
        repeat(600) {
            if (condition()) return
            advanceTimeBy(100)
            runCurrent()
        }
        assertTrue("condition jamais remplie", condition())
    }

    private fun TestScope.refus(b: Banc, m: ImporterFit, octets: ByteArray?): String? {
        b.pilote.importer(m, octets)
        attendre { b.etats().any { it.id == m.id } }
        val e = b.etats().last { it.id == m.id }
        assertFalse(e.ok)
        return e.raison
    }

    @Test fun `une seance importee est rangee, accusee, lue puis annoncee comme en direct`() = runTest {
        val b = banc()
        val o = FabriqueFit.course()
        b.pilote.importer(ImporterFit(id, "gb-activite-1", 4, o.size.toLong()), o)
        attendre { b.etats().isNotEmpty() }
        assertEquals(ImportEtat(id, true), b.etats().single())
        attendre { b.client.disponibles().any { it.sorte == Sorte.Seance } }
        assertTrue(b.client.disponibles().any { it.sorte == Sorte.Fit })
        assertTrue(b.depot.entrants().isEmpty())
        // Un fichier importé n'est pas une clé de la montre : rien n'empêchera la montre de donner les siens.
        assertFalse(b.depot.dejaRecu("gb-activite-1"))
    }

    @Test fun `un suivi et une nuit importes donnent leurs jours et leur nuit`() = runTest {
        val b = banc()
        val j = FabriqueFit.jour()
        val n = FabriqueFit.nuit()
        b.pilote.importer(ImporterFit(id, "gb-suivi-1", 32, j.size.toLong()), j)
        b.pilote.importer(ImporterFit("1f8fad5b-d9cb-469f-a165-70867728950e", "gb-nuit-1", 49, n.size.toLong()), n)
        attendre { b.client.disponibles().any { it.sorte == Sorte.Jour } && b.client.disponibles().any { it.sorte == Sorte.Nuit } }
        assertTrue(b.etats().all { it.ok })
        // Le jour porte la clé du fichier : elle reste un identifiant valable.
        assertTrue(b.client.disponibles().filter { it.sorte == Sorte.Jour }.all { it.id.endsWith("-gb-suivi-1") })
    }

    @Test fun `un nom douteux est refuse`() = runTest {
        val b = banc()
        val o = FabriqueFit.salle()
        assertEquals(RaisonImport.NOM, refus(b, ImporterFit(id, "../../cles", 4, o.size.toLong()), o))
        assertEquals(RaisonImport.NOM, refus(b, ImporterFit(id, "4-1-1796003600", 4, o.size.toLong()), o))
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test fun `un autre type que activite, suivi ou sommeil est refuse`() = runTest {
        val b = banc()
        val o = FabriqueFit.salle()
        assertEquals(RaisonImport.TYPE, refus(b, ImporterFit(id, "gb-reglages", 2, o.size.toLong()), o))
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test fun `un fichier de plus de 10 Mo est refuse`() = runTest {
        val b = banc()
        assertEquals(RaisonImport.TROP_GROS, refus(b, ImporterFit(id, "gb-gros", 4, ImporterFit.TAILLE_MAX + 1), null))
        val gros = ByteArray((ImporterFit.TAILLE_MAX + 1).toInt())
        assertEquals(RaisonImport.TROP_GROS, refus(b, ImporterFit(id, "gb-gros", 4, 10), gros))
    }

    @Test fun `une taille fausse, un fichier absent ou qui n est pas un FIT sont refuses`() = runTest {
        val b = banc()
        val o = FabriqueFit.salle()
        assertEquals(RaisonImport.INVALIDE, refus(b, ImporterFit(id, "gb-a", 4, o.size + 1L), o))
        assertEquals(RaisonImport.INVALIDE, refus(b, ImporterFit(id, "gb-a", 4, 10), null))
        val faux = "pas un fichier FIT du tout".toByteArray()
        assertEquals(RaisonImport.INVALIDE, refus(b, ImporterFit(id, "gb-a", 4, faux.size.toLong()), faux))
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test fun `le journal ne garde aucun nom`() = runTest {
        val b = banc()
        val o = FabriqueFit.salle()
        refus(b, ImporterFit(id, "gb-reglages", 2, o.size.toLong()), o)
        assertEquals(Evenement.ImportRefuse, b.journal.derniers(5).first().evenement)
        assertFalse(File(dossier.root, "journal.txt").readText().contains("gb-"))
    }

    @Test fun `sans montre appairee rien n est range`() = runTest {
        val b = banc()
        b.liaison.appairee.value = false
        val o = FabriqueFit.salle()
        assertEquals(RaisonImport.NON_APPAIREE, refus(b, ImporterFit(id, "gb-a", 4, o.size.toLong()), o))
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test fun `apres Oublier un import est refuse`() = runTest {
        val b = banc()
        b.pilote.recevoir(work.igor.connect.contrat.Oublier)
        attendre { b.journal.derniers(5).any { it.evenement == Evenement.Oubli } }
        val o = FabriqueFit.salle()
        assertEquals(RaisonImport.NON_APPAIREE, refus(b, ImporterFit(id, "gb-a", 4, o.size.toLong()), o))
        assertTrue(b.depot.entrants().isEmpty())
    }
}
