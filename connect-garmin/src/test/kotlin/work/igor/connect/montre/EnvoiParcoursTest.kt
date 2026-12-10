// Igor Connect (AGPL-3.0, voir LICENSE) : l'envoi d'un parcours à la montre, avec la fausse montre.
package work.igor.connect.montre

import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileTransferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SystemEventMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.connect.contrat.RaisonParcours

class EnvoiParcoursTest {
    private val maintenant = 1_796_500_000_000L
    private val fit = ByteArray(3_000) { (it * 31 + 7).toByte() }

    private suspend fun TestScope.ouverte(parcours: Boolean = true): Pair<FausseMontre, Session> {
        val montre = FausseMontre(capacitesEnPlus = if (parcours) setOf(GarminCapability.COURSE_DOWNLOAD) else emptySet())
        val s = Session(montre, { maintenant }, SessionTest.RangementMemoire(), backgroundScope)
        assertTrue(s.ouvrir() is Ouverture.Ok)
        runCurrent()
        return montre to s
    }

    @Test fun seulCoursesPeutPartir() {
        val h = FileTransferHandler(null)
        for (t in FileType.FILETYPE.values()) {
            if (t == FileType.FILETYPE.COURSES) continue
            try {
                h.initiateUpload(fit, t, null)
                fail("le type $t est parti")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test fun parcoursEnvoye() = runTest {
        val (montre, s) = ouverte()
        val progres = mutableListOf<Int>()
        val r = s.envoyerParcours(fit) { progres += it }
        assertNull(r)
        // Création d'un fichier de type parcours (128/6) de la bonne taille, puis le fichier entier, intact.
        assertEquals(listOf(Triple(128, 6, fit.size)), montre.creations)
        assertEquals(1, montre.fichiersRecus.size)
        assertArrayEquals(fit, montre.fichiersRecus.single())
        // Plusieurs morceaux, la progression monte jusqu'à 100, et la synchronisation est dite finie.
        assertTrue(montre.trames(5004).size > 1)
        assertEquals(100, progres.last())
        assertEquals(progres.sorted(), progres)
        assertTrue(SystemEventMessage.GarminSystemEventType.SYNC_COMPLETE.ordinal in montre.evenements)
    }

    @Test fun refuseSansCapacite() = runTest {
        val (montre, s) = ouverte(parcours = false)
        assertEquals(RaisonParcours.NON_PRIS, s.envoyerParcours(fit) {})
        assertTrue(montre.trames(5005).isEmpty())
        assertTrue(montre.trames(5004).isEmpty())
    }

    @Test fun montreRefuseLaCreation() = runTest {
        val (montre, s) = ouverte()
        montre.statutCreation = 2 // plus de place
        assertEquals(RaisonParcours.MONTRE_REFUSE, s.envoyerParcours(fit) {})
        assertTrue(montre.trames(5004).isEmpty())
    }

    @Test fun montreRefuseUnMorceau() = runTest {
        val (montre, s) = ouverte()
        montre.refuserMorceau = 2
        assertEquals(RaisonParcours.MONTRE_REFUSE, s.envoyerParcours(fit) {})
        assertTrue(montre.fichiersRecus.isEmpty())
    }

    @Test fun silenceDeLaMontre() = runTest {
        val (montre, s) = ouverte()
        montre.muetteAu = 3
        val r = async { s.envoyerParcours(fit) {} }
        advanceTimeBy(31_000)
        runCurrent()
        assertEquals(RaisonParcours.COUPURE, r.await())
        // L'envoi suivant n'est pas bloqué.
        montre.muetteAu = null
        val montre2Recus = montre.fichiersRecus.size
        assertNull(s.envoyerParcours(fit) {})
        assertEquals(montre2Recus + 1, montre.fichiersRecus.size)
    }

    @Test fun coupureEnPleinEnvoi() = runTest {
        val (montre, s) = ouverte()
        montre.couperEnvoiAu = 4
        assertEquals(RaisonParcours.COUPURE, s.envoyerParcours(fit) {})
        assertTrue(montre.fichiersRecus.isEmpty())
        // Session fermée : la montre est absente.
        assertEquals(RaisonParcours.MONTRE_ABSENTE, s.envoyerParcours(fit) {})
    }

    @Test fun deuxEnvoisEnMemeTemps() = runTest {
        val (montre, s) = ouverte()
        montre.muetteAu = 1
        val premier = async { s.envoyerParcours(fit) {} }
        runCurrent()
        assertEquals(RaisonParcours.OCCUPE, s.envoyerParcours(fit) {})
        advanceTimeBy(31_000)
        assertEquals(RaisonParcours.COUPURE, premier.await())
    }

    @Test fun sessionFermee() = runTest {
        val (_, s) = ouverte()
        s.fermer()
        assertEquals(RaisonParcours.MONTRE_ABSENTE, s.envoyerParcours(fit) {})
    }

    @Test fun synchroAttendLaFinDeLEnvoi() = runTest {
        val (montre, s) = ouverte()
        montre.muetteAu = 1
        val envoi = async { s.envoyerParcours(fit) {} }
        runCurrent()
        val avant = montre.trames(5002).size
        val synchro = async { s.synchroniser() }
        advanceTimeBy(10_000)
        runCurrent()
        // Pas de téléchargement mêlé à l'envoi.
        assertEquals(avant, montre.trames(5002).size)
        advanceTimeBy(25_000)
        runCurrent()
        assertEquals(RaisonParcours.COUPURE, envoi.await())
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(montre.trames(5002).size > avant)
        synchro.cancel()
    }

    @Test fun montreTropPetitePourLeFichier() = runTest {
        val (montre, s) = ouverte()
        montre.tailleMaxAnnoncee = fit.size - 1
        assertEquals(RaisonParcours.MONTRE_REFUSE, s.envoyerParcours(fit) {})
        assertTrue(montre.trames(5004).isEmpty())
    }
}
