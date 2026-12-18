package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les réponses d'igor-geo, telles que ses parties les écrivent (geo/igor_geo/areas), lues par Explorer. */
class ModelesTest {
    private fun j(s: String) = Json.parseToJsonElement(s)

    @Test fun `the places of a tile are rows`() {
        val t = Lecture.lieuxTuile(j("""{"ok":true,"complete":false,"f":[["n12",2.35,48.85,"amenity","restaurant","Le Petit Zinc",2],["bad"],["n13","x",48.8,"shop","bakery","",3]]}"""))
        assertFalse(t.complet)
        assertEquals(1, t.lieux.size)
        val l = t.lieux[0]
        assertEquals("n12", l.id); assertEquals(48.85, l.position.lat, 0.0); assertEquals(2.35, l.position.lon, 0.0)
        assertEquals("amenity", l.classe); assertEquals("restaurant", l.sousClasse); assertEquals("Le Petit Zinc", l.nom); assertEquals(2, l.rang)
    }

    @Test fun `a place's sheet keeps its other keys as text`() {
        val l = Lecture.lieuInfo(j("""{"ok":true,"place":{"id":"n1","lon":2.3,"lat":48.8,"class":"amenity","subclass":"pharmacy","name":"Pharmacie","rank":2,"opening_hours":"Mo-Sa 09:00-20:00","phone":"+33 1","wheelchair":true}}"""))!!
        assertEquals("pharmacy", l.sousClasse)
        assertEquals("Mo-Sa 09:00-20:00", l.infos["opening_hours"])
        assertEquals("true", l.infos["wheelchair"])
        assertNull(Lecture.lieuInfo(j("""{"ok":false,"place":null}""")))
    }

    @Test fun `places near, with their distance`() {
        val ls = Lecture.lieuxProches(j("""{"ok":true,"places":[{"id":"n1","lon":2.3,"lat":48.8,"class":"amenity","subclass":"cafe","name":"Café","rank":3,"d":120}]}"""))
        assertEquals(120, ls[0].distanceM)
    }

    @Test fun `more about a place (Foursquare, the web)`() {
        val f = Lecture.ficheLieu(j("""{"ok":true,"fsq":{"name":"Le Petit Zinc","rating":8.8,"price":"€€","hours":"12:00-23:00","open_now":true,"tel":"01","website":"https://x"},"web":{"answer":"Burgers maison.","results":[{"title":"T","url":"https://y","text":"z"}]},"keys":{"foursquare":true,"tavily":false}}"""))
        assertEquals(8.8, f.note!!, 0.0); assertEquals("€€", f.prix); assertEquals(true, f.ouvert); assertEquals("12:00-23:00", f.horaires)
        assertEquals("Burgers maison.", f.resume); assertEquals("https://y", f.sources[0].url)
        assertTrue(f.cleFoursquare); assertFalse(f.cleTavily)
        val vide = Lecture.ficheLieu(j("""{"ok":true,"fsq":null,"web":null,"keys":{}}"""))
        assertNull(vide.note); assertTrue(vide.sources.isEmpty())
    }

    @Test fun `routes, chosen first, with their steps`() {
        val r = Lecture.itineraires(j("""{"enabled":true,"ok":true,"source":"here","routes":[
            {"coords":[[2.30,48.80],[2.31,48.81]],"distance":21700,"duration":2280,"delay":360,"toll_eur":2.9,"mode":"car",
             "steps":[{"at":0,"loc":[2.30,48.80],"maneuver":"TURN_RIGHT","text":"Tournez à droite","road":"Rue de Paris","refs":["D14"],"exit":"","to":"Pontoise"}],
             "jams":[{"start":0,"end":1,"level":2,"delay":360,"kind":"jam"}],
             "legs":[{"distance":1000,"duration":600},{"distance":"x","duration":1},{"distance":20700,"duration":1680}]},
            {"coords":[[2.30,48.80],[2.32,48.82]],"distance":19900,"duration":2640,"delay":0}]}"""))
        assertTrue(r.actif); assertTrue(r.ok); assertNull(r.erreur)
        assertEquals(2, r.routes.size)
        val a = r.routes[0]
        assertEquals(48.81, a.trace[1].lat, 0.0); assertEquals(21700.0, a.distanceM, 0.0); assertEquals(2280.0, a.dureeS, 0.0); assertEquals(360.0, a.retardS, 0.0)
        assertEquals(2.9, a.peageEur!!, 0.0); assertEquals("TURN_RIGHT", a.etapes[0].manoeuvre); assertEquals("Pontoise", a.etapes[0].direction)
        assertEquals(1, a.bouchons.size)
        assertEquals(listOf(TronconEtape(1000.0, 600.0), TronconEtape(20700.0, 1680.0)), a.troncons)
        assertTrue(r.routes[1].troncons.isEmpty())
        val off = Lecture.itineraires(j("""{"enabled":true,"ok":false,"error":"pas d'itinéraire"}"""))
        assertFalse(off.ok); assertEquals("pas d'itinéraire", off.erreur)
        assertFalse(Lecture.itineraires(j("""{"enabled":false}""")).actif)
    }

