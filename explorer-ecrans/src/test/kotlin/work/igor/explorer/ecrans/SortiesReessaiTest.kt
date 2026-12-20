package work.igor.explorer.ecrans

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

    @Test fun `un refus du role ne redemande pas`() = runTest {
        val appels = mutableListOf<String>()
        val (etat, m) = moteur(listOf(Answer(403, """{"ok":false,"error":"not allowed"}""")), appels)
        m.charge()
        assertEquals(1, appels.size)
        assertTrue(etat.avis.value ?: "", (etat.avis.value ?: "").contains("rôle"))
    }
}
