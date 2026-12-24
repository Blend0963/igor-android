package work.igor.commun.explorer.guidage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.TronconEtape
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.LimiteTroncon
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Portion

/** Le guidage : mesures, textes, choix, coût, pas à pas (seuils du site, gps-core.js et gps-guidance.js). */
class GuidageTest {
    private fun j(s: String): JsonObject = Json.parseToJsonElement(s).jsonObject

    /** Une route droite vers le nord, 31 points tous les 100 m environ (3 km). */
    private val trace = (0..30).map { PointGeo(48.80 + it * 0.0009, 2.30) }

    private fun route(
        etapes: List<Etape> = listOf(
            Etape(0.0, trace[10], "TURN_RIGHT", "Tournez à droite sur la Rue de Paris", "Rue de Paris", listOf("D 14"), "", "Pontoise, Cergy"),
            Etape(0.0, trace[11], "TURN_LEFT", "Tournez à gauche", "", emptyList(), "", ""),
            Etape(0.0, trace[30], "ARRIVE", "", "", emptyList(), "", ""),
        ),
        peages: List<Portion> = emptyList(),
        source: String = "tomtom",
    ) = Itineraire(trace, 3000.0, 300.0, 120.0, null, "car", source, etapes, emptyList(), peages = peages)

    private val dest = Destination(trace[30], "Pontoise", emptyList(), emptyList())
    private fun releve(i: Double, t: Long, v: Double = 14.0, decale: Double = 0.0) =
        Releve(PointGeo(48.80 + i * 0.0009, 2.30 + decale), 0.0, v, 10.0, t)

    // --- mesures ---
    @Test fun `distances and bearings are the site's`() {
        val a = PointGeo(48.80, 2.30); val b = PointGeo(48.8009, 2.30)
        assertEquals(100.1, Geodesie.distance(a, b), 0.5)
        assertEquals(0.0, Geodesie.cap(a, b), 0.01)
        assertEquals(90.0, Geodesie.cap(a, PointGeo(48.80, 2.31)), 0.1)
        val p = Geodesie.projette(a, 90.0, 1000.0)
        assertEquals(1000.0, Geodesie.distance(a, p), 1.0)
        val s = Geodesie.surLigne(PointGeo(48.8045, 2.3005), trace)!!
        assertEquals(36.7, s.distance, 1.0); assertEquals(5, s.segment)
        assertEquals(45.0, Geodesie.confiance(null, 25.0, 120.0, 45.0), 0.0)
        assertEquals(25.0, Geodesie.confiance(5.0, 25.0, 120.0, 45.0), 0.0)
        assertEquals(120.0, Geodesie.confiance(300.0, 25.0, 120.0, 45.0), 0.0)
        assertEquals(170.0, Geodesie.ecart(10.0, 200.0), 1e-9)
    }

    /** Le nom de la rue où l'on roule (croquis 200), sous la flèche : celle de la dernière manœuvre passée, jamais devinée. */
    @Test fun `la rue ou l'on roule est celle du dernier virage passe`() {
        val p = Parcours(route())
        assertEquals("", p.rue(500.0))
        assertEquals(trace[10], p.prochain(500.0)?.position)
        assertEquals("Rue de Paris", p.rue(p.virages[0].a + 1))
        // La manœuvre suivante mène à une rue sans nom : rien, plutôt que l'ancienne.
        assertEquals("", p.rue(p.virages[1].a + 1))
    }

    // --- textes ---
    @Test fun `guidance distances round as the site's`() {
        assertEquals("10 m", Manoeuvres.metres(3.0))
        assertEquals("40 m", Manoeuvres.metres(42.0))
        assertEquals("300 m", Manoeuvres.metres(310.0))
        assertEquals("1,2 km", Manoeuvres.metres(1240.0))
        assertEquals("1 km", Manoeuvres.metres(1000.0))
        assertEquals("14 km", Manoeuvres.metres(14_200.0))
        assertEquals("300 mètres", Manoeuvres.dite(310.0))
        assertEquals("1,2 kilomètres", Manoeuvres.dite(1240.0))
    }