    @Test fun `departures of a stop`() {
        val d = Lecture.departs(j("""{"ok":true,"enabled":true,"stop":{"id":"stop_area:X","name":"La Défense"},"source":"prim","departures":[
            {"mode":"rer","line":"A","color":"#E2231A","text_color":"#FFFFFF","direction":"Cergy-le-Haut","time":"17:45","min":3,"realtime":true,"delay":0,"headsign":""}],
            "disruptions":["Travaux"]}"""))
        assertTrue(d.actif); assertEquals("La Défense", d.arret!!.nom)
        assertEquals("A", d.departs[0].ligne); assertEquals(3, d.departs[0].minutes); assertTrue(d.departs[0].tempsReel); assertEquals("#E2231A", d.departs[0].couleur)
        assertEquals(listOf("Travaux"), d.perturbations)
        assertFalse(Lecture.departs(j("""{"ok":true,"enabled":false}""")).actif)
    }

    @Test fun `transit lines and stations of a tile`() {
        val t = Lecture.lignesTransport(j("""{"ok":true,"pending":true,"data":{"v":3,"lines":[
            {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[2.2,48.8],[2.3,48.9]]]},"properties":{"id":"r1","mode":"rer","ref":"A","colour":"#E2231A","name":"RER A","net":"RATP"}}],
            "stations":[{"type":"Feature","geometry":{"type":"Point","coordinates":[2.24,48.89]},"properties":{"mode":"rer","colour":"#E2231A","badge":"A","refs":"A · 1","lines":"[[\"rer\",\"A\",\"#E2231A\"],[\"subway\",\"1\",\"#FFCD00\"]]"}}]}}"""))
        assertTrue(t.enAttente)
        assertEquals("#E2231A", t.lignes[0].couleur); assertEquals(48.9, t.lignes[0].traces[0][1].lat, 0.0)
        assertEquals("A", t.stations[0].badge); assertEquals(2, t.stations[0].lignes.size); assertEquals("1", t.stations[0].lignes[1].ref)
        assertTrue(Lecture.lignesTransport(j("""{"ok":true,"pending":true,"data":null}""")).lignes.isEmpty())
    }

    @Test fun `trails of a tile, their sheet and a profile`() {
        val t = Lecture.sentiers(j("""{"ok":true,"geojson":{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[2.1,48.7],[2.2,48.71]]]},"properties":{"id":"r9","name":"GR 1","ref":"GR 1","net":"nwn","colour":""}}]}}"""))
        assertEquals("GR 1", t.sentiers[0].nom); assertEquals("nwn", t.sentiers[0].reseau)
        assertTrue(Lecture.sentiers(j("""{"ok":true,"geojson":null,"outside":true}""")).horsFrance)
        val i = Lecture.sentierInfo(j("""{"ok":true,"trail":{"id":"r9","km_seen":12.5,"network_label":"GR · grande randonnée","name":"GR 1","distance":"600"}}"""))!!
        assertEquals(12.5, i.kmVus!!, 0.0); assertEquals("GR · grande randonnée", i.reseau); assertEquals("600", i.infos["distance"])
        val p = Lecture.profil(j("""{"ok":true,"z":[100,120.5,90],"up":20.5,"down":30.5}"""))!!
        assertEquals(3, p.altitudes.size); assertEquals(20.5, p.montee, 0.0)
        assertNull(Lecture.profil(j("""{"ok":false,"error":"IGN injoignable"}""")))
    }

