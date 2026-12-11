// Igor Connect (AGPL-3.0, voir LICENSE) : montre-fin (§ 4) avec la fausse montre : points, alarmes, trouver la
// montre, agenda et position à la demande ; et le refus de chaque fonction sans la capacité annoncée.
package work.igor.connect.montre

import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileTransferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.EvenementMontre
import work.igor.connect.contrat.PointMontre
import work.igor.connect.contrat.PositionTelephone
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.SorteDemande
import work.igor.connect.fit.PointsFit
import work.igor.connect.fit.ReglagesFit

class MontreFinTest {
    private var maintenant = 1_796_500_000_000L
    private val points = listOf(PointMontre("Maison", 45.12, 5.76, 230.0), PointMontre("Lac", 45.98, 6.88))

    private suspend fun TestScope.ouverte(vararg c: GarminCapability): Pair<FausseMontre, Session> {
        val montre = FausseMontre(capacitesEnPlus = c.toSet())
        val s = Session(montre, { maintenant }, SessionTest.RangementMemoire(), backgroundScope)
        assertTrue(s.ouvrir() is Ouverture.Ok)
        runCurrent()
        return montre to s
    }

    private fun FausseMontre.dernierAgenda(): GdiCalendar.CalendarEventsResponse =
        reponsesProtobuf.last { it.hasCalendarEventsService() }.calendarEventsService.calendarEventsResponse

    private fun FausseMontre.dernierePosition(): GdiCore.GetLocationResponse =
        reponsesProtobuf.last { it.hasCoreService() && it.coreService.hasGetLocationResponse() }.coreService.getLocationResponse

    // ---------- Les types qui peuvent partir ----------

    @Test fun seulsParcoursPointsEtReglagesPeuventPartir() {
        val ok = setOf(FileType.FILETYPE.COURSES, FileType.FILETYPE.LOCATION, FileType.FILETYPE.SETTINGS)
        for (t in FileType.FILETYPE.values()) {
            val h = FileTransferHandler(null)
            try {
                h.initiateUpload(ByteArray(10), t, null)
                if (t !in ok) fail("le type $t est parti")
            } catch (_: IllegalArgumentException) {
                if (t in ok) fail("le type $t est refusé")
            }
        }
    }

    // ---------- Points ----------

    @Test fun pointsEnvoyes() = runTest {
        val (montre, s) = ouverte(GarminCapability.WAYPOINT_TRANSFER)
        val fit = PointsFit.construis(points, maintenant / 1000)
        assertNull(s.envoyerPoints(fit))
        // Un fichier Locations (128/8), arrivé entier, qui se relit point par point.
        assertEquals(listOf(Triple(128, 8, fit.size)), montre.creations)
        assertArrayEquals(fit, montre.fichiersRecus.single())
        assertTrue(PointsFit.relis(montre.fichiersRecus.single(), points))
    }

    @Test fun pointsRefusesSansCapacite() = runTest {
        val (montre, s) = ouverte(GarminCapability.COURSE_DOWNLOAD)
        assertEquals(RaisonParcours.NON_PRIS, s.envoyerPoints(PointsFit.construis(points, 1L)))
        assertTrue(montre.trames(5005).isEmpty())
    }

    // ---------- Alarmes ----------

    @Test fun alarmesEnvoyees() = runTest {
        val (montre, s) = ouverte()
        val a = listOf(AlarmeMontre(6, 45), AlarmeMontre(8, 0, false))
        val fit = ReglagesFit.construis(a, null, maintenant / 1000)
        assertNull(s.envoyerReglages(fit))
        assertEquals(listOf(Triple(128, 2, fit.size)), montre.creations)
        assertTrue(ReglagesFit.relis(montre.fichiersRecus.single(), a))
    }

    @Test fun alarmesRefuseesAvecReglagesEnDirect() = runTest {
        val (montre, s) = ouverte(GarminCapability.REALTIME_SETTINGS)
        assertEquals(RaisonParcours.NON_PRIS, s.envoyerReglages(ReglagesFit.construis(listOf(AlarmeMontre(7, 0)), null, 1L)))
        assertTrue(montre.trames(5005).isEmpty())
    }