    @Test fun `TomTom manoeuvres in French`() {
        fun e(m: String, t: String = "", sortie: String = "") = Etape(0.0, null, m, t, "", emptyList(), sortie, "")
        val c = Manoeuvres.deTomTom(e("TURN_RIGHT", "Tournez à droite sur la Rue de Paris"))
        assertEquals("Tournez à droite sur la Rue de Paris", c.texte); assertEquals("Tournez à droite", c.court); assertEquals("tourner-droite", c.picto)
        assertEquals("Au rond-point, prenez la 2e sortie", Manoeuvres.deTomTom(e("ROUNDABOUT_RIGHT", "x", "2")).court)
        assertEquals("rond-point", Manoeuvres.deTomTom(e("ROUNDABOUT_LEFT")).picto)
        // Sans phrase de TomTom : la manœuvre, pas « Continuez ».
        assertEquals("Tournez à droite", Manoeuvres.deTomTom(e("TURN_RIGHT")).texte)
        assertEquals("Prenez la sortie 12", Manoeuvres.deTomTom(e("MOTORWAY_EXIT_RIGHT", "x", "12")).court)
        assertEquals("Arrivée à destination", Manoeuvres.deTomTom(e("ARRIVE")).texte)
        assertEquals("arrivee-gauche", Manoeuvres.deTomTom(e("ARRIVE_LEFT")).picto)
        assertEquals("Faites demi-tour", Manoeuvres.deTomTom(e("MAKE_UTURN")).court)
        assertEquals("Restez à gauche", Manoeuvres.deTomTom(e("KEEP_LEFT")).court)
        assertEquals("Insérez-vous", Manoeuvres.deTomTom(e("ENTER_MOTORWAY")).court)
        assertEquals("Continuez", Manoeuvres.deTomTom(e("WHATEVER")).texte)
    }

    @Test fun `roundabout exits agree with « la sortie » (capture of 10 December)`() {
        fun e(t: String) = Etape(0.0, null, "ROUNDABOUT_RIGHT", t, "", emptyList(), "1", "")
        assertEquals("Au rond-point, prenez la première sortie sur Rue des Rattraits",
            Manoeuvres.deTomTom(e("Au rond-point, prenez la premier sortie sur Rue des Rattraits")).texte)
        assertEquals("Au rond-point, prenez la 1re sortie", Manoeuvres.deTomTom(e("Au rond-point, prenez la 1er sortie")).texte)
        assertEquals("Prenez la dernière sortie", Manoeuvres.deTomTom(e("Prenez la dernier sortie")).texte)
        assertEquals("Prenez la seconde sortie", Manoeuvres.deTomTom(e("Prenez la second sortie")).texte)
        // Ce qui est juste ne bouge pas : « deuxième », « 3e », « le premier carrefour », « la première ».
        for (t in listOf("Au rond-point, prenez la deuxième sortie", "Au rond-point, prenez la 3e sortie", "Au premier carrefour, tournez à droite",
            "Au rond-point, prenez la première sortie", "Prenez la sortie 1 vers le premier échangeur"))
            assertEquals(t, Manoeuvres.deTomTom(e(t)).texte)
        // Les phrases d'Igor : 1re, 2e… ; et la phrase courte de même.
        assertEquals("Au rond-point, prenez la 1re sortie", Manoeuvres.deTomTom(e("x")).court)
        assertEquals("la première sortie", Manoeuvres.accorde("la premier sortie"))
    }

    @Test fun `OSRM steps in French`() {
        assertEquals("Au rond-point, prenez la 1re sortie sur D 14", Manoeuvres.dOsrm("roundabout", "right", "D 14", 1).texte)
        assertEquals("Tournez à droite", Manoeuvres.dOsrm("turn", "right", "Rue de Paris").court)
        assertEquals("Tournez à droite sur Rue de Paris", Manoeuvres.dOsrm("turn", "right", "Rue de Paris").texte)
        assertEquals("Arrivée à destination, sur la gauche", Manoeuvres.dOsrm("arrive", "left", "").texte)
        assertEquals("Partez par A 99", Manoeuvres.dOsrm("depart", null, "A 99").texte)
        assertEquals("Restez à gauche sur A 6", Manoeuvres.dOsrm("fork", "slight left", "A 6").texte)
    }

    @Test fun `what the voice says, and the direction not said twice`() {
        val c = Consigne("Tournez à droite", "Tournez à droite", "arrow-right-top", direction = "Pontoise, Cergy")
        assertEquals("Dans 300 mètres, tournez à droite, direction Pontoise", Manoeuvres.annonce(c, 310.0, false))
        assertEquals("Tournez à droite, direction Pontoise", Manoeuvres.annonce(c, 20.0, true))
        assertEquals("direction Pontoise, Cergy", Manoeuvres.direction(c, "Tournez à droite"))
        assertEquals("direction Cergy", Manoeuvres.direction(c, "Sortie Pontoise"))
        assertEquals("a", Manoeuvres.ecusson("A 99")); assertEquals("d", Manoeuvres.ecusson("D14")); assertEquals("", Manoeuvres.ecusson("X"))
    }

