// Igor Connect (AGPL-3.0, voir LICENSE) : points, alarmes, trouver la montre, agenda et position, par le pilote.
package work.igor.connect

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.ChercherMontre
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.EnvoyerAlarmes
import work.igor.connect.contrat.EnvoyerPoints
import work.igor.connect.contrat.EvenementMontre
import work.igor.connect.contrat.Oublier
import work.igor.connect.contrat.OublierPosition
import work.igor.connect.contrat.PointMontre
import work.igor.connect.contrat.PositionTelephone
import work.igor.connect.contrat.QuoiEnvoi
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.SorteDemande
import work.igor.connect.fit.PointsFit
import work.igor.connect.fit.ReglagesFit
import work.igor.connect.montre.FausseMontre
import java.io.File
import java.time.ZoneOffset

class PiloteMontreFinTest {
    @get:Rule val dossier = TemporaryFolder()

    private val maintenant = 1_796_500_000_000L
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"
    private val points = listOf(PointMontre("Maison", 45.19, 5.72, 215.0), PointMontre("Lac Blanc", 45.13, 6.11))
    private val alarmes = listOf(AlarmeMontre(6, 45, jours = 0x1F), AlarmeMontre(9, 0, active = false))

    private class Banc(val pilote: Pilote, val liaison: PiloteTest.FausseLiaison, val client: PiloteTest.FauxClient, val journal: Journal) {
        fun etats() = client.messages.filterIsInstance<EnvoiMontreEtat>()
        fun demandes() = client.messages.filterIsInstance<Demande>()
    }

    private fun TestScope.banc(): Banc {
        val depot = Depot(File(dossier.root, "depot"), { maintenant })
        val liaison = PiloteTest.FausseLiaison()
        val journal = Journal(File(dossier.root, "journal.txt"), { testScheduler.currentTime })
        val io = StandardTestDispatcher(testScheduler)
        val pilote = Pilote(depot, liaison, journal, { maintenant }, backgroundScope, io, ZoneOffset.UTC)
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

    private fun TestScope.brancher(b: Banc, vararg capacites: GarminCapability): FausseMontre {
        val montre = FausseMontre(capacitesEnPlus = capacites.toSet())
        b.liaison.brancher(montre)
        attendre { b.pilote.etat.value.connectee }
        attendre { b.journal.derniers(50).any { it.evenement == Evenement.SynchroFinie } }
        return montre
    }

    // ---------- Les points ----------

    @Test fun pointsEnvoyes() = runTest {
        val b = banc()
        val montre = brancher(b, GarminCapability.WAYPOINT_TRANSFER)
        b.pilote.recevoir(EnvoyerPoints(id, points))
        attendre { b.etats().isNotEmpty() }
        assertEquals(EnvoiMontreEtat(id, QuoiEnvoi.POINTS, true), b.etats().single())
        assertEquals(listOf(Triple(128, 8, montre.fichiersRecus.single().size)), montre.creations)
        assertTrue(PointsFit.relis(montre.fichiersRecus.single(), points))
        assertTrue(b.journal.derniers(200).any { it.evenement == Evenement.PointsEnvoyes })
    }

    @Test fun pointsSansLaCapacite() = runTest {
        val b = banc()
        val montre = brancher(b)
        b.pilote.recevoir(EnvoyerPoints(id, points))
        attendre { b.etats().isNotEmpty() }
        assertEquals(EnvoiMontreEtat(id, QuoiEnvoi.POINTS, false, RaisonParcours.NON_PRIS), b.etats().single())
        assertTrue(montre.creations.isEmpty())
    }

    @Test fun pointsSansMontreOuVides() = runTest {
        val b = banc()
        b.pilote.recevoir(EnvoyerPoints(id, points))
        attendre { b.etats().isNotEmpty() }
        assertEquals(RaisonParcours.MONTRE_ABSENTE, b.etats().single().raison)
        b.pilote.recevoir(EnvoyerPoints(id, emptyList()))
        attendre { b.etats().size == 2 }
        assertEquals(RaisonParcours.INVALIDE, b.etats().last().raison)
    }

    // ---------- Les alarmes ----------

    @Test fun alarmesEnvoyees() = runTest {
        val b = banc()
        val montre = brancher(b)
        b.pilote.recevoir(EnvoyerAlarmes(id, alarmes))
        attendre { b.etats().isNotEmpty() }
        assertEquals(EnvoiMontreEtat(id, QuoiEnvoi.ALARMES, true), b.etats().single())
        assertEquals(listOf(Triple(128, 2, montre.fichiersRecus.single().size)), montre.creations)
        assertTrue(ReglagesFit.relis(montre.fichiersRecus.single(), alarmes))
    }

    @Test fun alarmesRefuseesAvecReglagesEnDirect() = runTest {
        val b = banc()
        val montre = brancher(b, GarminCapability.REALTIME_SETTINGS)
        b.pilote.recevoir(EnvoyerAlarmes(id, alarmes))
        attendre { b.etats().isNotEmpty() }
        assertEquals(RaisonParcours.NON_PRIS, b.etats().single().raison)
        assertTrue(montre.creations.isEmpty())
        b.pilote.recevoir(EnvoyerAlarmes(id, emptyList()))
        attendre { b.etats().size == 2 }
        assertEquals(RaisonParcours.INVALIDE, b.etats().last().raison)
    }

    // ---------- Trouver la montre ----------

    @Test fun trouverLaMontre() = runTest {
        val b = banc()
        val montre = brancher(b, GarminCapability.FIND_MY_WATCH)
        b.pilote.recevoir(ChercherMontre(id, true))
        attendre { b.etats().isNotEmpty() }
        assertEquals(EnvoiMontreEtat(id, QuoiEnvoi.TROUVER, true), b.etats().single())
        assertEquals(listOf(60), montre.chercheRecus)
        b.pilote.recevoir(ChercherMontre(id, false))
        attendre { b.etats().size == 2 }
        assertEquals(listOf(60, -1), montre.chercheRecus)
    }

    @Test fun trouverSansLaCapacite() = runTest {
        val b = banc()
        val montre = brancher(b)
        b.pilote.recevoir(ChercherMontre(id, true))
        attendre { b.etats().isNotEmpty() }
        assertEquals(EnvoiMontreEtat(id, QuoiEnvoi.TROUVER, false, RaisonParcours.NON_PRIS), b.etats().single())
        assertTrue(montre.chercheRecus.isEmpty())
    }

    // ---------- L'agenda ----------

    private fun FausseMontre.dernierAgenda(): GdiCalendar.CalendarEventsResponse =
        reponsesProtobuf.last { it.hasCalendarEventsService() }.calendarEventsService.calendarEventsResponse

    @Test fun agendaDonneAvantLaConnexionPuisServi() = runTest {
        val b = banc()
        val rdv = EvenementMontre("Dentiste", maintenant + 3_600_000, maintenant + 5_400_000, lieu = "Grenoble")
        b.pilote.recevoir(AgendaMontre(maintenant, listOf(rdv)))
        val montre = brancher(b, GarminCapability.CALENDAR)
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 7 * 86_400)
        attendre { montre.reponsesProtobuf.any { it.hasCalendarEventsService() } }
        val r = montre.dernierAgenda()
        assertEquals(GdiCalendar.CalendarEventsResponse.ResponseStatus.OK, r.status)
        assertEquals("Dentiste", r.eventsList.single().title)
        assertFalse(b.demandes().any { it.sorte == SorteDemande.Agenda })
    }

