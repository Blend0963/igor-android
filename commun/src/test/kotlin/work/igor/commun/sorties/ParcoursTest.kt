package work.igor.commun.sorties

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.explorer.PointGeo

/** « Créer un parcours » (croquis 212) : la réponse d'igor-geo, la demande, les parcours gardés. Lieux inventés. */
class ParcoursTest {
    private val corps = """{"ok":true,"boucles":[
      {"id":"bo-0123456789ab","nom":"Par le sud","distance_km":20.04,"montee_m":1720,"temps_min":185,"terrain":{"goudron":9,"chemin":58,"sentier":33},"hors_route":91,"connu":88,
       "points":[[45.1,5.8],[45.11,5.81],[45.12,5.8],[45.1,5.8]],"sols":"gcsg","profil":[900,null,1200.5]},
      {"id":"../x","nom":"faux","distance_km":1,"points":[[1,2],[1,3],[1,4]]},
      {"id":"bo-0123456789ac","nom":"Trop court","distance_km":3,"points":[[45.1,5.8]]},
      {"id":"bo-0123456789ad","nom":"Point faux","distance_km":3,"points":[[45.1,5.8],[95,5.8],[45.1,5.8]]}],"credits":["© OpenStreetMap"]}"""

    @Test fun `une boucle se lit champ par champ, une mauvaise est sautee`() {
        val l = LecturesParcours.boucles(corps, ReglagesParcours())!!
        assertEquals(1, l.size)
        val b = l[0]
        assertEquals("Par le sud", b.nom); assertEquals(1720, b.monteeM); assertEquals(185, b.tempsMin); assertEquals(91, b.horsRoute); assertEquals(88, b.connu)
        assertEquals(listOf(.02, .62, .98, .02), b.couleurs); assertEquals(listOf(900.0, null, 1200.5), b.profil); assertEquals(PointGeo(45.11, 5.81), b.points[1])
        assertNull(LecturesParcours.boucles("""{"ok":false,"error":"x"}""", ReglagesParcours())); assertNull(LecturesParcours.boucles("<html>", ReglagesParcours()))
        assertEquals(emptyList<Boucle>(), LecturesParcours.boucles("""{"ok":true,"boucles":[]}""", ReglagesParcours()))
    }

    @Test fun `garde puis relu, rien ne change`() {
        val l = LecturesParcours.boucles(corps, ReglagesParcours(SportSortie.RANDONNEE, 21, 650, TerrainVoulu.SENTIERS))!!
        assertEquals(l, LecturesParcours.lis(LecturesParcours.ecris(l)))
        val sans = l.map { it.copy(monteeM = null, tempsMin = null, voulu = ReglagesParcours()) }
        assertEquals(sans, LecturesParcours.lis(LecturesParcours.ecris(sans)))
        assertEquals(emptyList<Boucle>(), LecturesParcours.lis(null)); assertEquals(emptyList<Boucle>(), LecturesParcours.lis("n'importe quoi"))
    }

    @Test fun `les reglages restent dans leurs bornes`() {
        assertEquals(3, ReglagesParcours().avecKm(1).km); assertEquals(50, ReglagesParcours().avecKm(80).km)
        assertEquals(2000, ReglagesParcours().avecMontee(9000).monteeM); assertNull(ReglagesParcours().avecMontee(null).monteeM)
    }

    private fun porte(status: Int, corps: String, vu: MutableList<String> = ArrayList()): Porte = Porte { _, path, _ -> vu += path; Answer(status, corps) }

    @Test fun `la demande dit la place, la distance et le terrain, rien de plus`() = runBlocking {
        val vu = ArrayList<String>(); val c = ClientSorties(porte(200, corps, vu)); val ici = PointGeo(45.123456, 5.8)
        c.boucles(ici, ReglagesParcours(), null, 0)
        c.boucles(ici, ReglagesParcours(SportSortie.COURSE, 10, 200, TerrainVoulu.GOUDRON), 5.234, 2)
        assertEquals(listOf("/site/app/geo/boucles?lat=45.1235&lon=5.8&km=20&terrain=chemins&sport=trail",
            "/site/app/geo/boucles?lat=45.1235&lon=5.8&km=10&terrain=goudron&sport=course&montee=200&allure=5.2&tour=2"), vu)
    }

    @Test fun `un refus se dit en francais simple`() = runBlocking {
        fun mot(status: Int, corps: String) = runBlocking { runCatching { ClientSorties(porte(status, corps)).boucles(PointGeo(45.0, 5.0), ReglagesParcours(), null, 0) }.exceptionOrNull() as SiteException }.message.orEmpty()
        assertTrue(mot(503, """{"ok":false,"error":"parcours pas encore installés"}""").contains("BRouter"))
        assertTrue(mot(502, """{"ok":false,"error":"calcul des parcours injoignable"}""").contains("ne répond pas"))
        assertTrue(mot(503, """{"ok":false,"error":"d'autres parcours se dessinent, réessayez dans un instant"}""").contains("instant"))
        assertTrue(mot(200, "<html>").isNotBlank())
    }
}
