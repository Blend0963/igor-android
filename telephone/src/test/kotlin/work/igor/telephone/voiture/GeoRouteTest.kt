package work.igor.telephone.voiture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.ReponseGeo

/** Les réponses d'igor-geo lues pour l'autoradio : Chercher, Stations, la vignette, Igor. Données inventées. */
class GeoRouteTest {
    private fun j(s: String) = Json.parseToJsonElement(s) as JsonObject
    private val ici = PointGeo(48.85, 2.35)

    @Test fun `car_search donne des lieux, un refus donne une phrase`() {
        val ok = GeoRoute.lieux(j("""{"ok":true,"results":[{"name":"Gare","address":"Place de la Gare","lat":48.86,"lon":2.36}]}"""), ici)
        val l = (ok as ReponseGeo.Ok).valeur
        assertEquals("Gare", l.single().nom)
        assertTrue((l.single().distanceM ?: 0) > 1000)
        val refus = GeoRoute.lieux(j("""{"ok":false,"error":"no_key"}"""), ici)
        assertTrue(refus is ReponseGeo.Refus && refus.phrase.isNotBlank())
    }

    private val PRIX = """{"ok":true,"stations":[
        {"id":"1","lat":48.851,"lon":2.351,"brand":"Station du Pont","address":"1 rue du Pont","city":"Ville","prices":{"gazole":1.689,"e10":1.779},"rupture":{"e85":"temporaire"}},
        {"id":"2","lat":48.9,"lon":2.4,"brand":"Relais des Champs","prices":{"gazole":1.712}}]}"""

    @Test fun `car_fuel donne les stations, leur prix du carburant choisi et leurs ruptures`() {
        val r = GeoRoute.stations(null, j(PRIX), ici, Carburant.Gazole)
        val s = (r as ReponseGeo.Ok).valeur.stations
        assertEquals(2, s.size)
        assertEquals(1.689, s.first { it.nom == "Station du Pont" }.prix!!, 1e-9)
        val e85 = (GeoRoute.stations(null, j(PRIX), ici, Carburant.E85) as ReponseGeo.Ok).valeur.stations.first { it.nom == "Station du Pont" }
        assertTrue(e85.rupture)
        assertTrue(GeoRoute.stations(null, null, ici, Carburant.Gazole) is ReponseGeo.Refus)
    }

    @Test fun `la vignette et Igor lisent les memes prix`() {
        val v = GeoRoute.prixVignette(j(PRIX))!!
        assertEquals(setOf("e85"), v.first().ruptures)
        val igor = GeoRoute.stationsIgor(j(PRIX), ici, Carburant.Gazole)
        assertEquals(2, igor.size)
        assertTrue(igor.all { it.carburant == "gazole" && it.prixEur > 1 })
    }
}