    // --- la destination de l'autoradio ---
    @Test fun `the destination written for the head unit, and read back`() {
        val d = Destination(PointGeo(48.85, 2.35), "Maison", listOf(Destination(PointGeo(47.9, 1.9), "Total", emptyList(), emptyList())), listOf("motorways", "ferries"))
        val t = DestinationTexte.ecris(d)
        assertEquals("48.850000,2.350000;Maison|47.900000,1.900000;Total#mf", t)
        val r = DestinationTexte.lis(t)!!
        assertEquals("Maison", r.nom); assertEquals(1, r.etapes.size); assertEquals("Total", r.etapes[0].nom)
        assertEquals(listOf("motorways", "ferries"), r.eviter)
        assertEquals("destination", DestinationTexte.lis("48.1,2.2")!!.nom)
        assertNull(DestinationTexte.lis("rien")); assertNull(DestinationTexte.lis("95,2"))
        val long = DestinationTexte.ecris(d.copy(nom = "Un nom très long ".repeat(10)))
        assertTrue(long.length <= 120)
        assertFalse(DestinationTexte.ecris(d.copy(nom = "a|b;c#d")).substringBefore('|').contains('#'))
    }

    // --- lecture de l'itinéraire ---
    @Test fun `a route's stretches are read`() {
        val r = Lecture.itineraires(j("""{"enabled":true,"ok":true,"route":{"coords":[[2.3,48.8],[2.3,48.81],[2.3,48.82]],"distance":2200,"duration":200,"delay":0,
            "steps":[{"at":0,"loc":[2.3,48.81],"maneuver":"TURN_LEFT","text":"Tournez à gauche","road":"","refs":[],"exit":"","to":"","angle":-90,"junction":"REGULAR"}],
            "jams":[],"limits":[{"start":0,"end":1,"v":50},{"start":1,"end":2,"v":900}],"lanes":[{"start":0,"end":1,"lanes":[{"dirs":["STRAIGHT"],"follow":""},{"dirs":["LEFT"],"follow":"LEFT"}]}],
            "tolls":[[1,2]],"tunnels":[],"ferries":[],"lez":[[0,1]],"toll_eur":4.5}}""")).routes[0]
        assertEquals(1, r.limites.size); assertEquals(50, r.limites[0].kmh)
        assertEquals(listOf(Portion(1, 2)), r.peages); assertEquals(listOf(Portion(0, 1)), r.zfe)
        assertEquals("LEFT", r.voies[0].voies[1].suivre)
        assertEquals(-90.0, r.etapes[0].angle!!, 0.0)
        assertEquals(4.5, r.peageEur!!, 0.0)
    }

    // --- choix et coût ---
    @Test fun `the choices asked, the same way shown once`() {
        assertEquals(listOf("Le plus rapide", "Le plus court", "Sans autoroute", "Sans péage", "Sans ZFE"), Choix.demandes(emptyList()).map { it.libelle })
        val sansAuto = Choix.demandes(listOf("motorways"))
        assertEquals(listOf("Le plus rapide", "Le plus court", "Sans péage", "Sans ZFE"), sansAuto.map { it.libelle })
        assertEquals(listOf("motorways", "tollRoads"), sansAuto[2].evite)
        val a = route(); val b = a.copy(distanceM = 3010.0, dureeS = 320.0); val c = a.copy(distanceM = 5000.0, dureeS = 600.0)
        val o = Choix.options(Choix.demandes(emptyList()), listOf(a, b, null, c, null))
        assertEquals(listOf("Le plus rapide", "Sans péage"), o.map { it.libelle })
    }

    @Test fun `the cost, fuel and tolls, unknown kept unknown, an estimate marked`() {
        val r = route().copy(distanceM = 100_000.0)
        val c = Choix.cout(r, 1.80)!!
        assertEquals(6.5, c.litres, 1e-9); assertEquals(11.7, c.carburant!!, 1e-9); assertEquals(0.0, c.peage!!, 0.0); assertEquals(11.7, c.total!!, 1e-9)
        assertNull(Choix.cout(r, null)!!.total)
        val p = Choix.cout(route(peages = listOf(Portion(0, 30))), 1.8)!!
        assertTrue(p.estime); assertEquals(0.5, p.peage!!, 0.0)
        assertEquals(4.5, Choix.cout(r.copy(peageEur = 4.5, peages = listOf(Portion(0, 3))), 1.8)!!.peage!!, 0.0)
        assertNull(Choix.cout(r.copy(mode = "pedestrian"), 1.8))
        assertEquals("sans péage + gazole 11,70 € = 11,70 €", Choix.texteCout(c, c))
        assertEquals("péage ≈ 0,50 € + gazole 0,35 € = ≈ 0,85 € (−10,85 €)", Choix.texteCout(p, c))
        assertEquals(1.8, Choix.prixMoyen(listOf(1.7, 1.9, 0.0))!!, 1e-9)
    }

