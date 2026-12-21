package work.igor.commun.explorer

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 157 : « Sur le trajet », la recherche le long de la route (service `route_le_long` d'igor-geo). */
class LeLongTest {
    private class FausseGeo(private val reponse: String) : Geo {
        var service: String? = null
        var corps: JsonObject? = null
        override val base = "https://igor.example/site/app/geo/"
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement = error("non")
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = error("non")
        override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
            this.service = service; corps = donnees
            return Json.parseToJsonElement(reponse).jsonObject
        }
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }

    private val route = (0..1000).map { PointGeo(48.0 + it * 0.002, 2.0) }

    @Test fun `la demande suit le contrat d'igor-geo`() = runBlocking {
        val g = FausseGeo("""{"ok":true,"a":1,"lieux":[],"sources":["maison"],"degrade":false,"tronque":false}""")
        val d = DemandeLeLong(route, PointGeo(48.01, 2.0), vitesseMs = 25.0, departMs = 1_700_000_000_000, genres = listOf(GenreLeLong.CARBURANT, GenreLeLong.CARBURANT, GenreLeLong.CAFES),
            q = "  McDo\u200B ", carburant = "gazole", ouvertAuPassage = true, sansDetour = false)
        ClientLeLong(g).cherche(d)
        assertEquals("route_le_long", g.service)
        val c = g.corps!!
        assertEquals(1, c["v"]!!.jsonPrimitive.content.toInt())
        assertTrue(c["points"]!!.jsonArray.size <= 400)
        assertEquals("2.0", c["points"]!!.jsonArray[0].jsonArray[0].jsonPrimitive.content)  // [lon, lat]
        assertEquals(listOf("carburant", "cafes"), c["genres"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("McDo", c["q"]!!.jsonPrimitive.content)
        assertEquals("90.0", c["vitesse_kmh"]!!.jsonPrimitive.content)
        assertEquals("gazole", c["carburant"]!!.jsonPrimitive.content)
        assertEquals("true", c["ouvert_au_passage"]!!.jsonPrimitive.content)
        assertFalse("sans_detour" in c && c["sans_detour"]!!.jsonPrimitive.content == "true")
    }

    @Test fun `la reponse est lue champ par champ, un lieu faux est oublie`() = runBlocking {
        val g = FausseGeo("""{"ok":true,"a":5,"sources":["maison","ministere"],"degrade":true,"tronque":true,"lieux":[
          {"id":"n1","genre":"carburant","nom":"Relais A6","marque":"Total","lat":48.5,"lon":2.4,"along_m":42100,"off_m":120,
           "detour_min":0.4,"estime":false,"autoroute":true,"aire":"Aire de Nemours","passage_ms":1700000100000,"ouvert":true,
           "ferme_a":"22:00","ouvre_a":null,"prix":{"gazole":1.789,"sp98":1.95,"maj":"2026-12-21"},"source":"maison"},
          {"id":"n2","genre":"inconnu","nom":"X","lat":48,"lon":2,"along_m":1},
          {"id":"n3","genre":"boulangeries","nom":"","lat":91,"lon":2,"along_m":1},
          {"id":"n4","genre":"boulangeries","nom":"","lat":48.2,"lon":2.1,"along_m":9000,"off_m":800,"detour_min":2.4,"ouvert":null}
        ]}""")
        val r = ClientLeLong(g).cherche(DemandeLeLong(route, null, 0.0, 0, listOf(GenreLeLong.CARBURANT)))
        assertEquals(2, r.lieux.size)
        val a = r.lieux[0]
        assertEquals("Relais A6", a.nom); assertEquals("Total", a.marque)
        assertEquals(42.1, a.km, 0.01)
        assertTrue(a.autoroute); assertEquals("Aire de Nemours", a.aire)
        assertEquals(true, a.ouvert); assertEquals("22:00", a.fermeA)
        assertEquals(1.789, a.prix["gazole"]!!, 1e-9)
        assertNull(a.prix["maj"])
        assertTrue(a.surLaRoute)
        val b = r.lieux[1]
        assertEquals("Boulangerie", b.nom)        // sans nom : le libellé du genre
        assertNull(b.ouvert); assertFalse(b.surLaRoute)
        assertTrue(r.degrade); assertTrue(r.tronque)
        assertTrue(r.maison)
    }

    @Test fun `une reponse sans ok leve une erreur lisible`() = runBlocking {
        try { ClientLeLong(FausseGeo("""{"error":"x"}""")).cherche(DemandeLeLong(route, null, 0.0, 0, listOf(GenreLeLong.CAFES))); error("attendu") }
        catch (e: GeoException) { assertEquals("Recherche indisponible.", e.message) }
    }

    @Test fun `l'etat du passage dit peut-etre ferme`() {
        val base = LieuLeLong("i", GenreLeLong.CAFES, "Café", "", PointGeo(48.0, 2.0), 1.0, 0.0, 0.0, false, null, null, null, null, null, emptyMap())
        assertEquals("ouvert à votre passage", base.copy(ouvert = true).passage)
        assertEquals("peut-être fermé", base.copy(ouvert = false).passage)
        assertEquals("ouvre à 07:00", base.copy(ouvert = false, ouvreA = "07:00").passage)
        assertEquals("", base.passage)
    }
}
