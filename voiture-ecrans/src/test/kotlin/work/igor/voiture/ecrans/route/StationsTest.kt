package work.igor.voiture.ecrans.route

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationsTest {
    private fun s(nom: String, m: Int, prix: Double?, trajet: Boolean = false, detour: Int? = null, rupture: Boolean = false) =
        StationTrouvee(nom, 48.0, 2.0, m, prix, rupture, trajet, detour)

    private val vallee = s("Vallée", 4800, 1.689, true, 1)
    private val peupliers = s("Peupliers", 14200, 1.712, true, 3)
    private val centre = s("Centre", 3100, 1.729, detour = 6)
    private val foret = s("Forêt", 11000, 1.849, true, 0)
    private val moreau = s("Moreau", 2600, null, detour = 4, rupture = true)
    private val muet = s("Muet", 900, null)
    private val toutes = listOf(foret, moreau, centre, peupliers, muet, vallee)

    @Test fun `les tris - sur le trajet seulement guide, et le tri par defaut`() {
        assertEquals(listOf(TriStations.SurLeTrajet, TriStations.PlusProches, TriStations.MoinsCheres), ReglesStations.tris(guide = true))
        assertEquals(listOf(TriStations.PlusProches, TriStations.MoinsCheres), ReglesStations.tris(guide = false))
        assertEquals(TriStations.SurLeTrajet, ReglesStations.triParDefaut(true))
        assertEquals(TriStations.PlusProches, ReglesStations.triParDefaut(false))
        // Un tri « sur le trajet » resté choisi après l'arrivée redevient « plus proches ».
        assertEquals(TriStations.PlusProches, ReglesStations.triValable(TriStations.SurLeTrajet, guide = false))
    }

    @Test fun `plus proches - par distance, la rupture a la fin`() {
        assertEquals(listOf("Muet", "Centre", "Vallée", "Forêt", "Peupliers", "Moreau"), ReglesStations.trie(toutes, TriStations.PlusProches).map { it.nom })
    }

    @Test fun `moins cheres - par prix, rupture et prix inconnu puis rupture a la fin`() {
        assertEquals(listOf("Vallée", "Peupliers", "Centre", "Forêt", "Muet", "Moreau"), ReglesStations.trie(toutes, TriStations.MoinsCheres).map { it.nom })
    }

    @Test fun `sur le trajet - celles du trajet par distance, puis les autres par detour, la rupture a la fin`() {
        assertEquals(listOf("Vallée", "Forêt", "Peupliers", "Centre", "Muet", "Moreau"), ReglesStations.trie(toutes, TriStations.SurLeTrajet).map { it.nom })
    }

    @Test fun `la moins chere est en vert - jamais une station en rupture`() {
        assertEquals(vallee, ReglesStations.moinsChere(toutes))
        assertNull(ReglesStations.moinsChere(listOf(moreau, muet)))
    }

    @Test fun `les mots - prix a trois decimales, detour, rupture`() {
        assertEquals("1,689", ReglesStations.prix(vallee))
        assertEquals("rupture", ReglesStations.prix(moreau))
        assertEquals("prix non communiqué", ReglesStations.prix(muet))
        assertEquals("sur le trajet · +1 min", ReglesStations.detail(vallee, guide = true))
        assertEquals("sur le trajet · 0 min", ReglesStations.detail(foret, guide = true))
        assertEquals("+6 min", ReglesStations.detail(centre, guide = true))
        // Hors guidage, ni trajet ni détour.
        assertEquals("", ReglesStations.detail(centre, guide = false))
        assertEquals("prix de l'État · il y a 40 min", ReglesStations.source(1_000_000L, 1_000_000L + 40 * 60_000))
        assertEquals("prix de l'État · il y a 2 h", ReglesStations.source(0L, 2 * 3_600_000L + 5 * 60_000))
        assertEquals("prix de l'État", ReglesStations.source(null, 0L))
    }

    @Test fun `le carburant change d'un toucher - la liste est redemandee`() = runTest {
        val faux = FauxChercheur(stations = PrixStations(listOf(vallee, moreau), 0L))
        val e = EtatStations(guide = true)
        e.charge(faux)
        assertEquals(listOf("gazole"), faux.demandes)
        assertEquals(2, (e.liste as ListeStations.Trouvees).stations.size)
        e.carburant = Carburant.SP98
        e.charge(faux)
        assertEquals(listOf("gazole", "sp98"), faux.demandes)
        e.charge(FauxChercheur(refus = "hors ligne"))
        assertEquals(ListeStations.Refus("hors ligne"), e.liste)
    }
}