    // --- le pas à pas ---
    @Test fun `the next turn, its distance, the voice at 450, 130 and 40 m (stages)`() {
        val g = Guide(Parcours(route()), dest, 0)
        val t0 = g.avance(releve(4.0, 10_000))
        assertEquals("tourner-droite", t0.bandeau!!.picto)
        assertEquals("600 m", t0.bandeau!!.distance)
        // La distance exacte que le bandeau arrondit, pour le décompte au mètre (croquis 176).
        assertEquals(600.0, t0.metresBandeau!!, 3.0)
        assertEquals("${kotlin.math.floor(t0.metresBandeau!!).toInt()} m", DistanceFluide.texte(t0.metresBandeau!!))
        assertEquals("Tournez à droite", t0.bandeau!!.texte)  // de loin : l'action seule
        assertTrue(t0.annonces.isEmpty())
        val t1 = g.avance(releve(6.0, 20_000, v = 20.0))  // 400 m, à 72 km/h : 25 s de route
        assertEquals("Tournez à droite sur la Rue de Paris", t1.bandeau!!.texte)  // le virage vient : la rue, les panneaux
        assertEquals("direction Pontoise, Cergy", t1.bandeau!!.direction)
        assertEquals(listOf("D 14"), t1.bandeau!!.numeros)
        assertEquals("puis tournez à gauche · 100 m", t1.bandeau!!.puis)
        assertEquals(listOf("Dans 400 mètres, tournez à droite sur la Rue de Paris, direction Pontoise"), t1.annonces.map { it.texte })
        assertTrue(g.avance(releve(6.2, 21_000)).annonces.isEmpty())  // dit une fois par étage
        assertEquals(1, g.avance(releve(9.0, 30_000)).annonces.size)
        val t3 = g.avance(releve(9.7, 32_000))
        assertEquals("Tournez à droite sur la Rue de Paris, direction Pontoise", t3.annonces.single().texte)
        assertEquals(SorteAnnonce.VIRAGE, t3.annonces.single().sorte)
    }

    @Test fun `cale trois releves de suite sur une autre route que l itineraire, le recalcul sans attendre la marge`() {
        val g = Guide(Parcours(route()), dest, 0)
        g.calculeA = 0
        // 15 m à côté (sous la marge de 25 m) : le guidage seul n'y voit rien ; le calage dit « une autre route ».
        assertFalse(Evenement.RECALCUL in g.avance(releve(5.0, 10_000, decale = 0.0002), routeCalee = "parallele").evenements)
        assertFalse(Evenement.RECALCUL in g.avance(releve(5.1, 10_001, decale = 0.0002), routeCalee = "parallele").evenements)
        val t = g.avance(releve(5.2, 10_002, decale = 0.0002), routeCalee = "parallele")
        assertTrue(Evenement.RECALCUL in t.evenements)
        // Revenu sur l'itinéraire entre deux : le compte repart.
        val h = Guide(Parcours(route()), dest, 0).also { it.calculeA = 0 }
        for ((i, r) in listOf("x", "x", CalageRoute.ITINERAIRE, "x", "x").withIndex())
            assertFalse(Evenement.RECALCUL in h.avance(releve(5.0 + i * 0.1, 10_000L + i, decale = 0.0002), routeCalee = r).evenements)
        // Sans calage (null : à pied, à l'arrêt) : rien ne change.
        val k = Guide(Parcours(route()), dest, 0).also { it.calculeA = 0 }
        repeat(5) { assertFalse(Evenement.RECALCUL in k.avance(releve(5.0 + it * 0.1, 10_000L + it, decale = 0.0002), routeCalee = null).evenements) }
        // Juste après un calcul : on attend aussi.
        val m = Guide(Parcours(route()), dest, 0).also { it.calculeA = 30_000 }
        repeat(5) { assertFalse(Evenement.RECALCUL in m.avance(releve(5.0 + it * 0.1, 31_000L + it, decale = 0.0002), routeCalee = "x").evenements) }
    }

    @Test fun `remaining distance, time and arrival hour`() {
        val g = Guide(Parcours(route()), dest, 0)
        val r = g.avance(releve(15.0, 1_000_000)).restant!!
        assertEquals(1500.0, r.metres, 10.0)
        assertEquals(150.0, r.secondes, 1.0)
        assertEquals(1_150_000.0, r.arriveeMs.toDouble(), 1000.0)
        assertEquals(2, r.bouchonsMin)
    }

    @Test fun `off the route for five fixes while driving gives a new route, not within 8 s of the last`() {
        val g = Guide(Parcours(route()), dest, 0)
        g.calculeA = 0
        repeat(4) { assertFalse(Evenement.RECALCUL in g.avance(releve(5.0, 10_000L + it, decale = 0.002)).evenements) }
        val t = g.avance(releve(5.0, 10_005, decale = 0.002))
        assertTrue(Evenement.RECALCUL in t.evenements)
        assertEquals("Nouvel itinéraire", t.annonces.single().texte)
        // Arrêté (feu rouge, parking) : jamais hors route.
        val h = Guide(Parcours(route()), dest, 0)
        repeat(8) { assertFalse(Evenement.RECALCUL in h.avance(releve(5.0, 20_000L + it, v = 0.5, decale = 0.002)).evenements) }
        // Juste après un calcul : on attend.
        val k = Guide(Parcours(route()), dest, 0).also { it.calculeA = 30_000 }
        repeat(6) { assertFalse(Evenement.RECALCUL in k.avance(releve(5.0, 31_000L + it, decale = 0.002)).evenements) }
    }

