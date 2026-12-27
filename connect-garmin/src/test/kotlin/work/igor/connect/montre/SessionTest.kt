// Igor Connect (AGPL-3.0, voir LICENSE) : les essais de la Session avec la fausse montre.
package work.igor.connect.montre

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminTimeUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SessionTest {

    /** Un rangement en mémoire : il garde ce qu'on lui donne, ou refuse si on le lui demande. */
    class RangementMemoire : Rangement {
        val gardes = mutableListOf<Triple<String, Int, ByteArray>>()
        val dejaRecus = mutableSetOf<String>()
        var refuser = false

        override fun garder(nom: String, type: Int, octets: ByteArray): String {
            if (refuser) throw IllegalStateException("disque plein")
            gardes += Triple(nom, type, octets)
            dejaRecus += nom
            return "id-${gardes.size}"
        }

        override fun dejaRecu(cle: String): Boolean = cle in dejaRecus
    }

    private val maintenant = 1_796_500_000_000L

    private fun TestScope.session(montre: FausseMontre, rangement: Rangement = RangementMemoire()) =
        Session(montre, { maintenant }, rangement, backgroundScope)

    @Test
    fun `ouvrir rend le nom, le protocole 2 et les capacites`() = runTest {
        val montre = FausseMontre()
        val s = session(montre)
        val o = s.ouvrir()
        assertTrue(o is Ouverture.Ok)
        o as Ouverture.Ok
        assertEquals("Instinct 2", o.nom)
        assertEquals(2, o.protocole)
        assertTrue("SYNC" in o.capacites)
        runCurrent()
        // La réponse à 5024 : protocole 150, logiciel 7791 (ceux de Gadgetbridge).
        val r = ByteBuffer.wrap(montre.reponseInfos!!).order(ByteOrder.LITTLE_ENDIAN)
        r.short; r.get()
        assertEquals(150, r.short.toInt())
        r.short; r.int
        assertEquals(7791, r.short.toInt())
        // Réponse de configuration, puis types de fichiers, réglages, mise à l'heure et SYNC_READY.
        assertTrue(montre.trames(5050).isNotEmpty())
        assertTrue(montre.trames(5031).isNotEmpty())
        assertTrue(montre.trames(5026).isNotEmpty())
        assertTrue(8 in montre.evenements) // SYNC_READY
        assertTrue(16 in montre.evenements) // TIME_UPDATED
        val e = s.etat.value
        assertTrue(e.connectee)
        assertEquals(FausseMontre.BATTERIE, e.batterie)
        assertEquals("Instinct 2", e.nom)
        assertEquals(FausseMontre.NUMERO_SERIE, e.numeroSerie)
        assertEquals(2, e.protocole)
    }

    @Test
    fun `premiere connexion annonce l appairage termine`() = runTest {
        val montre = FausseMontre()
        session(montre).ouvrir(premiereConnexion = true)
        runCurrent()
        assertTrue(4 in montre.evenements) // PAIR_COMPLETE
        assertTrue(14 in montre.evenements) // SETUP_WIZARD_COMPLETE
    }

    @Test
    fun `ouvrir en V1 rend le protocole 1`() = runTest {
        val montre = FausseMontre(v1 = true)
        val o = session(montre).ouvrir()
        assertEquals(1, (o as Ouverture.Ok).protocole)
        assertEquals("Instinct 2", o.nom)
    }

    @Test
    fun `une montre sans service Garmin est un echec`() = runTest {
        val montre = object : Gatt by FausseMontre() {
            override val caracteristiques = emptySet<java.util.UUID>()
        }
        val o = Session(montre, { maintenant }, RangementMemoire(), backgroundScope).ouvrir()
        assertTrue(o is Ouverture.Echec)
    }

    @Test
    fun `une montre muette est un echec apres le delai`() = runTest {
        val montre = FausseMontre()
        val muette = object : Gatt by montre {
            override suspend fun ecrire(caracteristique: java.util.UUID, octets: ByteArray) {}
        }
        val o = Session(muette, { maintenant }, RangementMemoire(), backgroundScope).ouvrir()
        assertTrue(o is Ouverture.Echec)
    }

    @Test
    fun `synchroniser range deux fichiers puis les archive`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        montre.etat.ajouter(2, sousType = 49, taille = 523)
        val rangement = RangementMemoire()
        val s = session(montre, rangement)
        s.ouvrir()
        val bilan = s.synchroniser()
        assertEquals(Bilan(recus = 2, misDeCote = 0), bilan)
        assertEquals(2, rangement.gardes.size)
        assertArrayEquals(montre.etat.fichiers[0].octets, rangement.gardes[0].third)
        assertArrayEquals(montre.etat.fichiers[1].octets, rangement.gardes[1].third)
        assertEquals(4, rangement.gardes[0].second)
        assertEquals(49, rangement.gardes[1].second)
        assertEquals("4-1-1796003600-350", rangement.gardes[0].first)
        assertEquals(setOf(1, 2), montre.etat.archives)
        runCurrent()
        assertTrue(0 in montre.evenements) // SYNC_COMPLETE
    }

    @Test
    fun `les fichiers qui ne sont pas des FIT ne sont pas demandes`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        montre.etat.ajouter(2, sousType = 2) // réglages : Gadgetbridge ne les tire pas
        montre.etat.fichiers += EtatMontre.Fichier(3, 255, 245, 1_796_000_000L, ByteArray(40)) // rapport d'erreur
        val s = session(montre)
        s.ouvrir()
        assertEquals(Bilan(1, 0), s.synchroniser())
        assertEquals(listOf(0, 1), montre.etat.demandes)
        assertEquals(setOf(1), montre.etat.archives)
    }

    @Test
    fun `un fichier n est archive qu apres avoir ete range`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        val rangement = RangementMemoire().apply { refuser = true }
        val s = session(montre, rangement)
        s.ouvrir()
        assertEquals(Bilan(recus = 0, misDeCote = 1), s.synchroniser())
        assertTrue(montre.etat.archives.isEmpty())
    }

    @Test
    fun `un morceau au CRC faux met le fichier de cote sans l archiver`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        montre.etat.ajouter(2)
        montre.morceauFaux = 1
        val rangement = RangementMemoire()
        val s = session(montre, rangement)
        s.ouvrir()
        assertEquals(Bilan(recus = 1, misDeCote = 1), s.synchroniser())
        assertEquals(setOf(2), montre.etat.archives)
        assertEquals(1, rangement.gardes.size)
    }

    @Test
    fun `une coupure au milieu du deuxieme fichier puis la reprise`() = runTest {
        val etat = EtatMontre()
        etat.ajouter(1)
        etat.ajouter(2)
        val rangement = RangementMemoire()
        val premiere = FausseMontre(etat)
        premiere.couperAu = 2 to 2
        val s1 = session(premiere, rangement)
        s1.ouvrir()
        val bilan1 = s1.synchroniser()
        assertEquals(1, bilan1.recus)
        assertEquals(setOf(1), etat.archives)
        assertEquals(1, rangement.gardes.size)
        assertFalse(s1.etat.value.connectee)

        // La montre revient : une nouvelle liaison, une nouvelle Session.
        val seconde = FausseMontre(etat)
        val s2 = session(seconde, rangement)
        s2.ouvrir()
        assertEquals(Bilan(recus = 1, misDeCote = 0), s2.synchroniser())
        assertEquals(setOf(1, 2), etat.archives)
        assertEquals(2, rangement.gardes.size)
        assertArrayEquals(etat.fichiers[1].octets, rangement.gardes[1].third)
    }

    @Test
    fun `un fichier deja recu n est pas redemande mais il est archive`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        montre.etat.ajouter(2)
        val rangement = RangementMemoire()
        rangement.dejaRecus += "4-1-1796003600-350"
        val s = session(montre, rangement)
        s.ouvrir()
        assertEquals(Bilan(recus = 1, misDeCote = 0), s.synchroniser())
        assertEquals(listOf(0, 2), montre.etat.demandes)
        assertEquals(setOf(1, 2), montre.etat.archives)
    }

    @Test
    fun `un fichier qui a grossi depuis sa derniere lecture est repris`() = runTest {
        // Le même fichier (type, index, date) lu une première fois à 200 octets : la montre l'a complété depuis.
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        val rangement = RangementMemoire()
        rangement.dejaRecus += "4-1-1796003600-200"
        val s = session(montre, rangement)
        s.ouvrir()
        assertEquals(Bilan(recus = 1, misDeCote = 0), s.synchroniser())
        assertEquals(listOf(0, 1), montre.etat.demandes)
        assertEquals("4-1-1796003600-350", rangement.gardes.single().first)
    }

    @Test
    fun `une cle d avant la taille ne vaut plus recu, le fichier est relu une fois`() = runTest {
        val montre = FausseMontre()
        montre.etat.ajouter(1)
        val rangement = RangementMemoire()
        rangement.dejaRecus += "4-1-1796003600"
        val s = session(montre, rangement)
        s.ouvrir()
        assertEquals(Bilan(recus = 1, misDeCote = 0), s.synchroniser())
        assertEquals(listOf(0, 1), montre.etat.demandes)
    }

    @Test
    fun `une synchronisation lancee par la montre range aussi les fichiers`() = runTest {
        val montre = FausseMontre()
        val rangement = RangementMemoire()
        val s = session(montre, rangement)
        s.ouvrir()
        montre.etat.ajouter(5)
        montre.lancerSynchro()
        runCurrent()
        assertEquals(1, rangement.gardes.size)
        assertEquals(setOf(5), montre.etat.archives)
        assertTrue(montre.trames(5007).isNotEmpty()) // le filtre ONLY_NEW
    }

    @Test
    fun `direct emet les pouls de la montre`() = runTest {
        val montre = FausseMontre()
        val s = session(montre)
        s.ouvrir()
        val recus = async(start = CoroutineStart.UNDISPATCHED) { s.pouls.take(2).toList() }
        assertTrue(s.direct(true))
        assertTrue(montre.canalPoulsOuvert())
        assertTrue(s.etat.value.direct)
        assertTrue(montre.pouls(72, 55))
        assertTrue(montre.pouls(80, 0))
        val p = recus.await()
        assertEquals(PoulsBrut(maintenant, 72, 55), p[0])
        assertEquals(PoulsBrut(maintenant, 80, null), p[1])
        assertTrue(s.direct(false))
        assertFalse(montre.canalPoulsOuvert())
        assertFalse(s.etat.value.direct)
    }

    @Test
    fun `en V1 direct rend false`() = runTest {
        val s = session(FausseMontre(v1 = true))
        s.ouvrir()
        assertFalse(s.direct(true))
    }

    @Test
    fun `une demande de page web est refusee et rien ne sort`() = runTest {
        val montre = FausseMontre()
        val rangement = RangementMemoire()
        val s = session(montre, rangement)
        s.ouvrir()
        montre.demanderPageWeb()
        montre.demanderRessource()
        runCurrent()
        val reponses = montre.reponsesProtobuf.filter { it.hasConnectIqHttpService() }
        assertEquals(2, reponses.size)
        assertEquals(
            GdiHttp.ConnectIQHTTPResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT,
            reponses[0].connectIqHttpService.connectIqHttpResponse.status,
        )
        assertEquals(
            GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT,
            reponses[1].connectIqHttpService.rawResourceResponse.status,
        )
        assertTrue(rangement.gardes.isEmpty())
    }

    @Test
    fun `mettreHeure donne l heure de l horloge a la montre`() = runTest {
        val montre = FausseMontre()
        val s = session(montre)
        s.ouvrir()
        runCurrent()
        montre.heuresRecues.clear()
        s.mettreHeure()
        assertEquals(listOf(GarminTimeUtils.javaMillisToGarminTimestamp(maintenant)), montre.heuresRecues)
    }

    @Test
    fun `une coupure rend la session deconnectee`() = runTest {
        val montre = FausseMontre()
        val s = session(montre)
        s.ouvrir()
        montre.couper()
        runCurrent()
        assertFalse(s.etat.value.connectee)
        assertEquals(Bilan(0, 0), s.synchroniser())
        assertFalse(s.direct(true))
    }

    @Test
    fun `fermer arrete la session`() = runTest {
        val montre = FausseMontre()
        val s = session(montre)
        s.ouvrir()
        s.fermer()
        runCurrent()
        assertFalse(s.etat.value.connectee)
        assertEquals(Bilan(0, 0), s.synchroniser())
    }
}
