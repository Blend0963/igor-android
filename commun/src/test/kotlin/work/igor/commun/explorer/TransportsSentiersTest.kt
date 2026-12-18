package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TransportsSentiersTest {
    private val paris = PointGeo(48.8566, 2.3522)

    // --- les carreaux (z/x/y) d'une vue ---
    @Test fun `the squares of a view, at the zoom igor-geo asks`() {
        val v = Carreaux.vue(paris, 13.0, 400, 800)
        val k = Carreaux.cles(v, 11, 12)
        assertTrue(k.isNotEmpty())
        assertTrue(k.all { it.startsWith("11/") })
        // Paris, zoom 11 : x = 1037, y = 704.
        assertTrue("11/1037/704" in k)
    }

    @Test fun `too many squares (a view from afar) ask nothing`() {
        val v = Carreaux.vue(paris, 6.0, 1000, 1000)
        assertEquals(emptyList<String>(), Carreaux.cles(v, 11, 12))
        assertTrue(Carreaux.cles(Carreaux.vue(paris, 12.0, 400, 800), 10, 9).size <= 9)
    }

    @Test fun `a view's bounds hold its centre, wider at a lower zoom`() {
        val a = Carreaux.vue(paris, 15.0, 400, 800)
        val b = Carreaux.vue(paris, 12.0, 400, 800)
        assertTrue(a.ouest < paris.lon && a.est > paris.lon && a.sud < paris.lat && a.nord > paris.lat)
        assertTrue(b.est - b.ouest > a.est - a.ouest)
        assertTrue(a.contient(paris))
    }

    // --- les gares ---
    private fun dep(ligne: String, dir: String, min: Int, mode: String = "RER", couleur: String = "#E2231A", heure: String = "17:45") =
        Depart(mode, ligne, couleur, "#FFFFFF", dir, heure, min, true, 0, "")

    @Test fun `departures grouped by line and direction, the next two times`() {
        val d = listOf(dep("A", "Cergy-le-Haut", 3), dep("A", "Boissy-Saint-Léger", 6), dep("1", "Château de Vincennes", 2, "Métro", "#FFCD00"),
            dep("A", "Cergy-le-Haut", 12), dep("A", "Cergy-le-Haut", 20), dep("A", "Boissy-Saint-Léger", 15), dep("1", "Château de Vincennes", 5, "Métro", "#FFCD00"),
            dep("T2", "Pont de Bezons", 8, "Tram", "#00A88F"))
        val r = Gares.rangees(d)
        assertEquals(listOf("Cergy-le-Haut", "Boissy-Saint-Léger", "Château de Vincennes", "Pont de Bezons"), r.map { it.direction })
        assertEquals("3 min", r[0].premier); assertEquals("12 min", r[0].suivant)
        assertEquals("—", r[3].suivant)
        assertEquals(listOf("A", "A", "1", "T2"), r.map { it.pastille.texte })
    }

    @Test fun `every line of the stop gets its row, not only the first six`() {
        val d = (1..9).map { dep("$it", "Terminus $it", it, "Bus", "#6E491E") }
        assertEquals(9, Gares.rangees(d).size)
    }

    @Test fun `the stop's lines without a departure in two hours are listed apart, once`() {
        val d = listOf(dep("38", "Gare du Nord", 4, "Bus"), dep("38", "Porte d'Orléans", 9, "Bus"))
        val lignes = listOf(LigneArret("Bus", "38", "#6E491E", "#FFFFFF"), LigneArret("Bus", "91", "#00A0DF", "#FFFFFF"), LigneArret("Bus", "N14", "#000000", "#FFFFFF"))
        assertEquals(listOf("91", "N14"), Gares.sansPassage(d, lignes).map { it.texte })
        assertEquals(emptyList<Pastille>(), Gares.sansPassage(d, emptyList()))
    }

    @Test fun `the departures read the stop's lines`() {
        val j = Json.parseToJsonElement("""{"ok":true,"enabled":true,"stop":{"id":"SP:1","name":"Mairie"},"departures":[],
            "lines":[{"mode":"Bus","line":"91","color":"#00A0DF","text_color":"#FFFFFF"},{"mode":"Bus","line":""}]}""")
        val d = Lecture.departs(j)
        assertEquals(listOf(LigneArret("Bus", "91", "#00A0DF", "#FFFFFF")), d.lignes)
    }

    @Test fun `the stop's mode asked to igor-geo, from the touched station`() {
        assertEquals("bus", Gares.modeDemande(Station(paris, "bus", "#000000", "38", "38", emptyList())))
        assertEquals("rer", Gares.modeDemande(Station(paris, "rer", "#E2231A", "A", "A", emptyList())))
        assertNull(Gares.modeDemande(null))
    }

    @Test fun `a time is « à quai », minutes, or the hour past an hour`() {
        assertEquals("à quai", Gares.attente(0, "17:42"))
        assertEquals("7 min", Gares.attente(7, "17:49"))
        assertEquals("18:52", Gares.attente(70, "18:52"))
    }

    @Test fun `the badges keep the official colours, squares for the RER name and the tram`() {
        val s = Station(paris, "rer", "#E2231A", "A", "A 1 T2", listOf(LigneDeStation("rer", "A", "#E2231A"), LigneDeStation("subway", "1", "#FFCD00"), LigneDeStation("tram", "T2", "#00A88F")))
        val p = Gares.pastilles(s)
        assertEquals(listOf("RER", "A", "1", "T2"), p.map { it.texte })
        assertEquals(listOf(true, false, false, true), p.map { it.carree })
        assertEquals("#111111", p[2].couleurTexte) // le jaune du métro 1 : texte sombre
        assertEquals("Gare · RER A, métro 1, tram T2", Gares.sousTitre(s))
    }

    @Test fun `Igor's word on a stop says the first departure and the trouble`() {
        val d = Departs(true, true, null, Arret("s1", "La Défense"), listOf(dep("A", "Cergy-le-Haut", 3), dep("1", "Château de Vincennes", 2, "Métro")), listOf("Travaux sur la ligne 1 ce week-end."), "prim")
        assertEquals("Métro 1 dans 2 min vers Château de Vincennes. Attention : Travaux sur la ligne 1 ce week-end.", Gares.conseil(d))
        assertEquals("Pas de départ dans les deux heures.", Gares.conseil(d.copy(departs = emptyList(), perturbations = emptyList())))
        assertEquals("Départs indisponibles pour l'instant.", Gares.conseil(d.copy(ok = false)))
        assertNull(Gares.conseil(d.copy(actif = false)))
    }

    @Test fun `the ticket is offered at a train station only`() {
        val gare = Station(paris, "rer", "#E2231A", "A", "", listOf(LigneDeStation("rer", "A", "#E2231A")))
        val bus = Station(paris, "bus", "#7D8796", "73", "", listOf(LigneDeStation("bus", "73", "#7D8796")))
        assertTrue(Gares.billet(gare)); assertFalse(Gares.billet(bus))
    }

    @Test fun `lines and stations of several squares, each station once, buses shown only up close but always loaded`() {
        val tuile = Lecture.lignesTransport(Json.parseToJsonElement("""{"data":{"lines":[{"type":"Feature","geometry":{"type":"LineString","coordinates":[[2.2,48.89],[2.3,48.88]]},"properties":{"id":"r1","mode":"rer","ref":"A","colour":"#E2231A"}}],
            "stations":[{"type":"Feature","geometry":{"type":"Point","coordinates":[2.238,48.892]},"properties":{"mode":"rer","colour":"#E2231A","badge":"A","refs":"A 1"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[2.25,48.89]},"properties":{"mode":"bus","colour":"#7D8796","badge":"73","refs":""}}]}}"""))
        val loin = Gares.dessin(listOf(tuile, tuile))
        assertEquals(2, loin.lignes.size) // une par carreau (deux carreaux qui la portent)
        assertEquals(2, loin.stations.size) // chargées toutes : les correspondances voient le bus même de loin
        assertEquals(listOf("rer"), Gares.aMontrer(loin.stations, 13.0, null).map { it.mode })
        assertEquals(2, Gares.aMontrer(loin.stations, 15.5, null).size)
        // La fiche du RER touchée au zoom 13 : le bus de la tuile (à 900 m) est trop loin, un bus à 110 m est proposé,
        // quel que soit le zoom.
        val rer = loin.stations.first { it.mode == "rer" }
        val busPres = rer.copy(position = PointGeo(rer.position.lat + 0.001, rer.position.lon), mode = "bus", badge = "73", refs = "73")
        assertEquals(listOf("bus"), Gares.correspondances(rer, loin.stations + busPres).map { it.first.mode })
        assertEquals("#E2231A", loin.lignes[0].couleur)
    }

    // --- les sentiers ---
    @Test fun `a trail's network, colour and waymark in words`() {
        assertEquals("GR · grande randonnée", Sentiers.reseau("nwn"))
        assertEquals("PR · promenade et randonnée", Sentiers.reseau("lwn"))
        assertEquals("sentier balisé", Sentiers.reseau(""))
        assertEquals("#E5323B", Sentiers.couleur("nwn", ""))
        assertEquals("#F2C14E", Sentiers.couleur("lwn", ""))
        assertEquals("#3366CC", Sentiers.couleur("lwn", "#3366cc"))
        assertEquals("Rouge (barre) sur blanc", Sentiers.balisage("red:white:red_bar"))
        assertEquals("Jaune sur blanc « 12 »", Sentiers.balisage("yellow:white:yellow_bar:12:black").replace(" (barre)", ""))
    }

    @Test fun `walking time, 4 km an hour and 300 m of climb an hour more`() {
        assertEquals(3.0, Sentiers.heures(8.0, 300.0), 1e-9)
        assertEquals("3 h", Sentiers.duree(3.0))
        assertEquals("2 h 05", Sentiers.duree(2 + 5 / 60.0))
        assertEquals("45 min", Sentiers.duree(0.75))
    }

    @Test fun `leave before HH h MM to finish by daylight, else night falls`() {
        val zone = ZoneId.of("Europe/Paris")
        val ou = PointGeo(45.9, 6.1)
        val matin = ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val a = Sentiers.jourRestant(3.0, ou, matin, zone)!!
        assertTrue(a.texte, a.texte.startsWith("Partir avant 13 h "))
        assertTrue(a.texte, a.texte.contains("pour finir de jour (coucher 16 h "))
        assertTrue(a.aTemps)
        val tard = ZonedDateTime.of(2026, 12, 3, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        val b = Sentiers.jourRestant(3.0, ou, tard, zone)!!
        assertFalse(b.aTemps)
        assertTrue(b.texte, b.texte.startsWith("La nuit tombe à 16 h "))
        val nuit = ZonedDateTime.of(2026, 12, 3, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertNull(Sentiers.jourRestant(3.0, ou, nuit, zone))
    }

    @Test fun `the profile's points, every 40 m along the longest line, 100 at most`() {
        val ligne = (0..50).map { PointGeo(45.0 + it * 0.001, 6.0) } // ≈ 5,6 km
        val e = Sentiers.echantillons(listOf(ligne, ligne.take(3)))
        assertEquals(100, e.points.size)
        assertEquals(5560.0, e.longueurM, 30.0)
        assertEquals(ligne.first(), e.points.first())
        val court = Sentiers.echantillons(listOf(listOf(PointGeo(45.0, 6.0), PointGeo(45.0005, 6.0))))
        assertEquals(2, court.points.size)
        assertTrue(Sentiers.echantillons(emptyList()).points.isEmpty())
    }

    @Test fun `the profile drawn - low, high, and the climb`() {
        val d = Sentiers.courbe(listOf(100.0, 150.0, 120.0, 300.0))
        assertEquals(100.0, d.bas, 0.0); assertEquals(300.0, d.haut, 0.0)
        assertEquals(listOf(0f, 1f / 3, 2f / 3, 1f), d.x)
        assertEquals(0f, d.y.first(), 1e-6f); assertEquals(1f, d.y.last(), 1e-6f)
    }

    @Test fun `a touch near a trail finds it, not far away`() {
        val s = Sentier("r9", "Tour du lac", "GR 96", "nwn", "", listOf(listOf(PointGeo(45.0, 6.0), PointGeo(45.0, 6.01))))
        assertEquals("r9", Sentiers.touche(PointGeo(45.0001, 6.005), listOf(s), 30.0)?.id)
        assertNull(Sentiers.touche(PointGeo(45.01, 6.005), listOf(s), 30.0))
        assertEquals(40.0, Sentiers.tolerance(14.0, 45.0), 5.0) // 12 dp à 45° de latitude
    }

    @Test fun `a trail's facts in rows, for the sheet`() {
        val i = SentierInfo("r9", "nwn", 12.5, mapOf("distance" to "42", "from" to "Annecy", "to" to "Talloires", "roundtrip" to "no", "ascent" to "820",
            "descent" to "790", "osmc:symbol" to "red:white:red_bar", "operator" to "FFRandonnée", "website" to "https://www.exemple.fr/gr96/"))
        val r = Sentiers.rangees(i)
        assertEquals("42 km", r.first { it.first == "Longueur" }.second)
        assertEquals("Annecy → Talloires", r.first { it.first == "Itinéraire" }.second)
        assertEquals("+820 m / −790 m", r.first { it.first == "Dénivelé" }.second)
        assertEquals("exemple.fr/gr96", r.first { it.first == "Site" }.second)
        assertEquals("au moins 12,5 km", Sentiers.rangees(i.copy(infos = emptyMap())).first().second)
        assertEquals(42.0, Sentiers.km(i)!!, 0.0)
    }

    // --- les tracés GPX ---
    private val gpx = """<?xml version="1.0"?><gpx xmlns="http://www.topografix.com/GPX/1/1"><metadata><name>Le tour &amp; retour</name></metadata>
        <wpt lat="45.001" lon="6.001"><name>Source</name></wpt>
        <trk><trkseg>
          <trkpt lat="45.0000" lon="6.0000"><ele>500</ele></trkpt>
          <trkpt lat="45.00001" lon="6.0000"><ele>501</ele></trkpt>
          <trkpt lat="45.0010" lon="6.0000"><ele>530</ele></trkpt>
          <trkpt lat="45.0020" lon="6.0000"><ele>520</ele></trkpt>
          <trkpt lat="45.0030" lon="6.0000"><ele>560</ele></trkpt>
        </trkseg></trk></gpx>"""

    @Test fun `a GPX file read - name, line thinned to 5 m, waypoints, length and climb`() {
        val t = Gpx.lis(gpx, "rando.gpx")!!
        assertEquals("Le tour & retour", t.nom)
        assertEquals(1, t.lignes.size)
        assertEquals(4, t.lignes[0].size) // le point à 1 m du premier est laissé
        assertEquals(0.33, t.km, 0.01)
        assertEquals(70.0, t.montee, 0.5)
        assertEquals(listOf("Source"), t.reperes.map { it.second })
    }

    @Test fun `a GPX without name takes the file's, a broken one gives nothing`() {
        assertEquals("ma-rando", Gpx.lis(gpx.replace("<metadata><name>Le tour &amp; retour</name></metadata>", ""), "ma-rando.gpx")!!.nom)
        assertNull(Gpx.lis("<gpx><trk><trkseg><trkpt lat=\"x\" lon=\"6\"/></trkseg></trk></gpx>", "a.gpx"))
        assertNull(Gpx.lis("pas du tout du xml", "a.gpx"))
        assertNull(Gpx.lis("<gpx>" + "a".repeat(Gpx.TAILLE_MAX) + "</gpx>", "a.gpx"))
    }

    @Test fun `routes count too, an entity is never resolved`() {
        val r = Gpx.lis("""<!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/passwd">]><gpx><name>&x;</name><rte><rtept lat="45" lon="6"/><rtept lat="45.01" lon="6"/></rte></gpx>""", "r.gpx")!!
        assertEquals(1, r.lignes.size)
        assertFalse(r.nom.contains("root"))
    }

    @Test(timeout = 10_000) fun `a trapped GPX - unclosed tags over 6 MB - ends quickly`() {
        val taille = Gpx.TAILLE_MAX - 100
        fun remplis(motif: String) = StringBuilder("<gpx>").apply { while (length + motif.length < taille) append(motif) }.toString()
        for (piege in listOf(
            remplis("<trkseg><trkpt lat=\"45\" lon=\"6\"><ele>1"),
            remplis("<rte><rtept lat=\"45\" lon=\"6\"><name>a"),
            remplis("<trkseg>"),
            remplis("<wpt lat=\"45\" lon=\"6\">"),
            "<gpx><!DOCTYPE x [" + "<".repeat(taille - 30),
            "<gpx><trkseg><trkpt lat=\"" + "4".repeat(taille - 40),
            "<gpx><name>" + "x".repeat(taille - 20),
            "<!--" + "-".repeat(taille - 10),
        )) {
            val debut = System.nanoTime()
            Gpx.lis(piege, "piege.gpx")
            val ms = (System.nanoTime() - debut) / 1_000_000
            assertTrue("${piege.take(40)} : $ms ms", ms < 3_000)
        }
    }

    @Test fun `a huge GPX is capped - points, waypoints, lines`() {
        val pts = StringBuilder("<gpx><trk><trkseg>")
        for (i in 0 until Gpx.POINTS_MAX + 5_000) pts.append("<trkpt lat=\"").append(45 + i * 0.0001).append("\" lon=\"6\"/>")
        pts.append("</trkseg></trk>")
        for (i in 0 until 400) pts.append("<wpt lat=\"45\" lon=\"6\"><name>R$i</name></wpt>")
        pts.append("</gpx>")
        val t = Gpx.lis(pts.toString(), "grand.gpx")!!
        assertEquals(Gpx.POINTS_MAX, t.lignes.sumOf { it.size })
        assertEquals(Gpx.REPERES_MAX, t.reperes.size)
        val segs = StringBuilder("<gpx>")
        for (i in 0 until Gpx.LIGNES_MAX + 50) segs.append("<trkseg><trkpt lat=\"45\" lon=\"6\"/><trkpt lat=\"45.01\" lon=\"6\"/></trkseg>")
        assertEquals(Gpx.LIGNES_MAX, Gpx.lis(segs.append("</gpx>").toString(), "s.gpx")!!.lignes.size)
    }

    @Test fun `GPX - prefixes, comments, CDATA names, an unclosed last segment`() {
        val t = Gpx.lis("""<?xml version="1.0"?><!-- <trkseg><trkpt lat="1" lon="1"/></trkseg> --><g:gpx><g:trk><g:name><![CDATA[Col & lac]]></g:name>
            <g:trkseg><g:trkpt lat='45' lon='6'><g:ele>100</g:ele></g:trkpt><g:trkpt lat="45.001" lon="6"><g:ele>150</g:ele></g:trkpt>""", "x.gpx")!!
        assertEquals("Col & lac", t.nom)
        assertEquals(1, t.lignes.size)
        assertEquals(2, t.lignes[0].size)
        assertEquals(50.0, t.montee, 0.01)
    }

    @Test fun `kept traces - eight at most, the same name replaced, read back as written`() {
        val t = Gpx.lis(gpx, "rando.gpx")!!
        var l = emptyList<TraceGpx>()
        for (i in 1..10) l = TracesGardees.ajoute(l, t.copy(nom = "T$i"))
        assertEquals(8, l.size); assertEquals("T3", l.first().nom)
        l = TracesGardees.ajoute(l, t.copy(nom = "T5", km = 9.0))
        assertEquals(8, l.size); assertEquals("T5", l.last().nom)
        val relu = TracesGardees.lis(TracesGardees.enTexte(l))
        assertEquals(l, relu)
        assertEquals(emptyList<TraceGpx>(), TracesGardees.lis("n'importe quoi"))
        assertNotNull(TracesGardees.lis(null))
    }
}
