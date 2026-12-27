// Igor Connect (AGPL-3.0, voir LICENSE) : la montre complète côté Connect — fichiers bruts, file des notifications,
// état (en charge, micrologiciel) et diagnostic. Avec la fausse montre, sans Android ; aucune donnée réelle.
package work.igor.connect

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus.RemoteDeviceBatteryStatusBatteryStatus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.FichierMontre
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.Wire
import work.igor.connect.fit.FabriqueFit
import work.igor.connect.fit.Lu
import work.igor.connect.montre.EtatMontre
import work.igor.connect.montre.FausseMontre
import java.io.File
import java.time.ZoneId
import java.time.ZoneOffset

class PiloteMontreCompleteTest {
    @get:Rule val dossier = TemporaryFolder()

    private var horloge = 1_796_500_000_000L

    private class Banc(val pilote: Pilote, val liaison: PiloteTest.FausseLiaison, val client: PiloteTest.FauxClient, val depot: Depot, val journal: Journal) {
        fun bruts() = client.disponibles().filter { it.sorte == Sorte.Brut }
        fun diagnostics() = client.messages.filterIsInstance<Diagnostic>()
    }

    private fun TestScope.banc(lecteur: ((ByteArray, Long?, ZoneId) -> Lu)? = null): Banc {
        val depot = Depot(File(dossier.root, "depot"), { horloge })
        val liaison = PiloteTest.FausseLiaison()
        val journal = Journal(File(dossier.root, "journal.txt"), { horloge })
        val io = StandardTestDispatcher(testScheduler)
        val pilote = if (lecteur == null) Pilote(depot, liaison, journal, { horloge }, backgroundScope, io, ZoneOffset.UTC)
        else Pilote(depot, liaison, journal, { horloge }, backgroundScope, io, ZoneOffset.UTC, lecteur)
        val client = PiloteTest.FauxClient()
        pilote.client = client
        return Banc(pilote, liaison, client, depot, journal)
    }

    private fun TestScope.attendre(condition: () -> Boolean) {
        repeat(1_200) {
            if (condition()) return
            advanceTimeBy(100)
            runCurrent()
        }
        assertTrue("condition jamais remplie", condition())
    }

    private fun EtatMontre.fichier(index: Int, sousType: Int, octets: ByteArray) =
        EtatMontre.Fichier(index, 128, sousType, 1_796_000_000L + index * 3600L, octets).also { fichiers += it }

    private fun Banc.evenements() = journal.derniers(200).map { it.evenement }

    /** Des octets inventés derrière un en-tête FIT (« .FIT » aux octets 8 à 11) : un brut que Connect garde. */
    private fun fitBrut(taille: Int, remplissage: Int) = ByteArray(taille) { remplissage.toByte() }.also {
        it[0] = 14
        ".FIT".toByteArray(Charsets.US_ASCII).copyInto(it, 8)
    }

    // ---------- Ne plus perdre de fichiers ----------

