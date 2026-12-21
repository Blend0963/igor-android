package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.LectureGuidage

/** Les réponses du service route d'igor-geo, telles qu'il les a rendues (rejouées en local, TomTom simulé). */
class ItinerairesIgorGeoTest {
    private fun json(t: String) = Json.parseToJsonElement(t).jsonObject

    // Rendu par igor-geo (geo/igor_geo/areas/routes.py) au corps exact de l'application, en voiture.
    private val voiture = """{"enabled": true, "ok": true, "route": {"coords": [[2.26, 48.99], [2.27, 48.995], [2.28, 49.0]], "jams": [], "limits": [], "lanes": [], "tolls": [], "tunnels": [], "ferries": [], "motorways": [], "lez": [], "distance": 12000.0, "duration": 900.0, "delay": 120.0, "steps": [{"at": 500.0, "loc": [2.27, 48.995], "maneuver": "TURN_RIGHT", "text": "Tournez à droite", "road": "", "refs": [], "exit": "", "to": "", "angle": null, "junction": ""}], "mode": "car"}, "routes": [{"coords": [[2.26, 48.99], [2.27, 48.995], [2.28, 49.0]], "jams": [], "limits": [], "lanes": [], "tolls": [], "tunnels": [], "ferries": [], "motorways": [], "lez": [], "distance": 12000.0, "duration": 900.0, "delay": 120.0, "steps": [{"at": 500.0, "loc": [2.27, 48.995], "maneuver": "TURN_RIGHT", "text": "Tournez à droite", "road": "", "refs": [], "exit": "", "to": "", "angle": null, "junction": ""}], "mode": "car"}]}"""

    @Test fun `igor-geo's real answer is read - the route, its length, its turn`() {
        val i = Lecture.itineraires(json(voiture))
        assertTrue(i.ok)
        val r = i.routes.single()
        assertEquals(3, r.trace.size)
        assertEquals(PointGeo(48.99, 2.26), r.trace.first())
        assertEquals(12000.0, r.distanceM, 0.0); assertEquals(900.0, r.dureeS, 0.0); assertEquals(120.0, r.retardS, 0.0)
        assertEquals("car", r.mode)
        assertEquals("TURN_RIGHT", r.etapes.single().manoeuvre)
        assertNull(r.etapes.single().angle)
        assertNull(LectureGuidage.raisonItineraire(json(voiture)))
    }

    @Test fun `les gares de peage de HERE (croquis 147) - bornees et nettoyees`() {
        val brut = voiture.replace(""""mode": "car"}]}""", """"mode": "car", "toll_gares": [{"eur": 8.4, "lat": 48.995, "lon": 2.27, "nom": "Gare de Fleury"}, {"eur": -1, "lat": 1, "lon": 1, "nom": "x"}, {"eur": 3.1, "lat": 95, "lon": 1, "nom": "y"}, {"eur": 2.5, "lat": 49.0, "lon": 2.28}]}]}""")
        val g = Lecture.itineraires(json(brut)).routes.single().garesPeage
        assertEquals(listOf(GarePeage(8.4, PointGeo(48.995, 2.27), "Gare de Fleury"), GarePeage(2.5, PointGeo(49.0, 2.28), "")), g)
        assertTrue(Lecture.itineraires(json(voiture)).routes.single().garesPeage.isEmpty())
    }

    @Test fun `why there is no route - igor-geo's own word, else no key at all`() {
        // Ce qu'igor-geo répond sans aucune clé (essayé en local) : rien d'autre que {"enabled": false}.
        assertEquals(LectureGuidage.SANS_CLE, LectureGuidage.raisonItineraire(json("""{"enabled": false}""")))
        // Clés présentes mais réseau fermé (essayé en local) : son mot.
        assertEquals("TomTom injoignable", LectureGuidage.raisonItineraire(json("""{"enabled": true, "ok": false, "error": "TomTom injoignable"}""")))
        assertEquals("transports en commun : clé HERE absente (options d'Igor)",
            LectureGuidage.raisonItineraire(json("""{"enabled": false, "ok": false, "error": "transports en commun : clé HERE absente (options d'Igor)"}""")))
        assertEquals("clé TomTom refusée", LectureGuidage.raisonItineraire(json("""{"enabled":true,"ok":false,"error":"clé TomTom refusée"}""")))
        // Une réponse vide ou bizarre : rien à dire de plus (l'écran garde son « Pas d'itinéraire »).
        assertNull(LectureGuidage.raisonItineraire(JsonObject(emptyMap())))
        assertNull(LectureGuidage.raisonItineraire(json("""{"enabled": true, "ok": false}""")))
        assertNotNull(LectureGuidage.SANS_CLE.takeIf { it.contains("TomTom") && it.contains("HERE") && it.contains("Mapbox") })
    }

    @Test fun `my trips as igor-geo gives them (list and detail, read locally)`() {
        val liste = Lecture.trajets(json("""{"trips": [{"key": "801d37a632fa292d4efe", "source": "telephone", "started_at": 1764700000000, "ended_at": 1764700600000, "distance_m": 2662.0, "duration_s": 600.0, "start": [2.35, 48.85], "end": [2.37, 48.87], "obd": null}]}"""))
        val t = liste.single()
        assertEquals("801d37a632fa292d4efe", t.cle); assertEquals("telephone", t.source)
        assertEquals(1764700000000, t.debut); assertEquals(2662.0, t.distanceM, 0.0)
        assertEquals(PointGeo(48.85, 2.35), t.depart); assertEquals(PointGeo(48.87, 2.37), t.arrivee)
        val d = Lecture.trajet(json("""{"key": "801d37a632fa292d4efe", "source": "telephone", "started_at": 1764700000000, "ended_at": 1764700600000, "distance_m": 2662.0, "duration_s": 600.0, "start": [2.35, 48.85], "end": [2.37, 48.87], "obd": null, "geometry": {"type": "LineString", "coordinates": [[2.35, 48.85], [2.36, 48.86], [2.37, 48.87]]}, "times": [1764700000000, 1764700300000, 1764700600000], "speeds": [12.3, null, 0.0]}"""))!!
        assertEquals(3, d.trace.size); assertEquals(listOf(12.3, null, 0.0), d.vitesses)
    }
}
