// Igor Connect (AGPL-3.0, voir LICENSE) : les essais du pilote, avec la fausse montre (sans Android).
package work.igor.connect

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Annoncer
import work.igor.connect.contrat.Appairer
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.CommandeMusique
import work.igor.connect.contrat.Temps
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Oublier
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Reglages
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.SorteDemande
import work.igor.connect.contrat.Synchroniser
import work.igor.connect.contrat.Wire
import work.igor.connect.fit.FabriqueFit
import work.igor.connect.montre.EtatMontre
import work.igor.connect.montre.FausseMontre
import java.io.File
import java.time.ZoneOffset

class PiloteTest {
    @get:Rule val dossier = TemporaryFolder()

    private val maintenant = 1_796_500_000_000L
    /** L'horloge donnée au pilote (elle ne bouge que si un essai la fait avancer). */
    private var horloge = maintenant

    /** La liaison Bluetooth jouée par l'essai : chaque connexion est une fausse montre poussée dans [connexions]. */
    class FausseLiaison : Liaison {
        override val appairee = MutableStateFlow(true)
        val connexions = Channel<Connexion>(Channel.UNLIMITED)
        var appairages = 0
        var oublis = 0
        var fermees = 0

        override suspend fun connecter(): Connexion? = connexions.receive()
        override fun appairer() { appairages++ }
        override suspend fun oublier() {
            oublis++
            appairee.value = false
        }

        fun brancher(montre: FausseMontre, premiere: Boolean = false) {
            connexions.trySend(Connexion(montre, premiere) { fermees++ })
        }
    }

    /** Igor, côté essai : ce que Connect lui envoie. */
    class FauxClient : Sortie {
        val messages = mutableListOf<DeConnect>()
        val fichiers = mutableListOf<Pair<Fichier, File>>()
        override fun message(m: DeConnect) { messages += m }
        override fun fichier(entete: Fichier, chemin: File) { fichiers += entete to chemin }
        fun disponibles() = messages.filterIsInstance<Disponible>()
    }

    private class Banc(val pilote: Pilote, val liaison: FausseLiaison, val client: FauxClient, val depot: Depot, val journal: Journal)

    private fun TestScope.banc(lecteur: ((ByteArray, Long?, java.time.ZoneId) -> work.igor.connect.fit.Lu)? = null): Banc {
        val depot = Depot(File(dossier.root, "depot"), { horloge })
        val liaison = FausseLiaison()
        val journal = Journal(File(dossier.root, "journal.txt"), { horloge })
        val io = StandardTestDispatcher(testScheduler)
        val pilote = if (lecteur == null) Pilote(depot, liaison, journal, { horloge }, backgroundScope, io, ZoneOffset.UTC)
        else Pilote(depot, liaison, journal, { horloge }, backgroundScope, io, ZoneOffset.UTC, lecteur)
        val client = FauxClient()
        pilote.client = client
        return Banc(pilote, liaison, client, depot, journal)
    }

    /** Avance le temps par petits pas jusqu'à ce que [condition] soit vraie (2 minutes de temps virtuel au plus). */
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

