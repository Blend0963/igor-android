package work.igor.explorer.ecrans

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.LimiteTroncon
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.AlerteRadar
import work.igor.commun.explorer.guidage.Annonce
import work.igor.commun.explorer.guidage.Choix
import work.igor.commun.explorer.guidage.MeteoPoint
import work.igor.commun.explorer.guidage.MeteoTrajet
import work.igor.commun.explorer.guidage.Option
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.explorer.guidage.SorteAnnonce
import work.igor.commun.explorer.guidage.StationTrajet
import work.igor.commun.explorer.guidage.ZoneMeteo
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.SortePhrase
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.SuiteGeste
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.TrameGuidageWire
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.etat.CadenceGuidage
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.etat.ConversionGuidage
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.GuidageVu
import work.igor.explorer.ecrans.etat.JonctionsDuGuidage
import work.igor.explorer.ecrans.etat.PublicationGuidage
import work.igor.explorer.ecrans.etat.RepliGuidage

/** Un trajet tout droit vers le nord : un point tous les 100 m ([PAS]). Valeurs neutres, inventées. */
private const val LAT0 = 48.80
private const val LON = 2.30
private const val PAS = 0.0008993

private fun pt(i: Double) = PointGeo(LAT0 + i * PAS, LON)

private fun itineraire(points: Int = 31, etapes: String = "", plus: String = "", duree: Int = 300): Itineraire {
    val pts = (0 until points).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
    val t = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":${(points - 1) * 100},"duration":$duree,"mode":"car","steps":[$etapes]$plus}]}"""
    return Lecture.itineraires(Json.parseToJsonElement(t)).routes.single()
}

private fun pas(a: Int, manoeuvre: String, plus: String = "") = """{"at":$a,"loc":[$LON,${LAT0 + a / 100.0 * PAS}],"maneuver":"$manoeuvre"$plus}"""

private val DEST = Destination(pt(30.0), "Pontoise", emptyList(), emptyList())

private fun vu(
    r: Itineraire, a: Double, vitesse: Double = 13.9, destination: Destination = DEST, restant: Restant? = null, limite: Int? = null, alerte: AlerteRadar? = null,
    radars: List<Radar> = emptyList(), stations: List<StationTrajet> = emptyList(), meteo: MeteoTrajet? = null,
    /** Les jonctions du guidage, comme le moteur les tient (la fenêtre part dans la trame). */
    jonctions: JonctionsDuGuidage? = null, parcours: Parcours? = null, maintenant: Long = 0,
): GuidageVu {
    val p = parcours ?: Parcours(r)
    val j = jonctions?.avance(p, a, vitesse, true, null, pt(a / 100), true, null, maintenant)?.jonction
    return GuidageVu(p, a, pt(a / 100), vitesse, destination, restant, limite, alerte, radars, stations, meteo, j)
}