    @Test fun agendaAbsentDemandeAIgor() = runTest {
        val b = banc()
        val montre = brancher(b, GarminCapability.CALENDAR)
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 86_400)
        attendre { b.demandes().any { it.sorte == SorteDemande.Agenda } }
        // Igor répond : la demande suivante est servie.
        b.pilote.recevoir(AgendaMontre(maintenant, listOf(EvenementMontre("Réunion", maintenant + 60_000, maintenant + 120_000))))
        runCurrent()
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 86_400, demande = 70)
        attendre { montre.reponsesProtobuf.count { it.hasCalendarEventsService() } == 2 }
        assertEquals("Réunion", montre.dernierAgenda().eventsList.single().title)
    }

    // ---------- La position du téléphone ----------

    private fun FausseMontre.dernierePosition(): GdiCore.GetLocationResponse =
        reponsesProtobuf.last { it.hasCoreService() && it.coreService.hasGetLocationResponse() }.coreService.getLocationResponse

    @Test fun positionServieEtOubliee() = runTest {
        val b = banc()
        val montre = brancher(b, GarminCapability.LOCATION_UPDATE)
        montre.demanderPosition()
        attendre { montre.reponsesProtobuf.any { it.hasCoreService() } }
        assertEquals(GdiCore.GetLocationResponse.Status.TRY_AGAIN_LATER, montre.dernierePosition().status)
        attendre { b.demandes().any { it.sorte == SorteDemande.Position } }
        b.pilote.recevoir(PositionTelephone(maintenant, 45.19, 5.72, 215.0, 12.0))
        runCurrent()
        montre.demanderPosition(demande = 71)
        attendre { montre.reponsesProtobuf.count { it.hasCoreService() } == 2 }
        assertEquals(GdiCore.GetLocationResponse.Status.OK, montre.dernierePosition().status)
        b.pilote.recevoir(OublierPosition)
        runCurrent()
        montre.demanderPosition(demande = 72)
        attendre { montre.reponsesProtobuf.count { it.hasCoreService() } == 3 }
        assertEquals(GdiCore.GetLocationResponse.Status.NO_VALID_LOCATION, montre.dernierePosition().status)
    }

    @Test fun oublierEffaceAgendaEtPosition() = runTest {
        val b = banc()
        b.pilote.recevoir(AgendaMontre(maintenant, listOf(EvenementMontre("Dentiste", maintenant + 60_000, maintenant + 120_000))))
        b.pilote.recevoir(PositionTelephone(maintenant, 45.19, 5.72))
        runCurrent()
        b.pilote.recevoir(Oublier)
        runCurrent()
        b.liaison.appairee.value = true // appairée de nouveau
        runCurrent()
        val montre = brancher(b, GarminCapability.CALENDAR, GarminCapability.LOCATION_UPDATE)
        montre.demanderAgenda(maintenant / 1000, maintenant / 1000 + 86_400)
        montre.demanderPosition()
        attendre { montre.reponsesProtobuf.count { it.hasCalendarEventsService() || it.hasCoreService() } == 2 }
        assertTrue(montre.dernierAgenda().eventsList.isEmpty())
        assertEquals(GdiCore.GetLocationResponse.Status.TRY_AGAIN_LATER, montre.dernierePosition().status)
    }
}
