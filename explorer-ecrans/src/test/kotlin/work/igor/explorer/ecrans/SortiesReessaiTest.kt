package work.igor.explorer.ecrans

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.sorties.ClientSorties
import work.igor.commun.sorties.LieuSortie
import work.igor.explorer.ecrans.sport.appli.EtatSorties
import work.igor.explorer.ecrans.sport.appli.MoteurSorties

/** La page Sorties redemande seule quand Overpass est lent, puis dit la vraie raison (retour du 20 décembre). */
class SortiesReessaiTest {
    private val ok = """{"ok":true,"sorties":[],"credits":["OpenStreetMap"]}"""
    private val lent = """{"ok":false,"error":"sentiers indisponibles"}"""

    private fun moteur(reponses: List<Answer>, appels: MutableList<String>): Pair<EtatSorties, MoteurSorties> {
        var i = 0
        val porte = Porte { _, path, _ -> appels += path; reponses[minOf(i++, reponses.size - 1)] }
        val etat = EtatSorties().apply { lieu.value = LieuSortie("Annecy", "", 45.9, 6.12) }
        return etat to MoteurSorties(etat, ClientSorties(porte), { null }, null, { null }, attenteMs = 10)
    }

    @Test fun `deux echecs puis la liste arrive`() = runTest {
        val appels = mutableListOf<String>()
        val (etat, m) = moteur(listOf(Answer(502, lent), Answer(502, lent), Answer(200, ok)), appels)
        m.charge()
        assertEquals(3, appels.size)
        assertNotNull(etat.liste.value)
        assertNull(etat.avis.value)
    }

    @Test fun `trois echecs donnent la vraie raison`() = runTest {
        val appels = mutableListOf<String>()
        val (etat, m) = moteur(listOf(Answer(502, lent)), appels)
        m.charge()
        assertEquals(3, appels.size)
        val avis = etat.avis.value ?: ""
        assertTrue(avis, avis.contains("Overpass"))
        assertEquals(false, etat.enCours.value)
    }

    private fun uneSortie(id: Int) = """{"ok":true,"sorties":[{"id":"osm-r$id","nom":"Tour $id","distance_km":12.0,"boucle":true,"complet":true,"depart":[45.9,6.1]}],"credits":[]}"""

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun `changer de sport pendant une lecture lente - la vieille reponse n'ecrase pas la nouvelle`() = runTest {
        val porte = Porte { _, path, _ -> if ("sport=randonnee" in path) { kotlinx.coroutines.delay(5_000); Answer(200, uneSortie(1)) } else { kotlinx.coroutines.delay(1_000); Answer(200, uneSortie(2)) } }
        val etat = EtatSorties().apply { lieu.value = LieuSortie("Annecy", "", 45.9, 6.12) }
        val m = MoteurSorties(etat, ClientSorties(porte), { null }, null, { null })
        launch { m.charge() }; runCurrent()
        launch { m.sport(work.igor.commun.sorties.SportSortie.VTT) }; runCurrent()
        assertTrue(etat.enCours.value); assertNull(etat.liste.value)
        advanceUntilIdle()
        assertEquals("osm-r2", etat.liste.value!!.sorties.single().id); assertEquals(false, etat.enCours.value)
    }

    @Test fun `trier ne relit rien, un autre rayon relit, le ski en station ne demande rien`() = runTest {
        val appels = mutableListOf<String>()
        val (etat, m) = moteur(listOf(Answer(200, uneSortie(1))), appels)
        m.charge(); m.filtre(work.igor.commun.sorties.Filtres(tri = work.igor.commun.sorties.TriSorties.LONGUE, type = work.igor.commun.sorties.TypeRando.PR))
        assertEquals(1, appels.size); assertTrue("rayon_km=15" in appels[0])
        m.filtre(etat.filtres.value.copy(rayonKm = 30))
        assertEquals(2, appels.size); assertTrue("rayon_km=30" in appels[1])
        m.sport(work.igor.commun.sorties.SportSortie.VTT)
        assertNull("le type de randonnée ne vaut qu'à pied", etat.filtres.value.type); assertEquals(3, appels.size)
        m.sport(work.igor.commun.sorties.SportSortie.SKI_STATION)
        assertEquals(3, appels.size); assertNull(etat.liste.value); assertEquals(false, etat.enCours.value)
    }

    @Test fun `un refus du role ne redemande pas`() = runTest {
        val appels = mutableListOf<String>()
        val (etat, m) = moteur(listOf(Answer(403, """{"ok":false,"error":"not allowed"}""")), appels)
        m.charge()
        assertEquals(1, appels.size)
        assertTrue(etat.avis.value ?: "", (etat.avis.value ?: "").contains("rôle"))
    }
}
