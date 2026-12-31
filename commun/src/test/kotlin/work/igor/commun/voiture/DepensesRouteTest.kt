package work.igor.commun.voiture

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.PointGeo

/** Croquis 244, C et D ; données inventées. */
class DepensesRouteTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(y: Int, m: Int, j: Int, h: Int) = ZonedDateTime.of(y, m, j, h, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val t = a(2027, 1, 2, 0)
    private val trajet = TrajetVu("1", a(2026, 12, 31, 8), a(2026, 12, 31, 8) + 134 * 60_000, 212.0, "Belle-Rive", "Val-Songe", 18.7, true, 7.8, 13.15, null, true)
    private val trace = listOf(PointGeo(45.0, 2.0), PointGeo(46.0, 2.5))

    @Test fun `cinq mois, par dessus l annee, un mois vide vaut zero`() {
        val l = DepensesRoute.derniers(listOf(MoisDepenses("2026-12", 1.0, 2.0), MoisDepenses("2025-01", 9.0, 9.0)), t, zone)
        assertEquals(listOf("2026-09", "2026-10", "2026-11", "2026-12", "2027-01"), l.map { it.mois })
        assertEquals(listOf(0.0, 0.0, 0.0, 3.0, 0.0), l.map { it.total })
        assertEquals("Décembre", DepensesRoute.moisLong("2026-12")); assertEquals("déc.", DepensesRoute.moisCourt("2026-12"))
    }

    @Test fun `les jours et les noms`() {
        assertEquals("Aujourd'hui", DepensesRoute.jour(a(2027, 1, 2, 9), t, zone)); assertEquals("Hier", DepensesRoute.jour(a(2027, 1, 1, 0), t, zone))
        assertEquals("28 déc. 2026", DepensesRoute.jour(a(2026, 12, 28, 9), t, zone))
        assertEquals("Belle-Rive → Val-Songe", DepensesRoute.titre(trajet)); assertEquals("Autour de Val-Songe", DepensesRoute.titre(trajet.copy(depart = "Val-Songe")))
        assertEquals("Trajet", DepensesRoute.titre(trajet.copy(depart = null, arrivee = null)))
        assertEquals("sans péage", DepensesRoute.peages(trajet.copy(peagesEur = 0.0))); assertEquals("péages 18,70 €", DepensesRoute.peages(trajet))
    }

    private var demande: String? = null
    private fun geo(rep: String) = object : Geo {
        override val base = ""
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement = error("")
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = error("")
        override suspend fun appel(service: String, donnees: kotlinx.serialization.json.JsonObject): kotlinx.serialization.json.JsonObject { demande = "$service $donnees"; return Json.parseToJsonElement(rep) as kotlinx.serialization.json.JsonObject }
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }
    private fun route(m: Int, s: Int) = """{"enabled":true,"ok":true,"routes":[{"coords":[[2.0,45.0],[2.5,46.0]],"distance":$m,"duration":$s}]}"""

    @Test fun `le meme trajet sans peage`() = runBlocking {
        val s = DepensesRoute.sansPeage(geo(route(233_200, 10_260)), trajet, trace)!!
        assertEquals(14.465, s.eur, 0.006); assertEquals("2 h 51 · 37 min de plus", DepensesRoute.duree(s, trajet)); assertEquals("17,38 € de moins", DepensesRoute.ecart(s.copy(eur = 14.47), trajet))
        assertTrue(demande!!, "\"tollRoads\"" in demande!! && "[45.0,2.0]" in demande!!)
        // Une boucle, un trajet sans péage ou sans prix de carburant : rien.
        assertNull(DepensesRoute.sansPeage(geo(route(20_000, 900)), trajet, trace)); assertNull(DepensesRoute.sansPeage(geo(route(212_000, 900)), trajet.copy(peagesEur = null), trace))
        assertNull(DepensesRoute.sansPeage(geo("{}"), trajet, trace)); assertNull(DepensesRoute.sansPeage(geo(route(212_000, 900)), trajet.copy(carburantEur = null), trace))
    }
}
