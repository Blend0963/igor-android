package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SouvenirsTrajetsTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(j: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()

    // --- les souvenirs ---
    private fun photo(id: Long, lat: Double, lon: Double, prise: Long = 1_764_000_000L + id * 60) = Souvenir(id, PointGeo(lat, lon), prise, "IMG_$id.jpg")

    @Test fun `photos grouped from afar, alone up close`() {
        val p = listOf(photo(1, 45.0, 6.0), photo(2, 45.0001, 6.0001), photo(3, 45.0002, 6.0), photo(4, 45.2, 6.3))
        val loin = Photos.grappes(p, 11.0)
        assertEquals(2, loin.size)
        assertEquals(3, loin.maxOf { it.photos.size })
        assertEquals(4, Photos.grappes(p, 18.0).size)
        val g = loin.first { it.photos.size == 3 }
        assertTrue(g.position.lat in 45.0..45.0002)
    }

    @Test fun `the viewer swipes through the photos taken around, oldest first`() {
        val p = listOf(photo(3, 45.0, 6.0), photo(1, 45.0005, 6.0), photo(2, 45.0, 6.0005), photo(9, 45.1, 6.0))
        assertEquals(listOf(1L, 2L, 3L), Photos.voisines(p[0], p).map { it.id })
    }

    @Test fun `a photo's date and place in the viewer, in French`() {
        val prise = ms(3, 18, 42) / 1000
        assertEquals("jeudi 3 décembre 2026", Photos.date(prise, zone))
        assertEquals("18:42 · 2 / 5 ici", Photos.detail(photo(1, 45.0, 6.0, prise), 1, 5, zone))
        assertEquals("18:42 · IMG_1.jpg", Photos.detail(photo(1, 45.0, 6.0, prise), 0, 1, zone))
        assertEquals("Souvenir 3 déc. 2026", Photos.nomDestination(prise, zone))
    }

    @Test fun `without Nextcloud, say so, else how many photos are placed`() {
        assertEquals("Souvenirs : réglez Nextcloud dans les options d'Igor.", Photos.message(Souvenirs(false, emptyList(), 0, 0, 0)))
        assertEquals("Souvenirs : 120 photos placées sur 300 · 40 encore à lire", Photos.message(Souvenirs(true, emptyList(), 300, 120, 40)))
        assertEquals("Souvenirs : Igor cherche vos photos dans Nextcloud…", Photos.message(Souvenirs(true, emptyList(), 0, 0, 0)))
    }

    // --- mes trajets ---
    private fun trajet(cle: String, debut: Long, km: Double, min: Int, source: String = "telephone", obd: Map<String, String> = emptyMap()) =
        Trajet(cle, source, debut, debut + min * 60_000L, km * 1000, min * 60.0, PointGeo(45.0, 6.0), PointGeo(45.1, 6.1), obd)

    @Test fun `trips by day, newest first, today and yesterday by name`() {
        val maintenant = ms(3, 20, 0)
        val l = listOf(trajet("a", ms(2, 18, 2), 4.2, 11), trajet("b", ms(3, 8, 51), 13.1, 24, "autoradio"), trajet("c", ms(3, 17, 24), 12.4, 18), trajet("d", ms(1, 10, 15), 21.7, 29))
        val j = Carnet.jours(l, maintenant, zone)
        assertEquals(listOf("Aujourd'hui", "Hier", "Mardi 1 décembre"), j.map { it.first })
        assertEquals(listOf("c", "b"), j[0].second.map { it.cle })
    }

    @Test fun `a trip's line says the time, distance, length, and the car's figures`() {
        val t = trajet("b", ms(3, 8, 51), 13.1, 24, "autoradio", mapOf("fuel_l" to "1.1", "cout" to "2.9"))
        assertEquals("08:51 · 13,1 km · 24 min · 1,1 L · 2,90 €", Carnet.sousTitre(t, zone))
        assertEquals("08:51 → 09:15", Carnet.titre(t, zone))
        assertEquals("autoradio", Carnet.source(t.source)); assertEquals("téléphone", Carnet.source("telephone"))
    }

    @Test fun `the week's summary`() {
        val maintenant = ms(3, 20, 0) // jeudi (la semaine commence lundi 30 novembre)
        val l = listOf(trajet("a", ms(1, 8, 0), 100.0, 60), trajet("b", ms(3, 8, 0), 84.0, 50), trajet("z", ms(1, 0, 0) - 2 * 86_400_000L, 50.0, 30))
        assertEquals("cette semaine · 2 trajets · 184 km", Carnet.semaine(l, maintenant, zone))
        assertEquals("cette semaine · aucun trajet", Carnet.semaine(emptyList(), maintenant, zone))
    }

    @Test fun `the mini trace fits its box, north up, proportions kept`() {
        val m = Carnet.mini(listOf(PointGeo(45.0, 6.0), PointGeo(45.01, 6.0), PointGeo(45.01, 6.02)))
        assertEquals(3, m.size)
        m.forEach { (x, y) -> assertTrue(x in 0f..1f && y in 0f..1f) }
        assertTrue(m[1].second < m[0].second) // plus au nord : plus haut
        assertEquals(emptyList<Pair<Float, Float>>(), Carnet.mini(listOf(PointGeo(45.0, 6.0))))
    }

    @Test fun `a trip's detail read from igor-geo`() {
        val t = Lecture.trajet(Json.parseToJsonElement("""{"key":"0123456789abcdef0123","source":"telephone","started_at":1,"ended_at":2,"distance_m":10,"duration_s":1,
            "start":[6.0,45.0],"end":[6.1,45.1],"geometry":{"type":"LineString","coordinates":[[6.0,45.0],[6.1,45.1]]}}"""))!!
        assertEquals(2, t.trace.size)
    }
}