    @Test
    fun `a la connexion la seance et son FIT sont annonces`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.fichier(1, 4, FabriqueFit.course())
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.client.disponibles().size == 2 }
        val serie = FausseMontre.NUMERO_SERIE
        val cree = FabriqueFit.DEBUT_COURSE.epochSecond
        assertEquals(
            setOf("s-$serie-$cree" to Sorte.Seance, "f-$serie-$cree" to Sorte.Fit),
            b.client.disponibles().map { it.id to it.sorte }.toSet(),
        )
        assertTrue(1 in montre.etat.archives)
        attendre { b.pilote.etat.value.derniereSynchro == maintenant }
        val etat = b.client.messages.filterIsInstance<Etat>().last()
        assertTrue(etat.connectee)
        assertEquals("Instinct 2", etat.nom)
        assertEquals(FausseMontre.BATTERIE, etat.batterie)
    }

    @Test
    fun `Lire rend le fichier, Accuser l efface`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.fichier(1, 4, FabriqueFit.course())
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.client.disponibles().any { it.sorte == Sorte.Seance } }
        val id = b.client.disponibles().first { it.sorte == Sorte.Seance }.id
        b.pilote.recevoir(Lire(id))
        attendre { b.client.fichiers.isNotEmpty() }
        val (entete, chemin) = b.client.fichiers.single()
        assertEquals(Fichier(id, Sorte.Seance), entete)
        val seance = Wire.decodeSeance(chemin.readText())
        assertNotNull(seance)
        assertEquals(FabriqueFit.POULS_MAX_COURSE, seance!!.poulsMax)
        b.pilote.recevoir(Accuser(id))
        attendre { b.depot.fichier(id) == null }
        b.pilote.recevoir(Lire(id))
        runCurrent()
        assertEquals(1, b.client.fichiers.size)
    }

    @Test
    fun `un jour et une nuit sont annonces`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.fichier(1, 32, FabriqueFit.jour())
        montre.etat.fichier(2, 49, FabriqueFit.nuit())
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.client.disponibles().size >= 2 }
        val sortes = b.client.disponibles().map { it.sorte }.toSet()
        assertEquals(setOf(Sorte.Jour, Sorte.Nuit), sortes)
        val jour = b.client.disponibles().first { it.sorte == Sorte.Jour }
        assertNotNull(Wire.decodeJour(b.depot.fichier(jour.id)!!.second.readText()))
    }

    @Test
    fun `un fichier abime est mis de cote et n est pas annonce`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.ajouter(1) // des octets qui ne sont pas un FIT
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.depot.misDeCote().isNotEmpty() }
        assertTrue(b.client.disponibles().isEmpty())
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test
    fun `un fichier qui fait planter le lecteur (Error) est mis de cote, les autres sont lus`() = runTest {
        var appels = 0
        val b = banc { octets, serie, zone ->
            if (appels++ == 0) throw StackOverflowError() else work.igor.connect.fit.Lecteur.lire(octets, serie, zone)
        }
        b.depot.garder("4-1-1796003600", 4, FabriqueFit.salle())
        b.depot.garder("4-2-1796007200", 4, FabriqueFit.salle())
        b.pilote.demarrer()
        attendre { b.depot.misDeCote().isNotEmpty() && b.depot.entrants().isEmpty() }
        assertEquals(1, b.depot.misDeCote().size)
        assertTrue(b.client.disponibles().any { it.sorte == Sorte.Seance })
    }

    @Test
    fun `les fichiers recus avant un arret sont lus au demarrage`() = runTest {
        val b = banc()
        b.depot.garder("4-1-1796003600", 4, FabriqueFit.salle())
        b.pilote.demarrer()
        attendre { b.client.disponibles().any { it.sorte == Sorte.Seance } }
        assertTrue(b.depot.entrants().isEmpty())
    }

    @Test
    fun `Direct emet des pouls puis Direct false arrete`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        b.pilote.recevoir(Direct(true))
        attendre { montre.canalPoulsOuvert() }
        assertTrue(montre.pouls(72, 51))
        attendre { b.client.messages.any { it is Pouls } }
        val p = b.client.messages.filterIsInstance<Pouls>().single()
        assertEquals(72, p.bpm)
        assertEquals(51, p.repos)
        attendre { b.pilote.etat.value.direct }
        b.pilote.recevoir(Direct(false))
        attendre { !montre.canalPoulsOuvert() }
        assertFalse(montre.pouls(80, 51))
        attendre { !b.pilote.etat.value.direct }
    }

    @Test
    fun `un pouls de 255 ou hors des bornes, montre retiree, n est jamais envoye`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        b.pilote.recevoir(Direct(true))
        attendre { montre.canalPoulsOuvert() }
        assertTrue(montre.pouls(255, 51))
        assertTrue(montre.pouls(0, 51))
        assertTrue(montre.pouls(72, 51))
        attendre { b.client.messages.any { it is Pouls } }
        assertEquals(listOf(72), b.client.messages.filterIsInstance<Pouls>().map { it.bpm })
    }

    @Test
    fun `le depart d Igor coupe le direct`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        b.pilote.recevoir(Direct(true))
        attendre { montre.canalPoulsOuvert() }
        b.pilote.clientParti()
        attendre { !montre.canalPoulsOuvert() }
        assertNull(b.pilote.client)
    }

    @Test
    fun `la synchronisation revient toutes les synchroMin minutes`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.pilote.recevoir(Reglages(7)) // refusé : 5, 15, 30 ou 60
        b.pilote.recevoir(Reglages(5))
        runCurrent()
        assertEquals(5, b.depot.synchroMin)
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.derniereSynchro != null }
        montre.etat.fichier(1, 4, FabriqueFit.course())
        advanceTimeBy(4 * 60_000L)
        runCurrent()
        assertTrue(b.client.disponibles().isEmpty())
        attendre { b.client.disponibles().size == 2 }
    }

    @Test
    fun `Annoncer redit tout ce qui attend son accuse, rien de plus`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.depot.ecrire("j-2026-12-01-a", Sorte.Jour, "{}".toByteArray())
        b.depot.ecrire("j-2026-12-02-a", Sorte.Jour, "{}".toByteArray())
        b.depot.accuser("j-2026-12-02-a")
        b.client.messages.clear()
        b.pilote.recevoir(Annoncer)
        attendre { b.client.disponibles().isNotEmpty() }
        assertEquals(listOf("j-2026-12-01-a"), b.client.disponibles().map { it.id })
    }

    @Test
    fun `Synchroniser lance une synchronisation tout de suite`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.derniereSynchro != null }
        montre.etat.fichier(1, 4, FabriqueFit.salle())
        b.pilote.recevoir(Synchroniser)
        attendre { b.client.disponibles().isNotEmpty() }
    }

    @Test
    fun `une montre qui revient est resynchronisee`() = runTest {
        val b = banc()
        val memoire = EtatMontre()
        val premiere = FausseMontre(memoire)
        b.pilote.demarrer()
        b.liaison.brancher(premiere, premiere = true)
        attendre { b.pilote.etat.value.derniereSynchro != null }
        assertTrue(4 in premiere.evenements) // PAIR_COMPLETE : la première connexion après l'appairage
        premiere.couper()
        attendre { !b.pilote.etat.value.connectee }
        assertEquals(1, b.liaison.fermees)
        memoire.fichier(1, 4, FabriqueFit.course())
        b.liaison.brancher(FausseMontre(memoire))
        attendre { b.client.disponibles().size == 2 }
    }

    @Test
    fun `les notifications vont a la montre et ses reponses a Igor`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        montre.abonner()
        runCurrent()
        b.pilote.recevoir(Notifier("n1", "org.exemple.messagerie", "Camille", "On part ?", listOf("Oui", "Non"), maintenant))
        attendre { montre.notifications.isNotEmpty() }
        assertEquals("Camille", montre.notifications.values.single().titre)
        montre.agir(montre.notifications.keys.single(), 1)
        attendre { b.client.messages.any { it is Demande } }
        assertEquals(Demande(SorteDemande.Reponse, "n1", "1", "Oui"), b.client.messages.filterIsInstance<Demande>().single())
    }

    @Test
    fun `annoncer renvoie l etat et ce qui attend`() = runTest {
        val b = banc()
        b.pilote.client = null
        val montre = FausseMontre()
        montre.etat.fichier(1, 4, FabriqueFit.salle())
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.depot.disponibles().isNotEmpty() }
        val client = FauxClient()
        b.pilote.client = client
        b.pilote.annoncer()
        assertTrue(client.messages.first() is Etat)
        assertEquals(b.depot.disponibles(), client.disponibles())
    }

    @Test
    fun `Appairer passe a la liaison`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.pilote.recevoir(Appairer)
        runCurrent()
        assertEquals(1, b.liaison.appairages)
    }

    @Test
    fun `Oublier desappaire et efface tout`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        montre.etat.fichier(1, 4, FabriqueFit.salle())
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.depot.disponibles().isNotEmpty() }
        b.pilote.recevoir(Oublier)
        attendre { b.liaison.oublis == 1 }
        attendre { !b.pilote.etat.value.connectee }
        assertTrue(b.depot.disponibles().isEmpty())
        assertFalse(b.depot.dejaRecu("4-1-${1_796_003_600L}"))
        val etat = b.client.messages.filterIsInstance<Etat>().last()
        assertFalse(etat.connectee)
        assertNull(etat.derniereSynchro)
    }

    // ---------- M2 : météo, trouver le téléphone, musique ----------

    private fun meteo(t: Long = horloge) = Meteo("Lieu-Essai", t, Temps(t, 9.6, 61), jours = listOf(
        work.igor.connect.contrat.JourMeteo("2026-12-05", 4.0, 11.0, 61),
    ))

    private fun TestScope.connecter(b: Banc, montre: FausseMontre) {
        b.pilote.demarrer()
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        runCurrent()
    }

    private fun FausseMontre.reponsesWeb() = reponsesProtobuf.filter { it.hasConnectIqHttpService() }
        .map { it.connectIqHttpService.rawResourceResponse.status }

    private val actuelle = "https://api.gcs.garmin.com/weather/v2/current?lat=1&lon=2&tempUnit=CELSIUS"

    private fun FauxClient.demandesMeteo() = messages.count { it == Demande(SorteDemande.Meteo) }

    @Test
    fun `sans meteo la demande de la montre est refusee et Igor est prevenu une fois par 10 minutes`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        connecter(b, montre)
        montre.demanderRessourceBrute(actuelle)
        attendre { b.client.demandesMeteo() == 1 }
        assertEquals(listOf(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT), montre.reponsesWeb())
        montre.demanderRessourceBrute(actuelle, demande = 45)
        attendre { montre.reponsesWeb().size == 2 }
        assertEquals(1, b.client.demandesMeteo())
        horloge += 11 * 60_000L
        montre.demanderRessourceBrute(actuelle, demande = 46)
        attendre { b.client.demandesMeteo() == 2 }
    }

    @Test
    fun `une meteo recue d Igor est servie a la montre sans redemander`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.pilote.recevoir(meteo()) // avant la connexion : gardée
        runCurrent()
        connecter(b, montre)
        montre.demanderRessourceBrute(actuelle)
        attendre { montre.reponsesWeb().isNotEmpty() }
        assertEquals(listOf(GdiHttp.RawResourceResponse.ResponseStatus.OK), montre.reponsesWeb())
        assertEquals(0, b.client.demandesMeteo())
        assertTrue(b.journal.derniers().any { it.evenement == Evenement.MeteoServie })
    }

    @Test
    fun `une meteo de plus de 30 minutes est servie et redemandee`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.pilote.recevoir(meteo())
        runCurrent()
        horloge += 31 * 60_000L
        connecter(b, montre)
        montre.demanderRessourceBrute(actuelle)
        attendre { b.client.demandesMeteo() == 1 }
        assertEquals(listOf(GdiHttp.RawResourceResponse.ResponseStatus.OK), montre.reponsesWeb())
    }

    @Test
    fun `la meteo est poussee en FIT a la connexion et a chaque nouvelle meteo`() = runTest {
        val b = banc()
        val montre = FausseMontre(capacitesEnPlus = setOf(GarminCapability.WEATHER_CONDITIONS))
        b.pilote.demarrer()
        b.pilote.recevoir(meteo())
        runCurrent()
        connecter(b, montre)
        attendre { montre.definitionsFit.size == 1 && montre.donneesFit.isNotEmpty() }
        attendre { montre.trames(5000).isNotEmpty() && montre.meteoRecue().size >= 2 }
        val avant = montre.definitionsFit.size
        horloge += 60_000L
        b.pilote.recevoir(meteo())
        attendre { montre.definitionsFit.size == avant + 1 }
    }

    @Test
    fun `la demande de meteo en FIT est servie`() = runTest {
        val b = banc()
        val montre = FausseMontre(capacitesEnPlus = setOf(GarminCapability.WEATHER_CONDITIONS))
        connecter(b, montre)
        montre.demanderMeteoFit()
        attendre { b.client.demandesMeteo() == 1 }
        assertTrue(montre.definitionsFit.isEmpty())
        b.pilote.recevoir(meteo())
        attendre { montre.definitionsFit.isNotEmpty() }
    }

    @Test
    fun `trouver le telephone va a Igor et au journal`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        connecter(b, montre)
        montre.trouverTelephone()
        attendre { b.client.messages.contains(Demande(SorteDemande.TrouverTelephone)) }
        montre.arreterTrouverTelephone()
        attendre { b.client.messages.contains(Demande(SorteDemande.TrouverTelephoneFin)) }
        assertTrue(b.journal.derniers().any { it.evenement == Evenement.TrouverTelephone })
    }

    @Test
    fun `les commandes de musique vont a Igor`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        connecter(b, montre)
        montre.commandeMusique(1)
        attendre { b.client.messages.contains(Demande(SorteDemande.Musique, action = CommandeMusique.SUIVANT)) }
    }

    @Test
    fun `la musique recue sans montre part a la connexion, puis a chaque changement`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.pilote.recevoir(Musique(true, "Titre-Essai", "Artiste-Essai"))
        runCurrent()
        connecter(b, montre)
        attendre { montre.musique().toMap()[2 to 2] == "Titre-Essai" }
        b.pilote.recevoir(Musique(false, "Autre-Titre"))
        attendre { montre.musique().last { it.first == (2 to 2) }.second == "Autre-Titre" }
    }

    @Test
    fun `Oublier efface la meteo gardee`() = runTest {
        val b = banc()
        b.pilote.demarrer()
        b.pilote.recevoir(meteo())
        attendre { b.depot.meteo() != null }
        b.pilote.recevoir(Oublier)
        attendre { b.liaison.oublis == 1 }
        assertNull(b.depot.meteo())
    }

    @Test
    fun `le journal ne garde aucune valeur de meteo ni de musique`() = runTest {
        val b = banc()
        val montre = FausseMontre()
        b.pilote.demarrer()
        b.pilote.recevoir(meteo())
        b.pilote.recevoir(Musique(true, "Titre-Essai"))
        runCurrent()
        connecter(b, montre)
        montre.demanderRessourceBrute(actuelle)
        attendre { montre.reponsesWeb().isNotEmpty() }
        val texte = File(dossier.root, "journal.txt").readText()
        assertFalse(texte.contains("Lieu-Essai") || texte.contains("Titre-Essai"))
    }
}