    @Test fun `a stop reached at 50 m, the arrival at 30 m, said once`() {
        val etape = Destination(trace[15], "Boulangerie", emptyList(), emptyList())
        val g = Guide(Parcours(route()), dest.copy(etapes = listOf(etape)), 0)
        val e = g.avance(releve(15.3, 1000))
        assertTrue(Evenement.ETAPE_ATTEINTE in e.evenements)
        assertEquals("Vous êtes arrivé à l'étape : Boulangerie", e.annonces.single().texte)
        val h = Guide(Parcours(route()), dest, 0)
        val a = h.avance(releve(29.8, 2000))
        assertTrue(Evenement.ARRIVEE in a.evenements); assertEquals("Vous êtes arrivé : Pontoise", a.bandeau!!.texte)
        assertTrue(h.avance(releve(29.9, 3000)).evenements.isEmpty())
    }

    @Test fun `the stop's hour comes before the arrival's`() {
        val etape = Destination(trace[20], "Boulangerie", emptyList(), emptyList())
        val g = Guide(Parcours(route()), dest.copy(etapes = listOf(etape)), 0)
        val r = g.avance(releve(10.0, 0)).restant!!
        assertEquals("Boulangerie", r.etape!!.first)
        assertEquals(100_000.0, r.etape!!.second.toDouble(), 1500.0)
    }

    @Test fun `the stop's hour comes from the router's legs, not the share of the whole trip`() {
        // 1 km de ville en 4 min jusqu'à l'étape, puis 2 km en 1 min : au prorata, on dirait 1 min 40 (retour du 18 déc. 2026).
        val etape = Destination(trace[10], "Boulangerie", emptyList(), emptyList())
        val it = route().copy(troncons = listOf(TronconEtape(1000.0, 240.0), TronconEtape(2000.0, 60.0)))
        val g = Guide(Parcours(it), dest.copy(etapes = listOf(etape)), 0)
        assertEquals(240_000.0, g.avance(releve(0.0, 0)).restant!!.etape!!.second.toDouble(), 3000.0)
        assertEquals(10_000L + 120_000.0, g.avance(releve(5.0, 10_000)).restant!!.etape!!.second.toDouble(), 3000.0)
        // Des tronçons qui ne vont pas avec les étapes (un seul) : le prorata d'avant.
        val h = Guide(Parcours(route().copy(troncons = listOf(TronconEtape(3000.0, 300.0)))), dest.copy(etapes = listOf(etape)), 0)
        assertEquals(100_000.0, h.avance(releve(0.0, 0)).restant!!.etape!!.second.toDouble(), 3000.0)
    }

    @Test fun `a toll within 2 km is said once, car parks at 1,2 km, the pause after 1 h 50, the traffic again after 3 min`() {
        val g = Guide(Parcours(route(peages = listOf(Portion(25, 28)))), dest, 0)
        assertTrue(g.avance(releve(1.0, 1000)).messages.isEmpty())
        val t = g.avance(releve(6.0, 2000))
        assertEquals(listOf("Péage · dans 1,9 km"), t.messages)
        assertEquals("Péage dans 1,9 kilomètres", t.annonces.first { it.sorte == SorteAnnonce.ALERTE }.texte)
        assertTrue(g.avance(releve(7.0, 3000)).messages.isEmpty())
        assertTrue(Evenement.PARKINGS in g.avance(releve(19.0, 4000)).evenements)
        assertFalse(Evenement.PARKINGS in g.avance(releve(20.0, 5000)).evenements)
        assertTrue(Evenement.RAFRAICHIR in g.avance(releve(20.5, 181_000)).evenements)
        assertTrue(Evenement.PAUSE in g.avance(releve(21.0, 110 * 60_000L)).evenements)
        assertFalse(Evenement.PAUSE in g.avance(releve(21.2, 111 * 60_000L)).evenements)
    }