    @Test fun `trips, a list then one with its line`() {
        val l = Lecture.trajets(j("""{"trips":[{"key":"0123456789abcdef0123","source":"autoradio","started_at":1000,"ended_at":2000,"distance_m":12400,"duration_s":1080,"start":[2.3,48.8],"end":[2.4,48.9],"obd":{"fuel_l":1.1}}]}"""))
        assertEquals("autoradio", l[0].source); assertEquals(48.9, l[0].arrivee!!.lat, 0.0); assertEquals("1.1", l[0].obd["fuel_l"])
        val d = Lecture.trajet(j("""{"key":"0123456789abcdef0123","source":"telephone","started_at":1000,"ended_at":2000,"distance_m":1,"duration_s":2,"start":[2.3,48.8],"end":[2.4,48.9],"obd":null,
            "geometry":{"type":"LineString","coordinates":[[2.3,48.8],[2.4,48.9]]},"times":[1000,2000],"speeds":[null,12.5]}"""))!!
        assertEquals(2, d.trace.size); assertEquals(listOf(null, 12.5), d.vitesses); assertEquals(listOf(1000L, 2000L), d.instants)
    }

    @Test fun `the parked car and the destination`() {
        val v = Lecture.voitureGaree(j("""{"ok":true,"tracker":"autoradio","lat":48.8,"lon":2.3,"since":"2026-12-03T10:00:00+00:00","age_s":600,"moving":false,"accuracy":null}"""))!!
        assertEquals(600L, v.ageS); assertFalse(v.roule)
        assertNull(Lecture.voitureGaree(j("""{"ok":false,"tracker":null}""")))
        val d = Lecture.destination(j("""{"destination":"48.9,2.1,Pontoise","parsed":{"lat":48.9,"lon":2.1,"name":"Pontoise","via":[{"lat":48.85,"lon":2.2,"name":"étape"}],"avoid":["tollRoads"]},"turn":"","voice":"on","at":1}"""))!!
        assertEquals("Pontoise", d.nom); assertEquals(1, d.etapes.size); assertEquals(listOf("tollRoads"), d.eviter)
        assertNull(Lecture.destination(j("""{"destination":"","parsed":null}""")))
    }

    @Test fun `memories in a box`() {
        val s = Lecture.souvenirs(j("""{"ok":true,"enabled":true,"photos":[{"id":12,"lat":48.8,"lon":2.3,"taken":1700000000,"name":"IMG_1.jpg"}],"total":10,"placed":4,"to_read":2}"""))
        assertTrue(s.actif); assertEquals(12L, s.photos[0].id); assertEquals(4, s.places); assertEquals(2, s.aLire)
        assertFalse(Lecture.souvenirs(j("""{"ok":true,"enabled":false,"photos":[]}""")).actif)
    }

    @Test fun `the state of the services`() {
        val e = Lecture.etatServices(j("""{"ok":true,"keys":{"mapbox":true,"tomtom":false},"now":1,"services":{"foursquare":{"ok":false,"detail":"HTTP 401","at":1,"calls":3,"fails":1}},"here":{},"spare":{},"offline":{}}"""))
        assertEquals(true, e.cles["mapbox"]); assertEquals(false, e.cles["tomtom"])
        assertFalse(e.services["foursquare"]!!.ok); assertEquals("HTTP 401", e.services["foursquare"]!!.detail); assertEquals(1, e.services["foursquare"]!!.echecs)
    }

    @Test fun `nonsense reads as empty, never as a crash`() {
        for (s in listOf("null", "[]", "12", "\"x\"", "{}")) {
            val e = j(s)
            Lecture.lieuxTuile(e); Lecture.lieuInfo(e); Lecture.lieuxProches(e); Lecture.ficheLieu(e); Lecture.itineraires(e); Lecture.departs(e)
            Lecture.lignesTransport(e); Lecture.sentiers(e); Lecture.sentierInfo(e); Lecture.profil(e); Lecture.trajets(e); Lecture.trajet(e)
            Lecture.voitureGaree(e); Lecture.destination(e); Lecture.souvenirs(e); Lecture.etatServices(e)
        }
    }
}