class ConversionGuidageTest {
    private val droite = pas(1000, "TURN_RIGHT", ""","text":"Tournez à droite sur la rue de Pontoise","road":"Rue de Pontoise","refs":["D 14"],"to":"Pontoise, Cergy","exit":"12"""")

    @Test fun `the turn - picture, metres, short text, street, sign, numbers, exit`() {
        val r = itineraire(etapes = droite + "," + pas(1150, "TURN_LEFT") + "," + pas(3000, "ARRIVE"))
        val v = ConversionGuidage.virage(vu(r, 700.0), revele = true)
        assertEquals("tourner-droite", v.picto)
        assertEquals(300, v.m)
        assertEquals("Tournez à droite", v.texte)
        assertEquals("puis tournez à gauche", v.puis)
        assertEquals(150, v.puisM)
        assertEquals("Rue de Pontoise", v.rue)
        assertEquals("Pontoise, Cergy", v.direction)
        assertEquals(listOf("D 14"), v.numeros)
        assertEquals("12", v.sortie)
        assertFalse(v.continuez)
        assertNull(v.voies)
    }

    @Test fun `croquis 78 - le puis a son pictogramme, le rond-point son rang et le cap de sa sortie`() {
        val r = itineraire(etapes = droite + "," + pas(1150, "TURN_LEFT") + "," + pas(3000, "ARRIVE"))
        val v = ConversionGuidage.virage(vu(r, 700.0), revele = true)
        assertEquals("tourner-gauche", v.puisPicto); assertNull(v.rang); assertNull(v.angle)
        val rond = itineraire(etapes = pas(1000, "ROUNDABOUT_LEFT", ""","exit":"3"""") + "," + pas(3000, "ARRIVE"))
        val w = ConversionGuidage.virage(vu(rond, 700.0), revele = true)
        assertEquals("rond-point", w.picto); assertEquals(3, w.rang); assertEquals(-90, w.angle); assertNull(w.puisPicto)
        // La trame part et se relit (rang et angle dans leurs bornes).
        val t = TrameGuidage(seq = 1, a = 1, guide = true, virage = w)
        assertEquals(w, TrameGuidageWire.lire(String(TrameGuidageWire.body(t)!!))!!.virage)
    }

    @Test fun `croquis 78 - jusqu'a douze voies dans le code`() {
        val douze = (0 until 12).joinToString(",") { if (it == 11) """{"dirs":["RIGHT"],"follow":"RIGHT"}""" else """{"dirs":["STRAIGHT"]}""" }
        val r = itineraire(etapes = droite, plus = ""","lanes":[{"start":8,"end":10,"lanes":[$douze]}]""")
        assertEquals("s,s,s,s,s,s,s,s,s,s,s,r*r", ConversionGuidage.virage(vu(r, 500.0), revele = true).voies)
    }

    @Test fun `croquis 78 - douze voies a plusieurs fleches - jamais moins de voies, chacune sa premiere fleche et celle a suivre`() {
        // Onze voies à cinq flèches (« slbac », 6 signes avec la virgule) : 66 signes de plus de 64, le code est réduit.
        val douze = (0 until 12).joinToString(",") { if (it == 11) """{"dirs":["STRAIGHT","RIGHT"],"follow":"RIGHT"}""" else """{"dirs":["STRAIGHT","LEFT","SLIGHT_RIGHT","SLIGHT_LEFT","SHARP_LEFT"]}""" }
        val r = itineraire(etapes = droite, plus = ""","lanes":[{"start":8,"end":10,"lanes":[$douze]}]""")
        assertEquals("s,s,s,s,s,s,s,s,s,s,s,s*r", ConversionGuidage.virage(vu(r, 500.0), revele = true).voies)
    }

    @Test fun `far from the turn - go on, arrow up, nothing of the manoeuvre yet`() {
        val r = itineraire(etapes = pas(0, "DEPART", ""","road":"Avenue du Parc"""") + "," + pas(100, "TURN_LEFT", ""","road":"Avenue du Parc"""") + "," + droite)
        val v = ConversionGuidage.virage(vu(r, 300.0), revele = false)
        assertEquals("tout-droit", v.picto)
        assertEquals(700, v.m)
        assertEquals("Continuez sur Avenue du Parc", v.texte)
        assertTrue(v.continuez)
        assertNull(v.puis); assertNull(v.rue); assertNull(v.direction); assertNull(v.sortie)
        // La distance où le virage se montre : 150 à 600 m selon la vitesse (gpsReveal).
        assertEquals(150.0, ConversionGuidage.revelation(5.0), 1e-9)
        assertEquals(194.6, ConversionGuidage.revelation(13.9), 1e-6)
        assertEquals(264.0, ConversionGuidage.revelation(22.0), 1e-9)
        assertEquals(576.0, ConversionGuidage.revelation(36.0), 1e-9)
    }

    @Test fun `no manoeuvre ahead - the flag and what is left`() {
        val r = itineraire(etapes = droite)
        val v = ConversionGuidage.virage(vu(r, 2000.0), revele = true)
        assertEquals("arrivee", v.picto)
        assertEquals(1000, v.m)
        assertEquals("Pontoise", v.texte)
    }

    @Test fun `the lanes - the original's code and how far they begin`() {
        val voies = ""","lanes":[{"start":8,"end":10,"lanes":[{"dirs":["STRAIGHT"]},{"dirs":["STRAIGHT","SLIGHT_RIGHT"],"follow":"SLIGHT_RIGHT"},{"dirs":["RIGHT"],"follow":"RIGHT"}]}]"""
        val r = itineraire(etapes = droite, plus = voies)
        val v = ConversionGuidage.virage(vu(r, 500.0), revele = true)
        assertEquals("s,sb*b,r*r", v.voies)
        assertEquals(300, v.voiesM)
    }

    @Test fun `what is left, the road and its limit`() {
        val r = itineraire(etapes = pas(0, "DEPART", ""","road":"Avenue du Parc"""") + "," + pas(200, "TURN_LEFT") + "," + droite)
        val t = ConversionGuidage.reste(Restant(14_200.4, 1320.2, 1_796_481_320_000, 6, "Relais" to 1_796_480_700_000))
        assertEquals(14_200, t.m); assertEquals(1320, t.s); assertEquals(1_796_481_320_000, t.arrivee); assertEquals(6, t.bouchonsMin)
        assertEquals("Relais", t.etape!!.nom); assertEquals(1_796_480_700_000, t.etape!!.arrivee)
        assertNull(ConversionGuidage.reste(Restant(10.0, 5.0, 1, 0, null)).bouchonsMin)
        // La rue : celle de la dernière manœuvre passée ; rien si elle n'en dit pas (jamais une rue d'avant).
        assertEquals("Avenue du Parc", ConversionGuidage.route(vu(r, 100.0, limite = 50)).rue)
        assertEquals(50, ConversionGuidage.route(vu(r, 100.0, limite = 50)).limite)
        assertNull(ConversionGuidage.route(vu(r, 400.0, limite = 180)).rue)
        assertNull(ConversionGuidage.route(vu(r, 400.0, limite = 180)).limite)
    }

    @Test fun `the camera in reach, kept until it is passed`() {
        // On roule à 130 ; au radar (2 km), la route est à 110.
        val r = itineraire(etapes = droite).copy(limites = listOf(LimiteTroncon(0, 19, 130), LimiteTroncon(19, 25, 110)))
        val radar = Radar("r1", pt(20.0), "Radar fixe", false)
        val alerte = AlerteRadar(radar, 420.0, 80, "Radar fixe · 80", "", 0.2, true)
        val (t, id) = ConversionGuidage.radar(vu(r, 1580.0, alerte = alerte, radars = listOf(radar)), null)!!
        assertEquals(420, t.m); assertEquals("Radar fixe", t.quoi); assertEquals(80, t.limite); assertFalse(t.sansVitesse); assertEquals("r1", id)
        // La voiture ralentit (plus d'alerte côté téléphone) : le radar annoncé reste, jusqu'à son passage.
        val tenu = ConversionGuidage.radar(vu(r, 1700.0, limite = 130, radars = listOf(radar)), "r1")!!.first
        assertEquals(300, tenu.m); assertEquals(110, tenu.limite)
        assertEquals("Radar fixe · 110", ConversionGuidage.devant(vu(r, 1000.0, limite = 130, radars = listOf(radar))).single { it.t == SortePoint.Radar }.nom)
        assertNull(ConversionGuidage.radar(vu(r, 2010.0, radars = listOf(radar)), "r1"))
        assertNull(ConversionGuidage.radar(vu(r, 1700.0, radars = listOf(radar)), null))
    }

    @Test fun `the junction's model, from the route (roundabout, exit, fork, turn with lanes)`() {
        val r = itineraire(etapes = listOf(
            pas(500, "ROUNDABOUT_RIGHT", ""","exit":"3","angle":95"""), pas(900, "MOTORWAY_EXIT_RIGHT", ""","text":"Prenez la sortie""""),
            pas(1300, "KEEP_LEFT"), pas(1800, "TURN_LEFT"), pas(2200, "STRAIGHT"), pas(2500, "MAKE_UTURN"), pas(2800, "ENTER_MOTORWAY"),
        ).joinToString(","))
        val p = Parcours(r)
        val (rond, sortie, patte, gauche, droit) = p.virages
        val demi = p.virages[5]; val insertion = p.virages[6]
        ConversionGuidage.modele(p, rond, null, false)!!.let { assertEquals("rond_point", it.modele); assertEquals(3, it.sortie); assertEquals(95, it.angle); assertEquals("d", it.cote) }
        // Une sortie suivie de près (moins de 700 m) d'un « restez à… » : un échangeur, du côté de ce qui suit.
        ConversionGuidage.modele(p, sortie, null, false)!!.let { assertEquals("echangeur", it.modele); assertEquals("g", it.cote); assertEquals(3, it.voies) }
        ConversionGuidage.modele(p, patte, null, false)!!.let { assertEquals("patte_oie", it.modele); assertEquals(-30, it.angle) }
        ConversionGuidage.modele(p, patte, null, true)!!.let { assertEquals("bifurcation", it.modele); assertEquals(4, it.voies) }
        ConversionGuidage.modele(p, gauche, null, false)!!.let { assertEquals("carrefour", it.modele); assertEquals(-90, it.angle); assertEquals("g", it.cote) }
        ConversionGuidage.modele(p, gauche, "l*l,s,s", false)!!.let { assertEquals("preselection", it.modele); assertEquals(3, it.voies); assertEquals(1, it.voiesSortie) }
        assertNull(ConversionGuidage.modele(p, droit, null, false))
        assertEquals("demi_tour", ConversionGuidage.modele(p, demi, null, false)!!.modele)
        assertEquals("insertion", ConversionGuidage.modele(p, insertion, null, false)!!.modele)
        val t = ConversionGuidage.jonction(p, rond, ConversionGuidage.modele(p, rond, null, false)!!, 380.0)
        assertEquals("rond_point", t.modele); assertEquals(380, t.m); assertEquals(3, t.sortie); assertNull(t.voies); assertTrue(t.bras.isEmpty()); assertNull(t.ville)
        assertEquals("sortie-droite", t.suivant!!.picto); assertEquals(400, t.suivant!!.m)
        // Une fois dans la jonction : la distance devient négative (le rond-point se tient jusqu'à sa sortie), jusqu'à −200 m.
        assertEquals(-40, ConversionGuidage.jonction(p, rond, ConversionGuidage.modele(p, rond, null, false)!!, -40.0).m)
        assertEquals(-200, ConversionGuidage.jonction(p, rond, ConversionGuidage.modele(p, rond, null, false)!!, -900.0).m)
    }

    @Test fun `the junction carries its sign - lanes, exit number, shields, places, the road that goes on`() {
        val r = itineraire(etapes = listOf(
            pas(300, "STRAIGHT", ""","refs":["A 99","E 5"]"""),
            pas(900, "MOTORWAY_EXIT_RIGHT", ""","text":"Prenez la sortie","refs":["N 999"],"to":"Saint-Imaginaire, Valombre","exit":"17""""),
        ).joinToString(","))
        val p = Parcours(r)
        val sortie = p.virages[1]
        val modele = ConversionGuidage.modele(p, sortie, null, true)!!
        val t = ConversionGuidage.jonction(p, sortie, modele, 600.0, "s,s,s*r")
        assertEquals("s,s,s*r", t.codeVoies)
        assertEquals("17", t.sortieNumero)
        assertEquals(listOf("N 999"), t.numeros)
        assertEquals("Saint-Imaginaire, Valombre", t.vers)
        assertEquals(listOf("A 99", "E 5"), t.route)
        // Sans code de voies : rien d'inventé.
        assertNull(ConversionGuidage.jonction(p, sortie, modele, 600.0, null).codeVoies)
    }

    @Test fun `what lies ahead - cameras, cheap fuel, jams, tolls, weather, stops, by distance`() {
        val r = itineraire(points = 401, etapes = droite, duree = 2400, plus =
            ""","jams":[{"start":10,"end":28,"level":2,"delay":360},{"start":60,"end":70,"level":1,"delay":20}],"tolls":[[2,120]]""")
        val meteo = MeteoTrajet(listOf(ZoneMeteo(9_000.0, 21_000.0, "rain", "Forte pluie", "distances doublées", null, 7.0), ZoneMeteo(0.0, 800.0, "fog", "Brouillard", "", null, null)), null)
        val stations = listOf(StationTrajet(pt(51.0), "Relais", 1.689, null), StationTrajet(pt(80.0), "Total", 1.799, null), StationTrajet(pt(60.0), "Halte", 1.749, null),
            StationTrajet(PointGeo(LAT0 + 55 * PAS, LON + 0.02), "Loin du tracé", 1.2, null))
        val radars = listOf(Radar("a", pt(23.0), "Radar fixe", false), Radar("b", pt(300.0), "Radar tronçon", false), Radar("c", pt(5.0), "Feu rouge", true))
        val dest = DEST.copy(position = pt(400.0), etapes = listOf(Destination(pt(60.0), "Relais du Pont", emptyList(), emptyList())))
        val d = ConversionGuidage.devant(vu(r, 1500.0, destination = dest, radars = radars, stations = stations, meteo = meteo))
        assertEquals(d.sortedBy { it.m }, d)
        // Le péage qu'on vient de passer (à 200 m du départ) est gardé, derrière.
        assertEquals(-1300, d.first().m); assertEquals(SortePoint.Peage, d.first().t)
        assertEquals(listOf(10_500), d.filter { it.t == SortePoint.Peage && it.m > 0 }.map { it.m })
        // Le bouchon commencé derrière : à zéro, pour ce qu'il en reste ; le ralentissement, de niveau 1.
        val bouchon = d.first { it.t == SortePoint.Bouchon }
        assertEquals(0, bouchon.m); assertEquals(1300, bouchon.long); assertEquals(2, bouchon.niveau); assertEquals("+6 min", bouchon.nom)
        d.last { it.t == SortePoint.Bouchon }.let { assertEquals(4500, it.m); assertEquals(1000, it.long); assertEquals(1, it.niveau); assertEquals("ralenti", it.nom) }
        // Les radars : devant, à moins de 15 km ; ni celui qui est passé, ni celui à 28 km.
        assertEquals(listOf("Radar fixe"), d.filter { it.t == SortePoint.Radar }.map { it.nom })
        assertEquals(800, d.first { it.t == SortePoint.Radar }.m)
        // Les deux stations les moins chères au bord du tracé, avec leur prix et où elles sont.
        val f = d.filter { it.t == SortePoint.Station }
        assertEquals(listOf("Relais", "Halte"), f.map { it.nom })
        assertEquals(1.689, f[0].prix!!, 1e-9); assertEquals(3600, f[0].m); assertNotNull(f[0].lat); assertNotNull(f[0].lon)
        // La météo : la zone à venir, sa longueur, sa sorte, son conseil ; la zone passée n'y est plus.
        val w = d.single { it.t == SortePoint.Meteo }
        assertEquals(7500, w.m); assertEquals(12_000, w.long); assertEquals("rain", w.sorte); assertEquals("Forte pluie", w.nom); assertEquals("distances doublées", w.conseil)
        d.single { it.t == SortePoint.Etape }.let { assertEquals(4500, it.m); assertEquals("Relais du Pont", it.nom) }
        // Au-delà de 30 km, rien que ce que la fenêtre « Trajet » montre ; 24 points au plus.
        assertTrue(d.all { it.m <= 30_000 || it.t in setOf(SortePoint.Alerte, SortePoint.Aire, SortePoint.Peage, SortePoint.Etape) })
        val beaucoup = (1..40).map { Radar("r$it", pt(16.0 + it), "Radar", false) }
        assertEquals(24, ConversionGuidage.devant(vu(r, 1500.0, destination = dest, radars = beaucoup)).size)
    }

    @Test fun `the whole trip for the Explorer bar - every camera to the arrival, no thirty kilometre cut`() {
        val r = itineraire(points = 401, etapes = droite, duree = 2400)
        val radars = listOf(Radar("a", pt(23.0), "Radar fixe", false), Radar("b", pt(300.0), "Radar tronçon", false))
        val stations = listOf(StationTrajet(pt(51.0), "Relais", 1.689, null), StationTrajet(pt(390.0), "Loin", 1.599, null))
        val g = vu(r, 1500.0, destination = DEST.copy(position = pt(400.0)), radars = radars, stations = stations,
            restant = Restant(38_500.0, 2300.0, 9_000_000L, 0, null))
        // L'autoradio : rien au-delà de 15 km pour les radars et les stations, 30 km en tout.
        assertEquals(listOf("Radar fixe"), ConversionGuidage.devant(g).filter { it.t == SortePoint.Radar }.map { it.nom })
        // La barre d'Explorer : tout le trajet restant, le radar à 28,5 km et la station à 37,5 km compris.
        val tout = ConversionGuidage.devant(g, entier = true)
        // (à quelques mètres près : la projection sur la trace)
        val rad = tout.filter { it.t == SortePoint.Radar }.map { it.m }
        assertEquals(2, rad.size); assertEquals(800.0, rad[0].toDouble(), 3.0); assertEquals(28_500.0, rad[1].toDouble(), 3.0)
        val sta = tout.filter { it.t == SortePoint.Station }.map { it.m }
        assertEquals(2, sta.size); assertEquals(3_600.0, sta[0].toDouble(), 3.0); assertEquals(37_500.0, sta[1].toDouble(), 3.0)
        // Plus de 24 points sur un long trajet.
        val beaucoup = (1..60).map { Radar("r$it", pt(16.0 + it * 6), "Radar", false) }
        assertTrue(ConversionGuidage.devant(vu(r, 1500.0, destination = DEST.copy(position = pt(400.0)), radars = beaucoup), entier = true).size > 24)
        // La trame du trajet : guidée, avec le reste et ces points ; elle ne part pas à l'autoradio.
        val t = ConversionGuidage.trameTrajet(g)
        assertTrue(t.guide); assertEquals(38_500, t.reste!!.m); assertEquals(tout, t.devant)
    }

    @Test fun `the weather on arrival and the routes offered`() {
        val arrivee = MeteoPoint(pt(30.0), null, 6.6, "Pluie", null, "", "", null, null, null)
        ConversionGuidage.meteoArrivee(MeteoTrajet(emptyList(), arrivee))!!.let { assertEquals(7, it.temp); assertEquals("pluie", it.texte); assertNull(it.condition) }
        assertNull(ConversionGuidage.meteoArrivee(MeteoTrajet(emptyList(), arrivee.copy(temperature = null))))
        assertNull(ConversionGuidage.meteoArrivee(null))

        val r = itineraire().copy(distanceM = 21_740.0, dureeS = 2290.0, retardS = 370.0, peageEur = 3.4, peages = listOf(work.igor.commun.explorer.Portion(2, 9)), zfe = listOf(work.igor.commun.explorer.Portion(20, 25)))
        val cout = Choix.cout(r, 1.7)
        val o = ConversionGuidage.offre(1_796_480_000_000, listOf(
            ChoixVu(Option("Le plus rapide", emptyList(), false, r), cout, null, meteo = "pluie vers 18:00"),
            ChoixVu(Option("Sans péage", emptyList(), false, itineraire()), Choix.cout(itineraire(), null)),
        ) + (1..4).map { ChoixVu(Option("Autre $it", emptyList(), false, itineraire())) })!!
        assertEquals(1_796_480_000_000, o.a)
        assertEquals(5, o.choix.size)
        assertTrue(o.choix[0].peage)
        o.choix[0].let {
            assertEquals(38, it.min); assertEquals(21.7, it.km, 1e-9); assertEquals("Le plus rapide", it.nom); assertEquals(6, it.bouchonsMin)
            assertEquals(3.4, it.peageEur!!, 1e-9); assertEquals(cout!!.total!!, it.totalEur!!, 0.006); assertFalse(it.estime); assertTrue(it.zfe); assertEquals("pluie vers 18:00", it.meteo)
        }
        // Sans péage ni prix du litre connu : ni péage, ni total inventés.
        o.choix[1].let { assertNull(it.peageEur); assertNull(it.totalEur); assertNull(it.bouchonsMin); assertFalse(it.zfe); assertFalse(it.peage) }
        assertNull(ConversionGuidage.offre(1, emptyList()))
    }

    @Test fun `the sentence - its kind`() {
        assertEquals(SortePhrase.Virage, ConversionGuidage.phrase(4, Annonce("Tournez à droite", SorteAnnonce.VIRAGE)).sorte)
        ConversionGuidage.phrase(5, Annonce("Radar fixe à 400 mètres", SorteAnnonce.ALERTE), 1_796_480_000_000).let { assertEquals(SortePhrase.Alerte, it.sorte); assertEquals(5, it.id); assertEquals(1_796_480_000_000, it.a) }
    }
}

class CadenceGuidageTest {
    @Test fun `at once on a change, never twice within a second, every 2 s guiding, every 5 s otherwise, seq grows`() {
        val c = CadenceGuidage()
        val t0 = 1_796_480_000_000
        assertTrue(c.due(t0, true, "a"))
        val s1 = c.envoie(t0, "a")
        // Le virage change 300 ms après : pas avant que la seconde soit passée.
        assertFalse(c.due(t0 + 300, true, "b"))
        assertFalse(c.due(t0 + 1_000, true, "b"))
        assertTrue(c.due(t0 + 1_100, true, "b"))
        val s2 = c.envoie(t0 + 1_100, "b")
        // Rien ne change : toutes les 2 s en guidage.
        assertFalse(c.due(t0 + 3_000, true, "b"))
        assertTrue(c.due(t0 + 3_100, true, "b"))
        val s3 = c.envoie(t0 + 3_100, "b")
        // Hors guidage : le battement, toutes les 5 s.
        assertTrue(c.due(t0 + 4_300, false, "h"))
        val s4 = c.envoie(t0 + 4_300, "h")
        assertFalse(c.due(t0 + 9_200, false, "h"))
        assertTrue(c.due(t0 + 9_300, false, "h"))
        // Une phrase qui attend part dès que la seconde est passée.
        assertFalse(c.due(t0 + 5_000, false, "h", presse = true))
        assertTrue(c.due(t0 + 5_400, false, "h", presse = true))
        assertTrue(s1 < s2 && s2 < s3 && s3 < s4)
        // L'horloge recule (remise à l'heure) : seq croît quand même.
        assertTrue(c.envoie(t0 - 60_000, "h") > s4)
    }
}

class RepliGuidageTest {
    @Test fun `two sends in a row to switch, one lost send changes nothing`() {
        val r = RepliGuidage()
        assertFalse(r.ecoute)
        assertFalse(r.note(1)); assertFalse(r.ecoute)
        assertTrue(r.note(2)); assertTrue(r.ecoute)
        // Un envoi perdu : l'autoradio garde l'écran et la voix.
        assertFalse(r.note(0)); assertTrue(r.ecoute)
        assertFalse(r.note(1)); assertTrue(r.ecoute)
        assertFalse(r.note(0)); assertTrue(r.note(0)); assertFalse(r.ecoute)
        // Un seul envoi reçu entre deux échecs ne suffit pas.
        assertFalse(r.note(1)); assertFalse(r.note(0)); assertFalse(r.note(1)); assertFalse(r.ecoute)
        r.note(1)
        assertTrue(r.ecoute)
        assertTrue(r.oublie()); assertFalse(r.ecoute)
    }
}

class PublicationGuidageTest {
    private class Banc {
        var t = 1_796_480_000_000
        var voiture = true
        val etat = ExplorerEtat()
        var guidage: GuidageVu? = null
        val telephone = mutableListOf<String>()
        val p = PublicationGuidage(etat, envoi = { { _: TrameGuidage -> throw IllegalStateException("pas d'envoi dans ces essais") } }, enVoiture = { voiture }, horloge = { t }).also {
            it.source = { guidage }
            it.auTelephone = { a -> telephone += a.texte }
        }

        /** Un envoi et sa réponse. */
        fun envoi(recu: Int, apres: Long = 2_000): TrameGuidage? { t += apres; return p.tic()?.also { p.resultat(recu) } }
        fun ecoute() { envoi(1, apres = 5_000); envoi(1, apres = 5_000) }
        fun offre() {
            etat.itineraires.destination.value = DEST
            etat.itineraires.choix.value = listOf(ChoixVu(Option("Le plus rapide", emptyList(), false, itineraire())), ChoixVu(Option("Le plus court", emptyList(), true, itineraire(duree = 400))))
        }
    }

    @Test fun `croquis 157 - la route part au debut du guidage, a chaque recalcul, et se retire a la fin`() {
        val etat = ExplorerEtat()
        var t = 1_796_480_000_000
        var g: GuidageVu? = null
        var voiture = true
        val p = PublicationGuidage(etat, envoi = { { _: TrameGuidage -> throw IllegalStateException() } }, enVoiture = { voiture }, horloge = { t },
            envoiTrace = { { _: work.igor.commun.guidage.TraceGuidage? -> true } }).also { it.source = { g } }
        assertNull(p.traceDue())
        val dest = Destination(pt(30.0), "Pontoise", listOf(Destination(pt(10.0), "Boulangerie", emptyList(), emptyList())), emptyList())
        g = vu(itineraire(), 0.0, destination = dest)
        val a = p.traceDue()!!.second!!
        assertEquals("Pontoise", a.destination.nom)
        assertEquals(listOf("Boulangerie"), a.etapes.map { it.nom })
        assertEquals(31, a.points.size)
        assertEquals(t, a.departMs)
        t += 1_000
        g = vu(itineraire(), 100.0, destination = dest, parcours = g!!.parcours)
        assertNull(p.traceDue())
        t += 1_000
        g = vu(itineraire(points = 25), 100.0, destination = dest)
        assertTrue(p.traceDue()!!.second!!.seq > a.seq)
        t += 1_000; g = null
        val fin = p.traceDue()!!
        assertNull(fin.second)
        assertNull(p.traceDue())
        // Hors de la voiture, rien ne part.
        voiture = false; g = vu(itineraire(), 0.0)
        assertNull(p.traceDue())
    }

    @Test fun `out of the car nothing leaves, in the car the heartbeat every 5 s`() {
        val b = Banc()
        b.voiture = false
        assertNull(b.p.tic())
        b.voiture = true
        val t1 = b.p.tic()!!
        assertFalse(t1.guide); assertNull(t1.virage); assertNull(t1.destination); assertNull(t1.itineraires); assertEquals(b.t, t1.a)
        assertEquals("""{"v":1,"seq":${t1.seq},"a":${b.t},"guide":false}""", String(TrameGuidageWire.body(t1)!!))
        // Tant que la réponse n'est pas là, rien d'autre ne part.
        b.t += 2_000; assertNull(b.p.tic())
        b.p.resultat(1)
        b.t += 2_900; assertNull(b.p.tic())
        b.t += 100
        val t2 = b.p.tic()!!
        assertTrue(t2.seq > t1.seq)
    }

    @Test fun `guiding - the whole frame, readable by the strict reader, every 2 s`() {
        val b = Banc()
        val r = itineraire(etapes = pas(1000, "TURN_RIGHT", ""","road":"Rue de Pontoise"""") + "," + pas(3000, "ARRIVE"), plus = ""","tolls":[[20,25]]""")
        b.guidage = vu(r, 900.0, restant = Restant(2100.0, 210.0, b.t + 210_000, 0, null), limite = 50)
        val t = b.p.tic()!!
        assertTrue(t.guide)
        assertEquals("Pontoise", t.destination!!.nom)
        assertEquals("tourner-droite", t.virage!!.picto); assertEquals(100, t.virage!!.m)
        assertEquals(2100, t.reste!!.m); assertEquals(50, t.route!!.limite)
        // Un virage simple à un carrefour : jamais de vue de jonction (croquis 88), la colonne suffit.
        assertNull(t.jonction)
        assertEquals(listOf(SortePoint.Peage, SortePoint.Peage), t.devant.map { it.t })
        assertEquals(t, TrameGuidageWire.lire(String(TrameGuidageWire.body(t)!!)))
        b.p.resultat(0)
        b.t += 1_900; assertNull(b.p.tic())
        b.t += 100; assertNotNull(b.p.tic())
    }

    @Test fun `the turn shows about 12 s before, then stays shown, a new turn leaves at once`() {
        val b = Banc()
        val r = itineraire(etapes = pas(1000, "TURN_RIGHT") + "," + pas(2000, "TURN_LEFT"))
        b.guidage = vu(r, 300.0)
        val loin = b.envoi(0)!!
        assertTrue(loin.virage!!.continuez); assertNull(loin.jonction)
        b.guidage = vu(r, 850.0)
        // Le virage se révèle (150 m, moins de 195 m à 50 km/h) : la trame part dès la seconde passée, sans attendre 2 s.
        val pres = b.envoi(0, apres = 1_100)!!
        assertFalse(pres.virage!!.continuez); assertEquals("tourner-droite", pres.virage!!.picto); assertNull(pres.jonction)
        // À l'arrêt devant le virage (la portée rétrécit) : il reste montré.
        b.guidage = vu(r, 860.0, vitesse = 0.0)
        assertFalse(b.envoi(0)!!.virage!!.continuez)
        b.guidage = vu(r, 1020.0)
        b.envoi(0, apres = 1_100)!!.let { assertTrue(it.virage!!.continuez); assertNull(it.jonction) }
    }

    @Test fun `the junction window - the roundabout leaves at its threshold, held inside the ring, gone 40 m after the exit`() {
        val b = Banc()
        val r = itineraire(etapes = pas(1000, "ROUNDABOUT_RIGHT", ""","exit":"2"""") + "," + pas(3000, "ARRIVE"))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        // 50 km/h : la fenêtre s'ouvre à 200 m (croquis 86), pas avant.
        b.guidage = vu(r, 790.0, vitesse = 13.9, jonctions = j, parcours = p, maintenant = b.t)
        assertNull(b.envoi(0)!!.jonction)
        b.guidage = vu(r, 805.0, vitesse = 13.9, jonctions = j, parcours = p, maintenant = b.t)
        b.envoi(0, apres = 1_100)!!.jonction!!.let { assertEquals("rond_point", it.modele); assertEquals(195, it.m); assertEquals(2, it.sortie) }
        // Dans l'anneau (la sortie à 50 m de l'entrée), puis 40 m après : la jonction quitte la trame.
        b.guidage = vu(r, 1080.0, vitesse = 8.0, jonctions = j, parcours = p, maintenant = b.t)
        assertEquals(-80, b.envoi(0)!!.jonction!!.m)
        b.guidage = vu(r, 1095.0, vitesse = 8.0, jonctions = j, parcours = p, maintenant = b.t)
        assertNull(b.envoi(0, apres = 1_100)!!.jonction)
    }

    @Test fun `the junction window - a motorway exit 12 s before its nose, at most 500 m, not 600 m any more`() {
        val b = Banc()
        val r = itineraire(etapes = pas(500, "STRAIGHT", ""","refs":["A 99"]""") + "," + pas(1500, "MOTORWAY_EXIT_RIGHT", ""","text":"Prenez la sortie 14","exit":"14"""") + "," + pas(3000, "ARRIVE"))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        b.guidage = vu(r, 950.0, vitesse = 33.3, jonctions = j, parcours = p, maintenant = b.t)
        assertNull(b.envoi(0)!!.jonction)
        b.guidage = vu(r, 1110.0, vitesse = 33.3, jonctions = j, parcours = p, maintenant = b.t)
        b.envoi(0, apres = 1_100)!!.jonction!!.let { assertEquals("sortie_droite", it.modele); assertEquals(390, it.m); assertEquals("14", it.sortieNumero) }
    }

    @Test fun `a complicated crossroads leaves as a crossroads, an old car radio reads it as one`() {
        val b = Banc()
        // Deux virages à 60 m l'un de l'autre : un carrefour compliqué (croquis 86).
        val r = itineraire(etapes = pas(1000, "TURN_RIGHT") + "," + pas(1060, "TURN_LEFT") + "," + pas(3000, "ARRIVE"))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        b.guidage = vu(r, 860.0, vitesse = 13.9, jonctions = j, parcours = p, maintenant = b.t)
        val t = b.envoi(0)!!
        assertEquals("carrefour", t.jonction!!.modele); assertEquals(140, t.jonction!!.m)
        assertEquals(t, TrameGuidageWire.lire(String(TrameGuidageWire.body(t)!!)))
    }

    @Test fun `a car radio listens - the phone is silent, the sentence leaves once in a frame`() {
        val b = Banc()
        // Personne n'écoute encore : au téléphone de parler.
        assertFalse(b.p.dis(Annonce("Tournez à droite", SorteAnnonce.VIRAGE)))
        b.ecoute()
        assertTrue(b.p.ecoute); assertTrue(b.etat.guidage.autoradioEcoute.value)
        assertTrue(b.p.dis(Annonce("Dans 400 mètres, tournez à droite", SorteAnnonce.VIRAGE)))
        assertTrue(b.p.dis(Annonce("Radar fixe à 300 mètres", SorteAnnonce.ALERTE)))
        // Elle part dès la seconde passée (sans attendre le battement), une par trame, avec un numéro qui croît.
        b.t += 1_100
        val t1 = b.p.tic()!!
        assertEquals("Dans 400 mètres, tournez à droite", t1.dire!!.texte); assertEquals(SortePhrase.Virage, t1.dire!!.sorte)
        // Sa naissance : l'heure où elle a été confiée, pas celle de la trame (l'autoradio en juge l'âge).
        assertEquals(t1.a - 1_100, t1.dire!!.a)
        b.p.resultat(1)
        b.t += 1_100
        val t2 = b.p.tic()!!
        assertEquals("Radar fixe à 300 mètres", t2.dire!!.texte); assertEquals(SortePhrase.Alerte, t2.dire!!.sorte)
        assertTrue(t2.dire!!.id > t1.dire!!.id)
        b.p.resultat(1)
        assertNull(b.envoi(1, apres = 5_000)!!.dire)
        assertTrue(b.telephone.isEmpty())
    }

    @Test fun `the frame reached nobody - the phone says the sentence itself, twice in a row, it takes voice and screen back`() {
        val b = Banc()
        b.ecoute()
        b.p.dis(Annonce("Tournez à droite", SorteAnnonce.VIRAGE))
        assertNotNull(b.envoi(0, apres = 1_100)!!.dire)
        assertEquals(listOf("Tournez à droite"), b.telephone)
        // Un envoi perdu ne change pas qui parle ni ce que l'écran montre.
        assertTrue(b.p.ecoute)
        b.p.dis(Annonce("Radar fixe", SorteAnnonce.ALERTE)); b.p.dis(Annonce("Péage dans 2 kilomètres", SorteAnnonce.ALERTE))
        b.envoi(0, apres = 1_100)
        // Deuxième échec de suite : le téléphone reprend, et dit ce qui attendait.
        assertFalse(b.p.ecoute); assertFalse(b.etat.guidage.autoradioEcoute.value)
        assertEquals(listOf("Tournez à droite", "Radar fixe", "Péage dans 2 kilomètres"), b.telephone)
        assertFalse(b.p.dis(Annonce("Tournez à gauche", SorteAnnonce.VIRAGE)))
    }

    @Test fun `no answer to a send - counted lost after 4 s, leaving the car gives the phone back at once`() {
        val b = Banc()
        b.ecoute()
        b.t += 5_000
        assertNotNull(b.p.tic())
        b.t += 3_900; assertNull(b.p.tic())
        b.t += 1_100
        // La réponse n'est jamais venue : un envoi perdu, et le suivant part.
        assertNotNull(b.p.tic())
        b.p.resultat(1)
        assertTrue(b.p.ecoute)
        b.voiture = false
        assertNull(b.p.tic())
        assertFalse(b.p.ecoute); assertFalse(b.etat.guidage.autoradioEcoute.value)
    }

    @Test fun `an old sentence is not said late`() {
        val b = Banc()
        b.ecoute()
        b.p.dis(Annonce("Tournez à droite", SorteAnnonce.VIRAGE))
        assertNull(b.envoi(1, apres = 9_000)!!.dire)
    }

    @Test fun `the routes offered - dated once, sent at once, gone when guiding`() {
        val b = Banc()
        b.envoi(1)
        b.offre()
        val t1 = b.envoi(1, apres = 1_100)!!
        assertFalse(t1.guide)
        assertEquals(listOf("Le plus rapide", "Le plus court"), t1.itineraires!!.choix.map { it.nom })
        assertEquals("Pontoise", t1.destination!!.nom)
        val date = t1.itineraires!!.a
        assertEquals(b.t, date)
        // Le coût ou la météo d'un choix arrive : la même offre (même date), renvoyée tout de suite.
        b.etat.itineraires.choix.value = b.etat.itineraires.choix.value.mapIndexed { i, c -> if (i == 0) c.copy(meteo = "pluie vers 18:00") else c }
        val t2 = b.envoi(1, apres = 1_100)!!
        assertEquals(date, t2.itineraires!!.a); assertEquals("pluie vers 18:00", t2.itineraires!!.choix[0].meteo)
        // D'autres itinéraires (une étape en plus) : une autre offre, une autre date.
        b.etat.itineraires.choix.value = b.etat.itineraires.choix.value.take(1)
        assertTrue(b.envoi(1, apres = 1_100)!!.itineraires!!.a > date)
        b.etat.guidage.actif.value = true
        assertNull(b.envoi(1, apres = 1_100)!!.itineraires)
        assertNull(b.p.offre)
    }

    @Test fun `the car radio's gestures - go, a stop only when guiding, choosing only the current offer, stopping`() {
        val b = Banc()
        val it = b.etat.itineraires
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Aller(48.9, 2.3, "Maison")))
        assertEquals("Maison", it.destination.value!!.nom); assertEquals(48.9, it.destination.value!!.position.lat, 1e-9)
        // Une étape hors guidage : refusée.
        assertTrue(b.p.geste(GesteTrajet.Etape(48.85, 2.31, "Relais")) is SuiteGeste.Refuse)
        assertTrue(it.destination.value!!.etapes.isEmpty())
        // Choisir sans offre, puis dans une offre qui n'est plus la bonne : refusé.
        assertTrue(b.p.geste(GesteTrajet.Choisir(1, 0)) is SuiteGeste.Refuse)
        b.offre(); b.envoi(1)
        val date = b.p.offre!!.a
        assertTrue(b.p.geste(GesteTrajet.Choisir(date - 1, 0)) is SuiteGeste.Refuse)
        assertTrue(b.p.geste(GesteTrajet.Choisir(date, 2)) is SuiteGeste.Refuse)
        assertEquals(0, it.choisi.value)
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Choisir(date, 1)))
        assertEquals(1, it.choisi.value)
        // En guidage : l'étape est prise, l'offre n'est plus choisie.
        b.etat.guidage.actif.value = true
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Etape(48.85, 2.31, "Relais")))
        assertEquals(listOf("Relais"), it.destination.value!!.etapes.map { e -> e.nom })
        assertTrue(b.p.geste(GesteTrajet.Choisir(date, 0)) is SuiteGeste.Refuse)
        // Arrêter hors guidage (pendant le choix) : plus de destination.
        b.etat.guidage.actif.value = false
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Arreter))
        assertNull(it.destination.value)
        // Sans igor-geo : y aller est refusé, avec la raison.
        b.p.pret = { false }
        assertTrue(b.p.geste(GesteTrajet.Aller(48.9, 2.3, "Maison")) is SuiteGeste.Refuse)
        assertNull(it.destination.value)
    }

    @Test fun `the car radio's Maison button goes where Explorer's Maison is`() {
        val b = Banc()
        val it = b.etat.itineraires
        val zone = work.igor.commun.explorer.ZoneMaison("zone.home", "Maison", PointGeo(48.9, 2.3), 100.0)
        b.etat.chercher.maison.value = work.igor.commun.explorer.EtatMaison(zone, emptyList(), emptyList())
        // Pas de Maison gardée dans Explorer : la zone de Home Assistant, comme Explorer.
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Aller(48.9, 2.3, "Maison")))
        assertEquals(48.9, it.destination.value!!.position.lat, 1e-9)
        // Une Maison gardée dans Explorer : c'est là que l'on va, pas à la zone que l'autoradio connaît.
        b.etat.chercher.mesLieux.value = work.igor.commun.explorer.MesLieux(
            work.igor.commun.explorer.LieuGarde("home", "Chez moi", PointGeo(48.95, 2.35)), null, emptyList(), true)
        assertEquals(SuiteGeste.Fait, b.p.geste(GesteTrajet.Aller(48.9, 2.3, "Maison")))
        assertEquals("Maison", it.destination.value!!.nom)
        assertEquals(48.95, it.destination.value!!.position.lat, 1e-9); assertEquals(2.35, it.destination.value!!.position.lon, 1e-9)
        // Un autre lieu appelé « Maison » (cherché, ailleurs que la zone), ou un autre nom à la zone : inchangés.
        b.p.geste(GesteTrajet.Aller(45.0, 1.5, "Maison"))
        assertEquals(45.0, it.destination.value!!.position.lat, 1e-9)
        b.p.geste(GesteTrajet.Aller(48.9, 2.3, "Boulangerie"))
        assertEquals(48.9, it.destination.value!!.position.lat, 1e-9)
    }

    @Test fun `on the dock with a car radio listening, a finger on a drawn route takes it`() {
        val b = Banc()
        b.offre()
        val autre = itineraire().let { r -> r.copy(trace = r.trace.map { PointGeo(it.lat, it.lon + 0.01) }) }
        b.etat.itineraires.choix.value = b.etat.itineraires.choix.value.mapIndexed { i, c -> if (i == 1) c.copy(option = c.option.copy(route = autre)) else c }
        b.etat.carte.cameraBougee(CameraCarte(pt(10.0), 14.0, 0.0, 0.0), parLeDoigt = false)
        val presDuSecond = PointGeo(LAT0 + 10 * PAS, LON + 0.0102)
        // Pas sur le socle, ou personne n'écoute : ce n'est pas l'écran déporté.
        assertFalse(b.p.touche(presDuSecond))
        b.etat.trajetEnCours.debut.value = b.t
        b.ecoute()
        assertTrue(b.p.deporte)
        b.envoi(1)
        // Trop loin des tracés : rien.
        assertFalse(b.p.touche(PointGeo(LAT0 + 10 * PAS, LON + 0.005)))
        assertTrue(b.p.touche(presDuSecond))
        assertEquals(1, b.etat.itineraires.choisi.value)
    }

    @Test fun `on the dock, a long press shows the card - a route to here, or a stop when a route exists`() {
        val b = Banc()
        val ici = PointGeo(48.87, 2.33)
        val v = b.etat.guidage.appuiDeporte
        // Hors de l'écran déporté : pas de vignette.
        assertFalse(b.p.appuiLong(ici)); assertNull(v.value)
        b.etat.trajetEnCours.debut.value = b.t
        b.ecoute()
        // Sans itinéraire : « Itinéraire jusqu'ici », qui calcule les itinéraires (l'autoradio les propose).
        assertTrue(b.p.appuiLong(ici))
        assertFalse(v.value!!.etape)
        assertEquals(SuiteGeste.Fait, b.p.prendsAppui())
        assertNull(v.value)
        assertEquals(ici, b.etat.itineraires.destination.value!!.position)
        // Un itinéraire existe (en choix ou en guidage) : « Ajouter une étape ».
        b.etat.guidage.actif.value = true
        val la = PointGeo(48.86, 2.32)
        assertTrue(b.p.appuiLong(la)); assertTrue(v.value!!.etape)
        assertEquals(SuiteGeste.Fait, b.p.prendsAppui())
        assertEquals(listOf(la), b.etat.itineraires.destination.value!!.etapes.map { it.position })
        assertEquals("Étape 1", b.etat.itineraires.destination.value!!.etapes[0].nom)
        // Annuler : la vignette s'en va, rien ne change.
        b.p.appuiLong(la); b.etat.guidage.fermeAppui()
        assertNull(v.value); assertEquals(1, b.etat.itineraires.destination.value!!.etapes.size)
        // Trois étapes au plus : la vignette reste, avec la raison.
        repeat(2) { b.p.appuiLong(la); b.p.prendsAppui() }
        b.p.appuiLong(la)
        assertTrue(b.p.prendsAppui() is SuiteGeste.Refuse)
        assertEquals("Trois étapes au plus.", v.value!!.refus)
        assertEquals(3, b.etat.itineraires.destination.value!!.etapes.size)
        // Sans igor-geo : « Itinéraire jusqu'ici » est refusé, avec la raison.
        b.etat.guidage.actif.value = false; b.etat.itineraires.destination.value = null
        b.p.pret = { false }
        b.p.appuiLong(ici)
        assertTrue(b.p.prendsAppui() is SuiteGeste.Refuse)
        assertNotNull(v.value!!.refus); assertNull(b.etat.itineraires.destination.value)
    }
}

/** Un igor-geo réduit : le service route rend le trajet tout droit (3 km, un virage à droite à 1 km), le reste ne répond rien d'utile. */
private class GeoReduit : work.igor.commun.explorer.Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    override suspend fun get(chemin: String, parametres: Map<String, String>): kotlinx.serialization.json.JsonElement = Json.parseToJsonElement("{}")
    override suspend fun post(chemin: String, corps: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement = Json.parseToJsonElement("{}")
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
    override suspend fun appel(service: String, donnees: kotlinx.serialization.json.JsonObject): kotlinx.serialization.json.JsonObject {
        if (service != "route") return kotlinx.serialization.json.JsonObject(emptyMap())
        val court = donnees["route_type"].toString().contains("shortest")
        val pts = (0..30).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
        return Json.parseToJsonElement("""{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":${if (court) 2700 else 3000},"duration":${if (court) 400 else 300},"mode":"car",
            "steps":[${pas(1000, "TURN_RIGHT", ""","road":"Rue de Pontoise"""")},${pas(3000, "ARRIVE")}]}]}""") as kotlinx.serialization.json.JsonObject
    }
}

/** La publication branchée sur le vrai moteur (Navigation) : du geste de l'autoradio au guidage publié. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PublicationDansLeMoteurTest {
    private class Banc(val etat: ExplorerEtat, val carte: work.igor.explorer.ecrans.carte.CarteFactice, val trames: MutableList<TrameGuidage>, val dit: MutableList<String>, val p: PublicationGuidage) {
        var recu = 1
    }

    private fun kotlinx.coroutines.test.TestScope.banc(): Banc {
        val etat = ExplorerEtat()
        val carte = work.igor.explorer.ecrans.carte.CarteFactice()
        val trames = mutableListOf<TrameGuidage>()
        val dit = mutableListOf<String>()
        val horloge = { testScheduler.currentTime + 1_796_480_000_000 }
        lateinit var b: Banc
        val p = PublicationGuidage(etat, envoi = { { t: TrameGuidage -> trames += t; if (b.recu < 0) throw java.io.IOException("réseau") else work.igor.commun.guidage.Recu(b.recu) } }, enVoiture = { true }, horloge = horloge)
        b = Banc(etat, carte, trames, dit, p)
        backgroundScope.launch { work.igor.explorer.ecrans.etat.LiaisonCarte(etat, carte).suis() }
        backgroundScope.launch {
            work.igor.explorer.ecrans.etat.Navigation(etat, GeoReduit(), carte, { dit += it }, object : work.igor.explorer.ecrans.etat.Memoire {
                override fun lis(cle: String): String? = null
                override fun ecris(cle: String, valeur: String) {}
            }, horloge = horloge, heure = { "12:00" }, prochainDepart = null, publication = p).suis()
        }
        testScheduler.runCurrent()
        return b
    }

    private fun kotlinx.coroutines.test.TestScope.va(b: Banc, i: Double) {
        b.carte.recoit(work.igor.explorer.ecrans.carte.PositionCarte(pt(i), 0.0, 50 / 3.6, 5.0, testScheduler.currentTime + 1_796_480_000_000))
        testScheduler.runCurrent()
    }

    private fun kotlinx.coroutines.test.TestScope.attends(ms: Long) { testScheduler.advanceTimeBy(ms); testScheduler.runCurrent() }

    @Test fun `from the car radio - go, the offer comes, choose, the guidance is published and the phone stays silent`() = kotlinx.coroutines.test.runTest {
        val b = banc()
        va(b, 0.0)
        // Le battement, deux fois reçu : un autoradio écoute.
        attends(6_000)
        assertTrue(b.trames.isNotEmpty() && b.trames.all { !it.guide })
        assertTrue(b.etat.guidage.autoradioEcoute.value)
        // Le geste arrive par le pont, comme le téléphone le reçoit de la télécommande.
        val pont = work.igor.commun.guidage.PontGuidage.gestes!!
        assertEquals(SuiteGeste.Fait, pont(GesteTrajet.Aller(LAT0 + 30 * PAS, LON, "Pontoise")))
        attends(1_500)
        val offre = b.trames.last().itineraires!!
        assertEquals(listOf("Le plus rapide", "Le plus court"), offre.choix.map { it.nom })
        assertEquals("Pontoise", b.trames.last().destination!!.nom)
        // L'autoradio peut choisir : le premier ne part pas au bout de 12 s, mais de 25 s.
        attends(14_000)
        assertFalse(b.etat.guidage.actif.value)
        assertTrue(pont(GesteTrajet.Choisir(offre.a - 5, 1)) is SuiteGeste.Refuse)
        assertEquals(SuiteGeste.Fait, pont(GesteTrajet.Choisir(offre.a, 1)))
        testScheduler.runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        va(b, 8.6)
        attends(1_500)
        val t = b.trames.last()
        assertTrue(t.guide); assertNull(t.itineraires)
        assertEquals("tourner-droite", t.virage!!.picto); assertEquals(140, t.virage!!.m)
        assertEquals("Rue de Pontoise", t.virage!!.rue)
        assertNotNull(t.reste)
        // La phrase du virage est partie dans une trame ; le téléphone n'a rien dit.
        assertTrue(b.trames.mapNotNull { it.dire }.any { it.texte.contains("droite") && it.sorte == SortePhrase.Virage })
        assertTrue(b.dit.toString(), b.dit.isEmpty())
        assertTrue(b.trames.zipWithNext().all { (x, y) -> y.seq > x.seq && y.a - x.a >= 1_000 })
        // L'autoradio arrête.
        assertEquals(SuiteGeste.Fait, pont(GesteTrajet.Arreter))
        attends(1_500)
        assertFalse(b.etat.guidage.actif.value)
        assertFalse(b.trames.last().guide)
    }

    @Test fun `the network fails - counted as nobody, the phone speaks`() = kotlinx.coroutines.test.runTest {
        val b = banc()
        b.recu = -1
        va(b, 0.0)
        attends(11_000)
        assertFalse(b.etat.guidage.autoradioEcoute.value)
        b.etat.itineraires.allerVers(pt(30.0), "Pontoise"); testScheduler.runCurrent()
        // Personne n'écoute : le premier part au bout de 12 s, comme avant.
        attends(12_500)
        assertTrue(b.etat.guidage.actif.value)
        va(b, 8.6)
        assertTrue(b.dit.toString(), b.dit.any { it.contains("droite") })
        attends(3_000)
        assertTrue(b.trames.none { it.dire != null })
    }
}

/** Retour du 20 décembre 2026 : Igor Sport ne parle jamais à l'autoradio (sinon deux moteurs s'y disputaient le trajet). */
@kotlinx.coroutines.ExperimentalCoroutinesApi
class PublicationSportTest {
    @Test fun `the Igor Sport engine neither publishes to the head unit nor takes its gestures`() = kotlinx.coroutines.test.runTest {
        val pont = work.igor.commun.guidage.PontGuidage
        val avant = pont.gestes
        try {
            pont.gestes = null
            var envois = 0
            val p = PublicationGuidage(ExplorerEtat(), envoi = { { _: TrameGuidage -> envois++; work.igor.commun.guidage.Recu(1) } }, enVoiture = { true }, horloge = { 1_000L }, autoradio = false)
            backgroundScope.launch { p.suis() }
            advanceTimeBy(10_000); runCurrent()
            assertNull(pont.gestes)
            assertEquals(0, envois)
        } finally { pont.gestes = avant }
    }
}