    // ---------- Trouver la montre ----------

    @Test fun trouverLaMontre() = runTest {
        val (montre, s) = ouverte(GarminCapability.FIND_MY_WATCH)
        assertNull(s.chercher(true))
        assertNull(s.chercher(false))
        assertEquals(listOf(60, -1), montre.chercheRecus)
    }

    @Test fun trouverRefuseParLaMontre() = runTest {
        val (montre, s) = ouverte(GarminCapability.FIND_MY_WATCH)
        montre.reponseChercher = 200
        assertEquals(RaisonParcours.MONTRE_REFUSE, s.chercher(true))
    }

    @Test fun trouverSansReponseCompteCommeParti() = runTest {
        val (montre, s) = ouverte(GarminCapability.FIND_MY_WATCH)
        montre.reponseChercher = null
        val r = async { s.chercher(true) }
        advanceTimeBy(11_000)
        assertNull(r.await())
    }

    @Test fun trouverRefuseSansCapacite() = runTest {
        val (montre, s) = ouverte()
        assertEquals(RaisonParcours.NON_PRIS, s.chercher(true))
        assertTrue(montre.chercheRecus.isEmpty())
        s.fermer()
        assertEquals(RaisonParcours.MONTRE_ABSENTE, s.chercher(true))
    }

    // ---------- Agenda ----------

    private val h = 3_600_000L
    private fun agenda() = AgendaMontre(maintenant, listOf(
        EvenementMontre("Dentiste", maintenant + 2 * h, maintenant + 3 * h, lieu = "Grenoble"),
        EvenementMontre("Fête", maintenant + 24 * h, maintenant + 48 * h, journee = true),
        EvenementMontre("Dans dix jours", maintenant + 240 * h, maintenant + 241 * h),
        EvenementMontre("Passé", maintenant - 5 * h, maintenant - 4 * h),
    ))