    @Test fun `the route's limit, else TomTom's, over by more than 3`() {
        val r = route().copy(limites = listOf(work.igor.commun.explorer.LimiteTroncon(0, 15, 50)))
        val g = Guide(Parcours(r), dest, 0)
        assertEquals(50, g.avance(releve(5.0, 0)).limiteRoute)
        assertNull(g.avance(releve(20.0, 1000)).limiteRoute)
        val l = Limiteur()
        val p = trace[3]
        assertTrue(l.doitDemander(0, p)); assertFalse(l.doitDemander(4_000, p))
        l.recois(70, p)
        assertFalse(l.doitDemander(20_000, p))  // la même route : gardée
        assertEquals(Limitation(50, "route", false), l.limitation(50, true, p, 50 / 3.6))
        assertEquals(Limitation(70, "tomtom", true), l.limitation(50, false, p, 74 / 3.6))
        assertEquals(Limitation(null, "", false), l.limitation(null, true, trace[30], 90 / 3.6))
        val cap = Limiteur(plafond = 2)
        assertTrue(cap.doitDemander(0, trace[0])); assertTrue(cap.doitDemander(20_000, trace[10])); assertFalse(cap.doitDemander(40_000, trace[20]))
    }

    @Test fun `the limit follows the road live - every 5 s, after 150 m, kept 500 m, asked again at once when far too fast`() {
        val a = PointGeo(48.80, 2.30)
        val l = Limiteur()
        assertTrue(l.doitDemander(0, a))
        l.recois(90, a)
        val apres100 = Geodesie.projette(a, 0.0, 100.0)
        val apres200 = Geodesie.projette(a, 0.0, 200.0)
        assertFalse(l.doitDemander(6_000, apres100, 85 / 3.6)) // 100 m, à la bonne vitesse : gardée
        assertTrue(l.doitDemander(6_000, apres100, 125 / 3.6)) // 125 sous un 90 gardé : périmée, redemandée
        l.recois(130, apres100)
        assertFalse(l.doitDemander(8_000, apres200, 125 / 3.6)) // moins de 5 s
        assertTrue(l.doitDemander(12_000, Geodesie.projette(a, 0.0, 300.0), 125 / 3.6)) // 200 m plus loin
        assertEquals(130, l.limitation(null, false, Geodesie.projette(a, 0.0, 550.0), 0.0).kmh)
        assertNull(l.limitation(null, false, Geodesie.projette(a, 0.0, 700.0), 0.0).kmh) // plus de 500 m : oubliée
    }

    @Test fun `le radar dit la limite de la route ou il est, pas de celle ou l'on roule`() {
        // 130 jusqu'à 900 m, puis 110 : le radar est à 1,2 km.
        val sans = route()
        val p = Parcours(sans.copy(limites = listOf(LimiteTroncon(0, 9, 130), LimiteTroncon(9, 15, 110))))
        val fixe = Radar("a", PointGeo(48.80 + 12 * 0.0009, 2.3001), "Radar fixe", false)
        val a = Radars.devant(p, 300.0, listOf(fixe), 36.0)!!
        assertEquals(130, p.limiteA(300.0)); assertEquals(110, a.limite); assertEquals("Radar fixe · 110", a.titre)
        assertTrue(a.voix.endsWith("limité à 110")); assertFalse(a.respecte)
        assertNull(LimitesRadars().aDemander(p, 300.0, listOf(fixe), 0))
        // L'itinéraire se tait : rien d'inventé, et la limite est demandée au point du radar, une fois.
        val q = Parcours(sans); val l = LimitesRadars(); val feu = fixe.copy(id = "f", position = PointGeo(48.80 + 6 * 0.0009, 2.3001), sansVitesse = true)
        assertNull(Radars.devant(q, 300.0, listOf(fixe), 36.0, l)!!.limite)
        assertEquals(fixe.position, l.aDemander(q, 300.0, listOf(feu, fixe), 0)!!.first)
        assertNull(l.aDemander(q, 300.0, listOf(feu, fixe), 1_000)); assertNotNull(l.aDemander(q, 300.0, listOf(feu, fixe), 6_000)) // un échec : redemandée
        l.recois(110, fixe.position)
        assertEquals(110, Radars.devant(q, 300.0, listOf(fixe), 36.0, l)!!.limite); assertEquals("Radar fixe · 110", l.nom(q, fixe, 1_200.0))
        assertNull(l.aDemander(q, 300.0, listOf(feu, fixe), 60_000)); assertNull(l.de(q, feu, 600.0))
    }

    @Test fun `a camera on the way ahead, within 500 m (1 km above 90 km h)`() {
        val p = Parcours(route())
        val radars = listOf(Radar("a", PointGeo(48.80 + 12 * 0.0009, 2.3001), "Radar fixe", false), Radar("b", PointGeo(48.80 + 8 * 0.0009, 2.32), "Loin", false))
        val l = LimitesRadars().apply { recois(50, radars[0].position) }
        assertNull(Radars.devant(p, 0.0, radars, 14.0, l))  // 1,2 km : trop loin à 50 km/h
        val a = Radars.devant(p, 800.0, radars, 14.0, l)!!
        assertEquals("Radar fixe · 50", a.titre)
        assertEquals("Radar fixe à 400 mètres, limité à 50", a.voix)
        assertTrue(a.respecte)
        assertNotNull(Radars.devant(p, 300.0, radars, 30.0, l))  // 900 m à 108 km/h
        assertNull(Radars.devant(p, 1300.0, radars, 14.0, l))  // derrière
        assertNull(Radars.devant(p, 800.0, radars, 1.0, l))  // à l'arrêt
        assertFalse(Radars.devant(p, 800.0, radars, 20.0, l)!!.respecte)
    }

