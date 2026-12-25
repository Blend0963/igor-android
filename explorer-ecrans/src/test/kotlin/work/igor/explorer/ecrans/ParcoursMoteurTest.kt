package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.MagasinEnMemoire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sorties.ClientSorties
import work.igor.explorer.ecrans.sport.appli.EtatParcours
import work.igor.explorer.ecrans.sport.appli.MoteurParcours
import work.igor.explorer.ecrans.sport.appli.VueParcours
import work.igor.explorer.ecrans.sport.appli.enDepart

/** « Créer un parcours » (croquis 212) : dessiner, en demander d'autres, garder. Lieux inventés. */
@OptIn(ExperimentalCoroutinesApi::class)
class ParcoursMoteurTest {
    private fun corps(vararg ids: Int) = """{"ok":true,"boucles":[${ids.joinToString(",") { """{"id":"bo-00000000000$it","nom":"Par l'est","distance_km":20.0,"montee_m":300,"terrain":{"chemin":100},"connu":90,"points":[[45.1,5.8],[45.11,5.81],[45.1,5.8]],"sols":"ccc","profil":[200,300]}""" }}]}"""
    private val ici = PointGeo(45.1, 5.8)

    private fun banc(memoire: MagasinEnMemoire? = null, ici: () -> PointGeo? = { this.ici }, porte: Porte): Pair<EtatParcours, MoteurParcours> {
        val e = EtatParcours().apply { vue.value = VueParcours.CREER }
        return e to MoteurParcours(e, ClientSorties(porte), { null }, memoire, ici)
    }

    @Test fun `dessiner ouvre les boucles, la premiere choisie`() = runTest {
        val (e, m) = banc { _, _, _ -> Answer(200, corps(1, 2)) }
        m.dessine()
        assertEquals(VueParcours.BOUCLES, e.vue.value); assertEquals("bo-000000000001", e.choisie.value); assertEquals(2, e.boucles.value.size); assertEquals(false, e.enCours.value)
    }

    @Test fun `sans position, sans boucle ou sans reponse - on reste, et la raison est dite`() = runTest {
        banc(ici = { null }) { _, _, _ -> error("rien ne part") }.let { (e, m) -> m.dessine(); assertEquals(MoteurParcours.SANS_POSITION, e.avis.value); assertEquals(VueParcours.CREER, e.vue.value) }
        banc { _, _, _ -> Answer(200, corps()) }.let { (e, m) -> m.dessine(); assertEquals(MoteurParcours.AUCUNE, e.avis.value); assertEquals(VueParcours.CREER, e.vue.value) }
        banc { _, _, _ -> Answer(503, """{"ok":false,"error":"parcours pas encore installés"}""") }.let { (e, m) -> m.dessine(); assertTrue(e.avis.value!!.contains("BRouter")); assertEquals(false, e.enCours.value) }
    }

    @Test fun `d'autres boucles - d'autres directions, les premieres restent si rien ne vient`() = runTest {
        val vu = ArrayList<String>()
        val (e, m) = banc { _, p, _ -> vu += p; Answer(200, if ("tour=1" in p) corps(3) else if ("tour=" in p) corps() else corps(1)) }
        m.dessine(); m.autres()
        assertEquals("bo-000000000003", e.choisie.value)
        m.autres()
        assertEquals("bo-000000000003", e.choisie.value); assertEquals(MoteurParcours.AUCUNE_AUTRE, e.avis.value)
        assertEquals(listOf(false, true, true), vu.map { "tour=" in it })
    }

    @Test fun `la page quittee pendant le dessin ne se rouvre pas`() = runTest {
        val (e, m) = banc { _, _, _ -> delay(5_000); Answer(200, corps(1)) }
        launch { m.dessine() }; runCurrent(); assertTrue(e.enCours.value)
        m.abandonne(); e.recule(); advanceUntilIdle()
        assertEquals(VueParcours.FERMEE, e.vue.value); assertEquals(false, e.enCours.value); assertTrue(e.boucles.value.isEmpty())
    }

    @Test fun `garder, relire, rouvrir, retirer`() = runTest {
        val memoire = MagasinEnMemoire()
        val (e, m) = banc(memoire) { _, _, _ -> Answer(200, corps(1)) }
        m.dessine(); val b = e.boucles.value[0]; m.garde(b); m.garde(b)
        assertEquals(1, e.gardees.value.size)
        val (e2, m2) = banc(memoire) { _, _, _ -> error("rien ne part") }
        m2.init(); assertEquals(listOf(b), e2.gardees.value)
        m2.ouvre(b); assertTrue(e2.dejaGardee.value); assertEquals(VueParcours.BOUCLES, e2.vue.value)
        m2.retire(b); assertTrue(e2.gardees.value.isEmpty())
    }

    @Test fun `sur la carte, la boucle est un depart deja connu`() = runTest {
        val (e, m) = banc { _, _, _ -> Answer(200, corps(1)) }; m.dessine()
        val (d, f) = e.boucles.value[0].enDepart()
        assertEquals(d.id, f.id); assertEquals("20 km · Chemins, par l'est", d.nom); assertEquals(3, f.points.size); assertEquals(300, f.pointHautM); assertNull(f.descenteM); assertEquals(false, f.gpx)
    }
}