    @Test
    fun `un fichier METRICS (44) part tel quel avec son type, se lit puis s accuse`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        val f = montre.etat.ajouter(1, sousType = 44, taille = 500, fit = true)
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.bruts().isNotEmpty() }
        val d = b.bruts().single()
        assertEquals(Disponible("b-44-1-${f.dateUnix}", Sorte.Brut, 500, 44), d)
        assertTrue(1 in montre.etat.archives) // archivé sur la montre une fois rangé chez Connect
        assertTrue(b.depot.entrants().isEmpty())
        assertTrue(b.depot.misDeCote().isEmpty()) // illisible pour le Lecteur, mais pas jeté
        assertTrue(Evenement.FichierBrut in b.evenements())

        b.pilote.recevoir(Lire(d.id))
        attendre { b.client.fichiers.isNotEmpty() }
        val (entete, chemin) = b.client.fichiers.single()
        assertEquals(Fichier(d.id, Sorte.Brut, 44), entete)
        assertArrayEquals(f.octets, chemin.readBytes())
        b.pilote.recevoir(Accuser(d.id))
        attendre { b.depot.stockee(d.id) == null }
    }

    @Test
    fun `un type inconnu dont le Lecteur tire un jour donne le jour ET le fichier brut`() = runTest {
        val jour = Jour("2026-12-01", emptyList(), pas = 1_234)
        val b = banc { _, _, _ -> Lu.UnJour(listOf(jour)) }
        b.depot.garder("68-1-1796003600", 68, fitBrut(64, 7))
        b.pilote.demarrer()
        attendre { b.client.disponibles().size == 2 }
        assertEquals(setOf(Sorte.Brut to 68, Sorte.Jour to null), b.client.disponibles().map { it.sorte to it.typeFit }.toSet())
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test
    fun `rien n est jete pour un type inconnu, que le Lecteur le dise autre ou abime`() = runTest {
        val b = banc { o, _, _ -> if (o[12].toInt() == 1) Lu.Autre(70) else Lu.Abime("essai") }
        b.depot.garder("70-1-1796003600", 70, fitBrut(20, 1))
        b.depot.garder("71-2-1796003600", 71, fitBrut(20, 2))
        b.pilote.demarrer()
        attendre { b.bruts().size == 2 && b.depot.entrants().isEmpty() }
        assertEquals(setOf(70, 71), b.bruts().map { it.typeFit }.toSet())
        assertTrue(b.depot.misDeCote().isEmpty())
        assertFalse(Evenement.FichierIgnore in b.evenements())
    }

    @Test
    fun `une activite, un suivi et un sommeil ne partent pas en brut`() = runTest {
        val b = banc()
        b.depot.garder("4-1-1796003600", 4, FabriqueFit.salle())
        b.depot.garder("32-2-1796003600", 32, FabriqueFit.jour())
        b.depot.garder("49-3-1796003600", 49, FabriqueFit.nuit())
        b.pilote.demarrer()
        attendre { b.depot.entrants().isEmpty() }
        assertTrue(b.bruts().isEmpty())
    }

    @Test
    fun `l identifiant d un jour ne porte pas la taille du fichier, un fichier relu plus gros le remplace`() = runTest {
        val b = banc()
        b.depot.garder("32-2-1796003600-5000", 32, FabriqueFit.jour())
        b.depot.garder("32-2-1796003600-9000", 32, FabriqueFit.jour())
        b.pilote.demarrer()
        attendre { b.depot.entrants().isEmpty() }
        // Ce que le dépôt garde (et non les annonces, faites une fois par lecture) : un seul jour, sous un seul nom.
        val jours = b.depot.disponibles().filter { it.sorte == Sorte.Jour }.map { it.id }
        assertEquals(1, jours.size)
        assertTrue(jours.single().endsWith("-32-2-1796003600"))
    }

    @Test
    fun `l identifiant d un fichier garde tel quel ne porte pas la taille`() {
        assertEquals("b-68-1-1796003600", Pilote.idBrut("68-1-1796003600-537"))
        assertEquals("b-68-1-1796003600", Pilote.idBrut("68-1-1796003600"))
    }

    @Test
    fun `un fichier sans en-tete FIT ne part pas en brut, il va de cote`() = runTest {
        val b = banc()
        b.depot.garder("245-1-1796003600", 245, "Rapport d'erreur inventé, en texte".toByteArray())
        b.depot.garder("44-2-1796003600", 44, ByteArray(10)) // trop court pour un en-tête
        b.depot.garder("44-3-1796003600", 44, fitBrut(40, 0))
        b.pilote.demarrer()
        attendre { b.depot.entrants().isEmpty() }
        assertEquals(listOf("245-1-1796003600", "44-2-1796003600"), b.depot.misDeCote())
        assertEquals(listOf("b-44-3-1796003600"), b.bruts().map { it.id })
        assertTrue(Evenement.FichierAbime in b.evenements())
    }

    @Test
    fun `un brut de plus de 4 Mo va de cote et au journal`() = runTest {
        val b = banc()
        b.depot.garder("44-1-1796003600", 44, ByteArray(4 * 1024 * 1024 + 1))
        b.depot.garder("44-2-1796003600", 44, fitBrut(4 * 1024 * 1024, 0))
        b.pilote.demarrer()
        attendre { b.depot.entrants().isEmpty() }
        assertEquals(listOf("44-1-1796003600"), b.depot.misDeCote())
        assertEquals(listOf("b-44-2-1796003600"), b.bruts().map { it.id })
        assertTrue(Evenement.FichierTropGros in b.evenements())
    }

    // ---------- Les notifications pendant l'absence de la montre ----------

    private fun notif(id: String, titre: String) = Notifier(id, "org.exemple", titre, "Texte d'essai", emptyList(), horloge)

    @Test
    fun `les notifications envoyees pendant l absence partent au retour, sans les retirees`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.pilote.recevoir(notif("n1", "Premiere"))
        b.pilote.recevoir(notif("n2", "Deuxieme"))
        b.pilote.recevoir(Retirer("n1"))
        runCurrent()
        assertTrue(Evenement.NotificationEnFile in b.evenements())
        val montre = FausseMontre()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        montre.abonner()
        attendre { montre.notifications.isNotEmpty() }
        runCurrent()
        assertEquals(listOf("Deuxieme"), montre.notifications.values.map { it.titre })
    }

    @Test
    fun `une notification de plus de 2 h ne part pas au retour`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.pilote.recevoir(notif("n1", "Vieille"))
        runCurrent()
        horloge += 2 * 3_600_000L + 1
        b.pilote.recevoir(notif("n2", "Recente"))
        runCurrent()
        val montre = FausseMontre()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        montre.abonner()
        attendre { montre.notifications.isNotEmpty() }
        runCurrent()
        assertEquals(listOf("Recente"), montre.notifications.values.map { it.titre })
    }

    // ---------- L'état : en charge, micrologiciel ----------

    @Test
    fun `l etat dit en charge et le micrologiciel, puis plus en charge, puis inconnu hors de portee`() = runTest {
        val b = banc()
        val montre = FausseMontre(etatBatterie = RemoteDeviceBatteryStatusBatteryStatus.CHARGING)
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.enCharge == true }
        val e = b.client.messages.filterIsInstance<Etat>().last()
        assertEquals(true, e.enCharge)
        assertEquals("15.20", e.micrologiciel)
        assertEquals(FausseMontre.BATTERIE, e.batterie)
        montre.changerBatterie(RemoteDeviceBatteryStatusBatteryStatus.NORMAL)
        attendre { b.pilote.etat.value.enCharge == false }
        assertEquals(FausseMontre.BATTERIE, b.pilote.etat.value.batterie) // la notification ne donne pas de niveau
        montre.couper()
        attendre { !b.pilote.etat.value.connectee }
        assertNull(b.pilote.etat.value.enCharge)
        assertEquals("15.20", b.pilote.etat.value.micrologiciel)
    }

    @Test
    fun `pleinement chargee compte comme en charge, sans etat c est inconnu`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.liaison.brancher(FausseMontre(etatBatterie = RemoteDeviceBatteryStatusBatteryStatus.FULLY_CHARGED))
        attendre { b.pilote.etat.value.enCharge == true }
        val c = banc()
        c.pilote.demarrer()
        c.liaison.brancher(FausseMontre())
        attendre { c.pilote.etat.value.derniereSynchro != null }
        assertNull(c.pilote.etat.value.enCharge)
    }

    // ---------- Le diagnostic ----------

    @Test
    fun `le diagnostic part a la connexion avec le protocole, les capacites et le repertoire`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.fichier(1, 4, FabriqueFit.salle())
        montre.etat.ajouter(2, sousType = 44, taille = 321)
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.diagnostics().isNotEmpty() }
        val d = b.diagnostics().single()
        assertEquals(2, d.protocole)
        assertTrue("SYNC" in d.capacites && "GNCS" in d.capacites)
        assertEquals(d.capacites.sorted(), d.capacites)
        assertEquals(listOf(FichierMontre(128, 4, FabriqueFit.salle().size.toLong()), FichierMontre(128, 44, 321)), d.fichiers)
        assertTrue(d.inconnus.isEmpty())
        assertTrue(d.agps.isEmpty())
        assertTrue(Evenement.DiagnosticEnvoye in b.evenements())
        // Un nouveau client le reçoit aussi.
        val autre = PiloteTest.FauxClient()
        b.pilote.client = autre
        b.pilote.annoncer()
        assertEquals(d, autre.messages.filterIsInstance<Diagnostic>().single())
    }

    @Test
    fun `un chemin de donnees satellites demande entre au diagnostic, sans la requete`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.diagnostics().isNotEmpty() }
        assertTrue(b.diagnostics().last().agps.isEmpty())
        montre.demanderRessourceBrute("https://api.gcs.garmin.com/ephemeris/cpe/sony/lle-7day.bin?jeton=XXX&lat=45.1")
        attendre { b.diagnostics().size == 2 }
        val d = b.diagnostics().last()
        assertEquals(listOf("/ephemeris/cpe/sony/lle-7day.bin"), d.agps)
        val texte = Wire.encode(d)
        assertFalse(texte.contains("garmin.com") || texte.contains("jeton") || texte.contains("45.1"))
        // La même demande, encore : rien de nouveau.
        montre.demanderRessourceBrute("https://api.gcs.garmin.com/ephemeris/cpe/sony/lle-7day.bin?jeton=YYY", demande = 45)
        attendre { montre.reponsesProtobuf.size >= 2 }
        advanceTimeBy(1_000); runCurrent()
        assertEquals(2, b.diagnostics().size)
    }

    @Test
    fun `les messages FIT inconnus du Lecteur entrent au diagnostic, cumules`() = runTest {
        var n = 0
        val b = banc { o, serie, zone ->
            when (n++) {
                0 -> Lu.Autre(70, setOf(500, 233))
                1 -> Lu.UnJour(listOf(Jour("2026-12-01", emptyList())), setOf(233, 1_024))
                else -> work.igor.connect.fit.Lecteur.lire(o, serie, zone)
            }
        }
        val montre = FausseMontre()
        montre.etat.ajouter(1, sousType = 70, taille = 50, fit = true)
        montre.etat.ajouter(2, sousType = 44, taille = 60, fit = true)
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.diagnostics().isNotEmpty() && b.depot.entrants().isEmpty() && b.diagnostics().last().inconnus.size == 3 }
        assertEquals(listOf(233, 500, 1_024), b.diagnostics().last().inconnus)
        assertEquals(setOf(70, 44), b.bruts().map { it.typeFit }.toSet()) // et le 44 donne aussi son jour
        assertTrue(b.client.disponibles().any { it.sorte == Sorte.Jour })
    }

    @Test
    fun `le diagnostic repart a chaque connexion`() = runTest {
        val b = banc()
        val memoire = EtatMontre()
        val premiere = FausseMontre(memoire)
        b.pilote.demarrer()
        b.liaison.brancher(premiere)
        attendre { b.diagnostics().size == 1 }
        premiere.couper()
        attendre { !b.pilote.etat.value.connectee }
        b.liaison.brancher(FausseMontre(memoire))
        attendre { b.pilote.etat.value.connectee }
        advanceTimeBy(60_000); runCurrent() // la fausse montre répond lentement à une deuxième synchronisation vide
        attendre { b.diagnostics().size == 2 }
    }
}
