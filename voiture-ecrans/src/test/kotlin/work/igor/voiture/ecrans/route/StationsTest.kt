package work.igor.voiture.ecrans.route

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.ecrans.route.SurLeTrajetAutoradioTest.Companion.STATIONS

/** Les Stations (croquis 248) : la plus avantageuse détour compris, l'ordre, les mots, le réservoir. */
class StationsTest {
    private val l = STATIONS.map { ReglesStations.de(it, Carburant.Gazole) }
    private val tilleuls = l[0]
    private val rondPoint = l[2]
    private val col = l[3]
    private val vignes = l[4]
    private val rupture = StationTrouvee("Garage Moreau", 48.0, 2.0, 2600, null, true)
    private val muet = StationTrouvee("Station du Moulin", 48.0, 2.0, 900, null, false)

    @Test fun `the best one counts the detour, never a closed or dry one`() {
        assertEquals(rondPoint, ReglesStations.avantageuse(l + rupture + muet))
        // Un centime de moins ne vaut pas vingt minutes.
        assertEquals(rondPoint, ReglesStations.avantageuse(l + col.copy(prix = 1.679, detourMin = 20)))
        assertNull(ReglesStations.avantageuse(listOf(rupture, muet, vignes)))
        // Hors de portée du réservoir : la meilleure de celles que l'on peut atteindre.
        assertEquals("Station des Tilleuls", ReglesStations.avantageuse(l, Reservoir(60, 40))?.nom)
    }

    @Test fun `by distance, the unknown prices then the closed and dry ones last`() {
        assertEquals(listOf(12_000, 18_000, 27_400, 40_000, 900, 61_000, 2_600), ReglesStations.ordre(l + rupture + muet).map { it.distanceM })
    }

    @Test fun `the words`() {
        assertEquals("12 km · sur l'autoroute", ReglesStations.detail(tilleuls))
        assertEquals("27 km · détour 4 min", ReglesStations.detail(rondPoint))
        assertEquals("61 km · ouvre à 06:00", ReglesStations.detail(vignes))
        assertEquals("900 m", ReglesStations.detail(muet))
        assertEquals("1,689", ReglesStations.prix(rondPoint)); assertEquals("rupture", ReglesStations.prix(rupture)); assertEquals("prix inconnu", ReglesStations.prix(muet))
    }

    @Test fun `what this fill up saves, against the average of the list`() {
        assertEquals(1.872, ReglesStations.gagne(rondPoint, l, 48)!!, 0.01)
        assertNull(ReglesStations.gagne(tilleuls, l, 48)); assertNull(ReglesStations.gagne(rondPoint, listOf(rondPoint), 48))
    }

    @Test fun `the tank only when the car gives it, the range only with a trusted average`() {
        assertNull(ReglesStations.reservoir(null, 6.0)); assertNull(ReglesStations.reservoir(0.0, 6.0))
        assertEquals(Reservoir(48, 300), ReglesStations.reservoir(27.3, 6.0))
        assertEquals(Reservoir(48, null), ReglesStations.reservoir(27.3, null)); assertNull(ReglesStations.reservoir(50.0, 0.0)!!.autonomieKm)
    }

    @Test fun `along the trip or around, the fuel changes the list`() = runTest {
        val faux = FauxChercheur(stations = PrixStations(listOf(rondPoint), 0L), leLong = STATIONS)
        val e = EtatStations(guide = true)
        e.charge(faux)
        assertEquals(listOf("le long carburant"), faux.demandes); assertEquals(5, (e.liste as ListeStations.Trouvees).stations.size)
        e.surTrajet = false; e.carburant = Carburant.SP98; e.charge(faux)
        assertEquals("sp98", faux.demandes.last()); assertEquals(1, (e.liste as ListeStations.Trouvees).stations.size)
        e.charge(FauxChercheur(refus = "hors ligne")); assertEquals(ListeStations.Refus("hors ligne"), e.liste)
        assertEquals(false, EtatStations(guide = false).surTrajet)
    }
}