    @Test fun `the bar's marks, from here to the arrival`() {
        val g = Guide(Parcours(route(peages = listOf(Portion(20, 22)))), dest, 0)
        val m = g.reperes(1000.0, listOf(Radar("a", trace[15], "Radar", false)), listOf(StationTrajet(trace[25], "Total", 1.79, null)))
        assertEquals(listOf("radar", "peage", "carburant"), m.map { it.sorte })
        assertEquals(0.25, m[0].part, 0.01)
    }

    // --- voix ---
    @Test fun `the voice modes`() {
        assertEquals(ModeVoix.ALERTES, ModeVoix.TOUT.suivant()); assertEquals(ModeVoix.TOUT, ModeVoix.MUET.suivant())
        assertTrue(ModeVoix.TOUT.dit(SorteAnnonce.VIRAGE)); assertFalse(ModeVoix.ALERTES.dit(SorteAnnonce.VIRAGE)); assertTrue(ModeVoix.ALERTES.dit(SorteAnnonce.ALERTE))
        assertFalse(ModeVoix.MUET.dit(SorteAnnonce.ALERTE))
        assertEquals(ModeVoix.ALERTES, ModeVoix.lis("alerts")); assertEquals(ModeVoix.TOUT, ModeVoix.lis(null))
    }

    // --- météo ---
    @Test fun `the weather along, points at their hour, zones joined`() {
        val p = Parcours(route().copy(trace = (0..100).map { PointGeo(48.0 + it * 0.009, 2.3) }, dureeS = 4000.0))
        val (pts, ds) = MeteoDuTrajet.points(p, 0.0, 1000.0)
        assertEquals(4, pts.size)
        assertEquals(1000.0, pts[0][2], 0.1); assertEquals(5000.0, pts[3][2], 1.0)
        fun m(k: String?) = MeteoPoint(PointGeo(48.0, 2.3), 1_700_000_000, 8.0, "Pluie", k, if (k == null) "" else "Pluie", "allumez vos feux, ralentissez", 3.0, null, null)
        val z = MeteoDuTrajet.zones(p, 0.0, ds, listOf(m(null), m("rain"), m("rain"), m(null)))
        assertEquals(1, z.zones.size); assertEquals("rain", z.pire()!!.sorte)
        assertTrue(MeteoDuTrajet.texte(z) { "15:20" }.startsWith("Pluie sur "))
        assertTrue(MeteoDuTrajet.texte(z) { "15:20" }.endsWith("arrivée 8 °C pluie"))
        val g = Guide(p, Destination(p.trace.last(), "Loin", emptyList(), emptyList()), 0).also { it.meteo = z }
        val dit = g.avance(Releve(p.trace[10], 0.0, 30.0, 5.0, 1000)).annonces
        assertTrue(dit.any { it.texte.startsWith("Pluie dans ") && it.texte.endsWith(". allumez vos feux.") })
    }

    @Test fun `along the route, the weather, the cameras, the stations, the car parks are read`() {
        val l = LectureGuidage.leLong(j("""{"ok":true,"cameras":[{"lat":48.8,"lon":2.3,"what":"Radar fixe","along_m":12}],"fuel":[{"lat":48.9,"lon":2.4,"brand":"Total","gazole":1.789,"along_m":3000},{"lat":99,"lon":2}]}"""))!!
        assertEquals("Radar fixe", l.radars[0].quoi); assertEquals(1, l.stations.size); assertEquals(1.789, l.stations[0].gazole, 0.0)
        assertNull(LectureGuidage.leLong(j("""{"ok":false}""")))
        val w = LectureGuidage.meteo(j("""{"enabled":true,"points":[{"lat":48,"lon":2,"eta":1700000000,"ok":true,"weather":{"temp":4.5,"text":"Neige"},"hazard":{"kind":"snow","label":"Neige","advice":"équipements"}}]}"""))!!
        assertEquals("snow", w[0].danger); assertEquals(4.5, w[0].temperature!!, 0.0)
        assertNull(LectureGuidage.meteo(j("""{"enabled":false}""")))
        val r = LectureGuidage.radars(j("""{"ok":true,"cameras":[{"id":"x","lat":48,"lon":2,"what":"Feu rouge","kind":"feux"},{"lat":48,"lon":2}]}"""))
        assertTrue(r[0].sansVitesse); assertEquals("Radar", r[1].quoi)
        assertEquals(70, LectureGuidage.limite(j("""{"enabled":true,"ok":true,"limit":70}"""))); assertNull(LectureGuidage.limite(j("""{"enabled":false}""")))
        assertEquals("Parking", LectureGuidage.parkings(j("""{"enabled":true,"ok":true,"parkings":[{"name":"","lat":48,"lon":2}]}"""))[0].nom)
        val pr = LectureGuidage.stationsPrix(j("""{"ok":true,"stations":[{"id":"1","lat":48,"lon":2,"brand":"Esso","prices":{"gazole":1.8,"e10":"x"},"rupture":{"sp98":"temporaire"}}]}"""))!!
        assertEquals(mapOf("gazole" to 1.8), pr[0].prix); assertEquals("temporaire", pr[0].ruptures["sp98"])
        assertEquals(3, LectureGuidage.stationsProches(j("""{"ok":true,"places":[{"name":"Total","lat":48,"lon":2,"detour_min":3}]}"""))!![0].detourMin)
    }