    @Test fun agendaServi() = runTest {
        val (montre, s) = ouverte(GarminCapability.CALENDAR)
        s.donnerAgenda(agenda())
        val demandes = mutableListOf<Demande>()
        backgroundScope.launch { s.demandes.collect { demandes += it } }
        runCurrent()
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 30 * 24 * 3600)
        runCurrent()
        val r = montre.dernierAgenda()
        assertEquals(GdiCalendar.CalendarEventsResponse.ResponseStatus.OK, r.status)
        // Seulement les 7 prochains jours : ni l'événement passé, ni celui dans dix jours.
        assertEquals(listOf("Dentiste", "Fête"), r.eventsList.map { it.title })
        assertEquals((maintenant + 2 * h) / 1000, r.eventsList[0].startDate)
        assertEquals("Grenoble", r.eventsList[0].location)
        assertTrue(r.eventsList[1].allDay)
        // Un agenda frais : Igor n'est pas dérangé.
        assertTrue(demandes.isEmpty())
    }

    @Test fun agendaBorneParLaDemande() = runTest {
        val (montre, s) = ouverte(GarminCapability.CALENDAR)
        s.donnerAgenda(agenda())
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 30 * 24 * 3600, journees = false, max = 1, titreMax = 3, lieu = false)
        runCurrent()
        val r = montre.dernierAgenda()
        assertEquals(1, r.eventsCount)
        assertEquals("Den", r.eventsList[0].title)
        assertEquals("", r.eventsList[0].location)
        // Une période à l'envers.
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 - 10, demande = 63)
        runCurrent()
        assertEquals(GdiCalendar.CalendarEventsResponse.ResponseStatus.INVALID_DATE_RANGE, montre.dernierAgenda().status)
    }

    @Test fun agendaAbsentDemandeAIgor() = runTest {
        val (montre, s) = ouverte(GarminCapability.CALENDAR)
        val demandes = mutableListOf<Demande>()
        backgroundScope.launch { s.demandes.collect { demandes += it } }
        runCurrent()
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 3600)
        runCurrent()
        assertEquals(0, montre.dernierAgenda().eventsCount)
        assertEquals(listOf(Demande(SorteDemande.Agenda)), demandes)
        // Pas plus d'une fois par 10 min.
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 3600, demande = 64)
        runCurrent()
        assertEquals(1, demandes.size)
    }

    @Test fun agendaSansCapaciteRienNePart() = runTest {
        val (montre, s) = ouverte()
        s.donnerAgenda(agenda())
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 30 * 24 * 3600)
        runCurrent()
        assertEquals(0, montre.dernierAgenda().eventsCount)
    }

    // ---------- Position ----------

    @Test fun positionDonnee() = runTest {
        val (montre, s) = ouverte(GarminCapability.LOCATION_UPDATE)
        s.donnerPosition(PositionTelephone(maintenant - 60_000, 45.1, 5.7, 230.0, 12.0), permise = true)
        montre.demanderPosition()
        runCurrent()
        val r = montre.dernierePosition()
        assertEquals(GdiCore.GetLocationResponse.Status.OK, r.status)
        assertEquals(GarminUtils.degreesToSemicircles(45.1), r.locationData.position.lat)
        assertEquals(GarminUtils.degreesToSemicircles(5.7), r.locationData.position.lon)
        assertEquals(GdiCore.LocationData.DataType.GENERAL_LOCATION, r.locationData.datatype)
        assertEquals(12f, r.locationData.horizontalAccuracy, 0.01f)
    }

    @Test fun positionVieilleDemandeeAIgor() = runTest {
        val (montre, s) = ouverte(GarminCapability.LOCATION_UPDATE)
        val demandes = mutableListOf<Demande>()
        backgroundScope.launch { s.demandes.collect { demandes += it } }
        runCurrent()
        s.donnerPosition(PositionTelephone(maintenant - 3_600_000, 45.1, 5.7), permise = true)
        montre.demanderPosition()
        runCurrent()
        assertEquals(GdiCore.GetLocationResponse.Status.TRY_AGAIN_LATER, montre.dernierePosition().status)
        assertEquals(listOf(Demande(SorteDemande.Position)), demandes)
        // Igor répond : la demande suivante l'a.
        s.donnerPosition(PositionTelephone(maintenant, 45.2, 5.8), permise = true)
        montre.demanderPosition(demande = 65)
        runCurrent()
        assertEquals(GdiCore.GetLocationResponse.Status.OK, montre.dernierePosition().status)
    }

    @Test fun positionRefuseeParLeReglage() = runTest {
        val (montre, s) = ouverte(GarminCapability.LOCATION_UPDATE)
        val demandes = mutableListOf<Demande>()
        backgroundScope.launch { s.demandes.collect { demandes += it } }
        runCurrent()
        s.donnerPosition(PositionTelephone(maintenant, 45.1, 5.7), permise = false)
        montre.demanderPosition()
        runCurrent()
        assertEquals(GdiCore.GetLocationResponse.Status.NO_VALID_LOCATION, montre.dernierePosition().status)
        assertTrue(demandes.isEmpty())
    }

    @Test fun positionSansCapaciteRienNePart() = runTest {
        val (montre, s) = ouverte()
        s.donnerPosition(PositionTelephone(maintenant, 45.1, 5.7), permise = true)
        montre.demanderPosition()
        runCurrent()
        val r = montre.dernierePosition()
        assertEquals(GdiCore.GetLocationResponse.Status.NO_VALID_LOCATION, r.status)
        assertTrue(!r.hasLocationData())
    }

    @Test fun suiviEnDirectRefuse() = runTest {
        val (montre, _) = ouverte(GarminCapability.LOCATION_UPDATE)
        montre.demanderSuiviPosition()
        runCurrent()
        val r = montre.reponsesProtobuf.last { it.hasCoreService() }.coreService.locationUpdatedSetEnabledResponse
        assertEquals(GdiCore.LocationUpdatedSetEnabledResponse.Status.OK, r.status)
        assertEquals(GdiCore.LocationUpdatedSetEnabledResponse.RequestStatus.Status.NOT_AVAILABLE, r.requestsList.single().status)
    }
}
