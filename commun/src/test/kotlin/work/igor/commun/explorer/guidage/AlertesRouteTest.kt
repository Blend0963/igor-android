package work.igor.commun.explorer.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.double
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Troncon

class AlertesRouteTest {
    @Test fun `une route traverse une boite, meme sans point dedans`() {
        val b = listOf(listOf(2.0, 48.0, 2.1, 48.1))
        fun l(vararg p: Pair<Double, Double>) = p.map { (lon, lat) -> PointGeo(lat, lon) }
        assertTrue(AlertesRoute.traverse(l(1.9 to 48.05, 2.2 to 48.05), b))
        assertTrue(AlertesRoute.traverse(l(1.9 to 47.9, 2.2 to 48.2), b))
        assertFalse(AlertesRoute.traverse(l(1.9 to 48.15, 2.2 to 48.15), b))
        assertFalse(AlertesRoute.traverse(l(1.9 to 48.05, 1.95 to 48.2, 2.2 to 48.2), b))
        assertFalse(AlertesRoute.traverse(l(2.05 to 48.05), emptyList()))
    }

    /** Plein nord, un point tous les 100 m environ. */
    private fun route(km: Int, lon: Double = 2.0, duree: Double = km * 36.0, bouchons: List<Troncon> = emptyList()) =
        Parcours(Itineraire((0..km * 10).map { PointGeo(48.0 + it * 100 / 111_195.0, lon) }, km * 1000.0, duree, 0.0, null, "car", null, emptyList(), bouchons))
    private fun json(s: String) = Json.parseToJsonElement(s).jsonObject
    private fun alerte(id: String = "a1", sorte: String = "accident", m: Int = 1800, retard: Int = 840, lat: Double = 48.0 + 11_800 / 111_195.0) =
        """{"id":"$id","sorte":"$sorte","texte":"Accident","detail":"voie de droite fermée","m":$m,"long":900,"retard_s":$retard,"lat":$lat,"lon":2.0,"routes":["A1"],"signale_ms":1796480000000,"boite":[1.99,48.1,2.01,48.12]}"""

    @Test fun `la demande - la route devant seulement, 400 points au plus, en longitude puis latitude`() {
        val p = route(200)
        val c = AlertesRoute.corps(p, 10_000.0, AlertesRoute.PORTEE_ALERTES_M)!!
        val pts = c["points"]!!.jsonArray
        assertTrue(pts.size in 2..400)
        fun lat(i: Int) = (pts[i] as JsonArray)[1].jsonPrimitive.double
        assertEquals(48.0 + 9_500 / 111_195.0, lat(0), 1e-3)
        assertEquals(48.0 + 65_000 / 111_195.0, lat(pts.size - 1), 1e-3)
        assertEquals(2.0, c["position"]!!.jsonArray[0].jsonPrimitive.double, 1e-9)
        assertNull(AlertesRoute.corps(p, p.total - 100, AlertesRoute.PORTEE_ALERTES_M))
    }

    @Test fun `les alertes se recalent sur la trace, ce qui est mal forme est laisse`() {
        val p = route(50)
        val l = AlertesRoute.alertes(json("""{"ok":true,"alertes":[${alerte()},${alerte(id = "A B")},${alerte(id = "b", sorte = "rain")},{"id":"c"},3]}"""), p, 10_000.0)!!
        assertEquals(listOf("a1"), l.map { it.id })
        assertEquals(11_800.0, l[0].a, 30.0)
        assertEquals("voie de droite fermée", l[0].detail)
        assertNull(AlertesRoute.alertes(json("""{"ok":false}"""), p, 0.0))
        assertNull(AlertesRoute.alertes(json("""{"ok":true}"""), p, 0.0))
    }

    @Test fun `les aires et leurs commerces`() {
        val l = AlertesRoute.aires(json("""{"ok":true,"aires":[{"nom":"Aire des Tilleuls","lat":${48.0 + 22_000 / 111_195.0},"lon":2.003,"m":12000,"services":true,"restos":2,"cafe":"h24","toilettes":true,"gazole":1.789},{"nom":"X"}]}"""), route(50), 10_000.0)!!
        assertEquals(AireRoute("Aire des Tilleuls", l[0].position, l[0].a, 2, "h24", true, 1.789), l.single())
        assertEquals(22_000.0, l[0].a, 30.0)
    }

    private fun a(sorte: String, a: Double, retard: Int = 840) = AlerteRoute("x", sorte, "Accident", null, a, 500, retard, PointGeo(48.1, 2.0), null, listOf(1.9, 48.0, 2.1, 48.2))

    @Test fun `la voix - une fois, une minute avant, jamais pour des travaux`() {
        val l = listOf(a("accident", 5_000.0))
        assertNull(AlertesRoute.aDire(l, 2_900.0, 36.0, emptySet()))
        assertEquals("x", AlertesRoute.aDire(l, 3_100.0, 36.0, emptySet())?.id)
        assertNull(AlertesRoute.aDire(l, 3_100.0, 36.0, setOf("x")))
        assertNull(AlertesRoute.aDire(l, 3_100.0, 5.0, emptySet()))
        assertNull(AlertesRoute.aDire(l, 5_100.0, 36.0, emptySet()))
        for (muette in listOf("travaux", "voie")) assertNull(AlertesRoute.aDire(listOf(a(muette, 5_000.0)), 4_000.0, 36.0, emptySet()))
        assertEquals("Accident dans 1,8 kilomètres.", AlertesRoute.phrase(l[0], 3_200.0))
    }

    @Test fun `le detour - assez de retard, assez loin, jamais une route fermee`() {
        assertTrue(AlertesRoute.contournable(a("accident", 5_000.0), 1_000.0))
        assertFalse(AlertesRoute.contournable(a("accident", 5_000.0, retard = 240), 1_000.0))
        assertFalse(AlertesRoute.contournable(a("accident", 5_000.0), 4_000.0))
        assertFalse(AlertesRoute.contournable(a("ferme", 5_000.0), 1_000.0))
    }

    @Test fun `l'autre route - +5 min contre +14, que le calculateur compte deja le bouchon ou pas`() {
        val x = a("accident", 11_800.0)
        val sans = route(50, duree = 1_800.0)
        assertEquals(5, AlertesRoute.autreMin(sans, 0.0, x, 1_800.0 + 300))
        // Le même trajet, le bouchon de 14 min compté dans la durée : la même autre route reste à +5 min.
        val avec = route(50, duree = 1_800.0 + 840, bouchons = listOf(Troncon(100, 118, 2, 840, "")))
        assertEquals(5, AlertesRoute.autreMin(avec, 0.0, x, 1_800.0 + 300))
        assertNull(AlertesRoute.autreMin(sans, 0.0, x, 1_800.0 + 800))
        assertEquals(0, AlertesRoute.autreMin(sans, 0.0, x, 1_700.0))
        assertTrue(AlertesRoute.evite(route(50, lon = 2.05), x)); assertFalse(AlertesRoute.evite(sans, x))
    }
}
