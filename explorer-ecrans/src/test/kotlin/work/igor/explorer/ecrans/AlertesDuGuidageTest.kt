package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.guidage.SortePoint
import work.igor.explorer.ecrans.etat.AlertesDuGuidage
import work.igor.explorer.ecrans.etat.ConversionGuidage
import work.igor.explorer.ecrans.etat.GuidageVu

/** Croquis 247 : la relecture, la proposition d'un détour et « Contourner ». */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertesDuGuidageTest {
    private val geo = object : Geo {
        override val base = ""
        var n = 0
        var panne = false
        var m = 8_000
        var aires = 0
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement = JsonObject(emptyMap())
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
        override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
            if (service != "route_alertes") { aires++; return Json.parseToJsonElement("""{"ok":true,"aires":[{"nom":"Aire des Tilleuls","lat":${lat(12_000)},"lon":2.001,"m":12000,"restos":2,"cafe":"h24","toilettes":true,"gazole":1.789}]}""").jsonObject }
            n++
            if (panne) throw IllegalStateException("panne")
            return Json.parseToJsonElement("""{"ok":true,"alertes":[{"id":"a1","sorte":"accident","texte":"Accident","m":$m,"long":500,"retard_s":840,"lat":${lat(m)},"lon":2.0,"signale_ms":null,"boite":[1.99,48.06,2.01,48.08]}]}""").jsonObject
        }
    }
    private var t = 1_796_480_000_000
    private fun lat(m: Int) = 48.0 + m / 111_195.0
    private fun route(lon: Double = 2.0, duree: Double = 1_200.0) =
        Itineraire((0..200).map { PointGeo(lat(it * 100), if (it in 40..120) lon else 2.0) }, 20_000.0, duree, 0.0, null, "car", null, emptyList(), emptyList())

    private fun TestScope.tour(a: AlertesDuGuidage, p: Parcours, ici: Double, propose: Boolean = true, calcule: suspend (List<Double>) -> Itineraire? = { null }) {
        a.suis(p, ici, this, propose, calcule); runCurrent(); a.suis(p, ici, this, propose, calcule); runCurrent()
    }

    @Test fun `un detour utile se propose, et Contourner evite la boite 30 min`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; val p = Parcours(route())
        var demandes = 0
        tour(a, p, 0.0, propose = false) { demandes++; route(2.05, 1_500.0) }
        assertEquals("sans autoradio à l'écoute, rien n'est cherché", 0, demandes)
        tour(a, p, 0.0) { boite -> demandes++; assertEquals(listOf(1.99, 48.06, 2.01, 48.08), boite); route(2.05, 1_500.0) }
        assertEquals(mapOf("a1" to 5), a.autres)
        assertEquals("pas redemandé avant 5 min", 1, demandes)
        assertTrue("le rafraîchissement ne détourne pas tout seul", a.retient(route(2.05, 1_440.0), 0.0))
        assertEquals(mapOf("a1" to 4), a.autres)
        assertFalse("une route qui passe par l'accident s'applique", a.retient(route(), 0.0))
        assertFalse(a.contourne("inconnue"))
        assertTrue(a.contourne("a1"))
        assertEquals(1, a.boites().size); assertTrue(a.autres.isEmpty())
        t += 31 * 60_000L
        assertTrue(a.boites().isEmpty())
    }

    @Test fun `sans choix, la route bouge de nouveau apres 90 s, apres Continuer elle reste`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; val p = Parcours(route())
        tour(a, p, 0.0) { route(2.05, 1_500.0) }
        assertTrue(a.retient(route(2.05, 1_500.0), 0.0))
        t += 91_000
        assertFalse(a.retient(route(2.05, 1_500.0), 0.0))
        a.gardeRoute("a1")
        assertTrue(a.autres.isEmpty())
        assertTrue(a.retient(route(2.05, 1_500.0), 0.0)); assertFalse("la même route, à jour, s'applique", a.retient(route(), 0.0))
        t += 400_000; var n = 0
        tour(a, p, 0.0) { n++; route(2.05, 1_500.0) }
        assertEquals("plus aucun détour cherché pour elle", 0, n)
    }

    @Test fun `un trace remplace pendant la demande - le detour est cherche de nouveau`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; val p = Parcours(route()); val q = Parcours(route()); var n = 0
        a.suis(p, 0.0, this, true) { null }; runCurrent()
        a.suis(p, 0.0, this, true) { kotlinx.coroutines.delay(1_000); n++; route(2.05, 1_500.0) }; runCurrent()
        a.suis(q, 0.0, this, true) { null }
        testScheduler.advanceTimeBy(1_500); runCurrent()
        assertTrue(a.autres.isEmpty())
        tour(a, q, 0.0) { n++; route(2.05, 1_500.0) }
        assertEquals(2, n); assertEquals(mapOf("a1" to 5), a.autres)
    }

    @Test fun `trop loin pour etre montree, une alerte ne propose aucun detour`() = runTest {
        geo.m = 40_000
        val a = AlertesDuGuidage(geo) { t }; var n = 0
        val loin = Itineraire((0..500).map { PointGeo(lat(it * 100), 2.0) }, 50_000.0, 2_000.0, 0.0, null, "car", null, emptyList(), emptyList())
        tour(a, Parcours(loin), 0.0) { n++; null }
        assertEquals(1, a.alertes.size); assertEquals(0, n)
    }

    @Test fun `le meme chemin recalcule ne redemande ni aires ni detour`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; var n = 0
        tour(a, Parcours(route()), 0.0) { n++; route(2.05, 1_500.0) }
        t += 30_000
        tour(a, Parcours(route()), 300.0) { n++; route(2.05, 1_500.0) }
        assertEquals(listOf(1, 1), listOf(n, geo.aires)); assertEquals(mapOf("a1" to 5), a.autres)
        assertEquals(1, a.aires.size)
    }

    @Test fun `un detour qui ne gagne rien ne se propose pas, et la meme route non plus`() = runTest {
        for (r in listOf(route(2.05, 2_000.0), route(duree = 1_200.0), null)) {
            val a = AlertesDuGuidage(geo) { t }
            tour(a, Parcours(route()), 0.0) { r }
            assertTrue(a.autres.isEmpty())
        }
    }

    @Test fun `lues toutes les 2 min, gardees sans reponse, replacees sur une autre route, 15 s apres un recalcul`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; val p = Parcours(route())
        tour(a, p, 0.0); t += 60_000; tour(a, p, 0.0)
        assertEquals(1, geo.n)
        geo.panne = true; t += 61_000; tour(a, p, 0.0)
        assertEquals(2, geo.n); assertEquals(1, a.alertes.size)
        val autre = Parcours(route(2.05))
        tour(a, autre, 0.0)
        assertTrue("plus sur la route", a.alertes.isEmpty())
        assertEquals(2, geo.n); t += 15_000; tour(a, autre, 0.0); assertEquals(3, geo.n)
    }

    @Test fun `la trame porte l'alerte, son detour et l'aire`() = runTest {
        val a = AlertesDuGuidage(geo) { t }; val p = Parcours(route())
        tour(a, p, 0.0) { route(2.05, 1_500.0) }
        val g = GuidageVu(p, 100.0, PointGeo(lat(100), 2.0), 30.0, Destination(PointGeo(lat(20_000), 2.0), "Pontoise", emptyList(), emptyList()), null, null, null, emptyList(), emptyList(), null, null, alertes = a.alertes, aires = a.aires, autres = a.autres)
        val l = ConversionGuidage.devant(g, entier = true)
        val x = l.first { it.t == SortePoint.Alerte }
        assertEquals(listOf<Any?>("a1", "Accident", 14, 5), listOf(x.id, x.nom, x.retardMin, x.autreMin))
        assertEquals(7_900.0, x.m.toDouble(), 30.0)
        assertEquals(1.789, l.first { it.t == SortePoint.Aire }.prix!!, 0.0)
    }
}