    // --- stations ---
    @Test fun `stations sorted on the way, nearest or cheapest, the cheapest marked`() {
        val ici = trace[0]
        val a = StationService("a", trace[5], "A", "", prix = mapOf("gazole" to 1.90))
        val b = StationService("b", PointGeo(48.80, 2.31), "B", "", prix = mapOf("gazole" to 1.70))
        val c = StationService("c", trace[20], "C", "", ruptures = mapOf("gazole" to "temporaire"))
        val p = Parcours(route())
        val surTrajet = { q: PointGeo -> p.aLongDe(q, 400.0) }
        assertEquals(listOf("a", "c", "b"), Stations.lignes(listOf(a, b, c), null, ici, Carburant.GAZOLE, TriStations.TRAJET, surTrajet).map { it.station.id })
        assertEquals(listOf("a", "b", "c"), Stations.lignes(listOf(a, b, c), null, ici, Carburant.GAZOLE, TriStations.PROCHES, surTrajet).map { it.station.id })
        val prix = Stations.lignes(listOf(a, b, c), null, ici, Carburant.GAZOLE, TriStations.PRIX, surTrajet)
        assertEquals(listOf("b", "a", "c"), prix.map { it.station.id })
        assertTrue(prix[0].moinsChere); assertEquals("1,700 €", prix[0].prixTexte); assertEquals("rupture", prix[2].prixTexte)
        assertTrue(prix[1].detail.startsWith("sur le trajet · 500 m"))
        // Une station d'OpenStreetMap sans prix : ceux de la station du ministère à moins de 500 m.
        val osm = StationService("o", PointGeo(48.8001, 2.31), "Total", "Total")
        assertEquals(1.70, Stations.lignes(listOf(osm), listOf(b), ici, Carburant.GAZOLE, TriStations.PROCHES, surTrajet)[0].prix!!, 0.0)
        // Sans OpenStreetMap : les stations du ministère qui disent quelque chose, sur le trajet d'abord.
        assertEquals(listOf("a", "c", "b"), Stations.liste(null, listOf(b, c, a, StationService("vide", ici, "V", "")), ici, surTrajet).map { it.id })
        assertEquals(Carburant.E10, Carburant.GAZOLE.suivant()); assertEquals(Carburant.SP98, Carburant.lis("sp98"))
    }

    // --- partir à l'heure ---
    @Test fun `leave on time, from 90 min before to 20 min after`() {
        val d = LectureGuidage.prochainDepart("2026-12-03T19:35:00+01:00",
            j("""{"latitude":48.9,"longitude":2.2,"summary":"Dîner chez Paul","location":"","start":"2026-12-03T20:00:00+01:00","travel_min":20,"mode":"car"}"""))!!
        val depart = java.time.OffsetDateTime.parse("2026-12-03T19:35:00+01:00").toInstant().toEpochMilli()
        val h = { t: Long -> java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneOffset.ofHours(1)).let { "%d h %02d".format(it.hour, it.minute) } }
        assertEquals("Dîner chez Paul à 20 h 00", d.titre(h))
        assertEquals("Partir dans 25 min, à 19 h 35 · 20 min de route", d.detail(depart - 25 * 60_000, h))
        assertEquals("Partez maintenant · 20 min de route", d.detail(depart + 60_000, h))
        assertTrue(d.visible(depart - 90 * 60_000)); assertFalse(d.visible(depart - 91 * 60_000)); assertFalse(d.visible(depart + 21 * 60_000))
        assertTrue(d.urgent(depart - 5 * 60_000))
        assertNull(LectureGuidage.prochainDepart("unknown", j("""{"latitude":48.9,"longitude":2.2}""")))
        assertNull(LectureGuidage.prochainDepart("2026-12-03T19:35:00+01:00", j("""{"summary":"x"}""")))
    }
}
