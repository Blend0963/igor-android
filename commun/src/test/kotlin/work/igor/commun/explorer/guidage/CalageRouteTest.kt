package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Le calage de la position sur la route (conception GPS du 10 décembre, § 3). */
class CalageRouteTest {
    private val base = PointGeo(48.80, 2.30)

    /** Un point à [nord] mètres au nord et [est] mètres à l'est de [base]. */
    private fun ici(nord: Double, est: Double = 0.0) = Geodesie.projette(Geodesie.projette(base, 0.0, nord), 90.0, est)

    /** Une route droite vers le nord, décalée de [est] mètres, de -200 à 2 000 m. */
    private fun nordSud(id: String, est: Double, sens: Boolean = false) = RouteProche(id, listOf(ici(-200.0, est), ici(2000.0, est)), sens)

    private fun releve(nord: Double, est: Double = 0.0, cap: Double? = 0.0, v: Double = 14.0) =
        Releve(ici(nord, est), cap, v, 8.0, 0L)

    private val a = nordSud("A", 0.0)
    private val b = nordSud("B", 15.0)

    @Test fun `a pied, a l arret ou sans voiture la position reste brute`() {
        val r = releve(100.0, 5.0)
        val lent = CalageRoute.cale(r.copy(vitesse = 1.5), routes = listOf(a))
        assertFalse(lent.cale); assertEquals(r.point, lent.point); assertNull(lent.route)
        val pied = CalageRoute.cale(r, routes = listOf(a), enVoiture = false)
        assertFalse(pied.cale); assertEquals(r.point, pied.point)
        val vite = CalageRoute.cale(r, routes = listOf(a))
        assertTrue(vite.cale); assertEquals("A", vite.route)
        assertEquals(0.0, Geodesie.distance(vite.point, ici(100.0)), 0.5)
    }

    @Test fun `une route parallele a 15 m ne capte pas le repere`() {
        var e = EtatCalage()
        // Sur A, le GPS penche vers B de 5 m : A reste, toujours.
        repeat(10) { i ->
            val c = CalageRoute.cale(releve(100.0 + i * 15, 5.0), routes = listOf(a, b), avant = e)
            assertEquals("A", c.route); e = c.etat
        }
        // Même 7 m (B n'est plus proche que de 1 m) : A reste.
        repeat(5) { i ->
            val c = CalageRoute.cale(releve(300.0 + i * 15, 7.0), routes = listOf(a, b), avant = e)
            assertEquals("A", c.route); e = c.etat
        }
    }

    @Test fun `le bruit en zigzag ne fait pas changer de route`() {
        var e = CalageRoute.cale(releve(0.0), routes = listOf(a, b)).etat
        // Un relevé sur deux tout près de B (B plus proche de plus de 8 m), l'autre sur A.
        repeat(12) { i ->
            val est = if (i % 2 == 0) 12.5 else 1.0
            val c = CalageRoute.cale(releve(20.0 + i * 15, est), routes = listOf(a, b), avant = e)
            assertEquals("A", c.route); e = c.etat
        }
    }

    @Test fun `trois releves de suite nettement plus pres d une autre route font changer`() {
        var e = CalageRoute.cale(releve(0.0), routes = listOf(a, b)).etat
        val routes = mutableListOf<String?>()
        repeat(4) { i ->
            val c = CalageRoute.cale(releve(20.0 + i * 15, 13.0), routes = listOf(a, b), avant = e)
            routes += c.route; e = c.etat
        }
        assertEquals(listOf("A", "A", "B", "B"), routes)
    }

    @Test fun `vrai changement de route apres une bifurcation`() {
        // Une bretelle part de A à 500 m vers le nord-est (30°) : après la fourche, on la suit.
        val fourche = ici(500.0)
        val bretelle = RouteProche("bretelle", listOf(fourche, Geodesie.projette(fourche, 30.0, 1500.0)))
        var e = EtatCalage()
        val vus = mutableListOf<String?>()
        for (k in 0..14) {
            val d = k * 20.0
            val p = if (d <= 0) fourche else Geodesie.projette(fourche, 30.0, d)
            val c = CalageRoute.cale(Releve(p, 30.0, 14.0, 8.0, 0L), routes = listOf(a, bretelle), avant = e)
            vus += c.route; e = c.etat
        }
        assertEquals("bretelle", vus.last())
        // Et le cap affiché est celui de la bretelle.
        val dernier = CalageRoute.cale(Releve(Geodesie.projette(fourche, 30.0, 320.0), 30.0, 14.0, 8.0, 0L), routes = listOf(a, bretelle), avant = e)
        assertEquals(30.0, dernier.cap!!, 1.0)
    }

    @Test fun `la route actuelle trop loin ou a contre cap est quittee tout de suite`() {
        var e = CalageRoute.cale(releve(0.0), routes = listOf(a, b)).etat
        // A à 30 m (plus de 25 m) : B tout de suite, sans attendre trois relevés.
        val loin = CalageRoute.cale(releve(20.0, 30.0 + 15.0, cap = 0.0), routes = listOf(a, nordSud("C", 45.0)), avant = e)
        assertEquals("C", loin.route)
        // Une route est-ouest qui croise : le cap (90°) ne concorde plus avec A, on la prend.
        val croise = RouteProche("croise", listOf(ici(40.0, -300.0), ici(40.0, 300.0)))
        val c = CalageRoute.cale(releve(40.0, 3.0, cap = 90.0), routes = listOf(a, croise), avant = e)
        assertEquals("croise", c.route)
        assertEquals(90.0, c.cap!!, 1.0)
    }

    @Test fun `demi-tour sur l itineraire se cale sur la route et non plus sur l itineraire`() {
        val itin = listOf(ici(-200.0), ici(2000.0))
        var e = EtatCalage()
        val c1 = CalageRoute.cale(releve(100.0), itineraire = itin, routes = listOf(a), avant = e)
        assertEquals(CalageRoute.ITINERAIRE, c1.route); e = c1.etat
        // Demi-tour : cap 180, l'itinéraire va au nord (plus de 45°) ; la route, à double sens, est prise, cap au sud.
        val c2 = CalageRoute.cale(releve(90.0, cap = 180.0), itineraire = itin, routes = listOf(a), avant = e)
        assertEquals("A", c2.route)
        assertEquals(180.0, c2.cap!!, 1.0)
    }

    @Test fun `une route a sens unique ne se prend qu a son sens`() {
        val unique = nordSud("U", 0.0, sens = true)
        assertNull(CalageRoute.cale(releve(100.0, cap = 180.0), routes = listOf(unique)).route)
        assertEquals("U", CalageRoute.cale(releve(100.0, cap = 0.0), routes = listOf(unique)).route)
    }

    @Test fun `en guidage, l itineraire passe avant la route qui le double`() {
        val itin = listOf(ici(-200.0), ici(2000.0))
        val c = CalageRoute.cale(releve(100.0, 2.0), itineraire = itin, routes = listOf(nordSud("sous", 0.5)))
        assertEquals(CalageRoute.ITINERAIRE, c.route)
        // Revenu sur une route qui épouse l'itinéraire : l'itinéraire tout de suite.
        val e = EtatCalage(route = "sous")
        assertEquals(CalageRoute.ITINERAIRE, CalageRoute.cale(releve(120.0, 1.0), itineraire = itin, routes = listOf(nordSud("sous", 0.5)), avant = e).route)
    }

    @Test fun `en guidage, la parallele a 15 m prise pour de vrai n est pas l itineraire`() {
        val itin = listOf(ici(-200.0), ici(2000.0))
        var e = CalageRoute.cale(releve(0.0), itineraire = itin, routes = listOf(a, b)).etat
        val vus = mutableListOf<String?>()
        repeat(6) { i ->
            val c = CalageRoute.cale(releve(20.0 + i * 15, 15.0), itineraire = itin, routes = listOf(a, b), avant = e)
            vus += c.route; e = c.etat
        }
        assertEquals("B", vus.last())
        assertTrue(vus.count { it == "B" } >= 3)
    }

    @Test fun `plus aucune route autour, la position brute, puis le calage reprend`() {
        var e = CalageRoute.cale(releve(0.0), routes = listOf(a, b)).etat
        val perdu = CalageRoute.cale(releve(15.0, 3.0), routes = emptyList(), avant = e)
        assertFalse(perdu.cale); assertEquals(ici(15.0, 3.0), perdu.point); e = perdu.etat
        val revenu = CalageRoute.cale(releve(30.0, 3.0), routes = listOf(a, b), avant = e)
        assertEquals("A", revenu.route)
        // Une route au-delà de 40 m n'est pas candidate.
        assertNull(CalageRoute.cale(releve(30.0, 0.0), routes = listOf(nordSud("loin", 45.0))).route)
    }

    @Test fun `les routes de la voiture seulement`() {
        assertTrue(CalageRoute.pourLaVoiture("primary"))
        assertTrue(CalageRoute.pourLaVoiture("motorway_link"))
        assertFalse(CalageRoute.pourLaVoiture("path"))
        assertFalse(CalageRoute.pourLaVoiture("pedestrian"))
        assertFalse(CalageRoute.pourLaVoiture(null))
    }

    @Test fun `la ligne de la route retenue est rendue, dans le sens de la marche`() {
        val nord = CalageRoute.cale(releve(100.0, 4.0, cap = 0.0), routes = listOf(a))
        val l = nord.ligne!!
        assertTrue(l.first().lat < l.last().lat)
        val sud = CalageRoute.cale(releve(100.0, 4.0, cap = 180.0), routes = listOf(a))
        assertTrue(sud.ligne!!.first().lat > sud.ligne!!.last().lat)
        // Le point calé est sur la ligne.
        assertTrue(Geodesie.surLigne(nord.point, l)!!.distance < 0.5)
        // Brute : pas de ligne.
        assertNull(CalageRoute.cale(releve(100.0, 5.0).copy(vitesse = 1.0), routes = listOf(a)).ligne)
    }

    @Test fun `sur l itineraire, un morceau autour de la voiture seulement`() {
        val itin = (0..400).map { ici(it * 25.0) }
        val c = CalageRoute.cale(releve(5000.0, 3.0), itineraire = itin)
        val l = c.ligne!!
        val long = Geodesie.cumuls(l).last()
        assertTrue("morceau de $long m", long in 200.0..600.0)
        assertTrue(Geodesie.surLigne(c.point, l)!!.distance < 0.5)
    }

    @Test fun `the road query filter keeps exactly the car classes`() {
        val f = CalageRoute.FILTRE_VOITURE_JSON
        assertTrue(f.startsWith("""["match",["get","class"],["""))
        assertTrue(f.endsWith("""],true,false]"""))
        for (c in CalageRoute.CLASSES_VOITURE) assertTrue(c, "\"$c\"" in f)
        assertFalse("\"path\"" in f); assertFalse("\"pedestrian\"" in f)
        assertEquals(CalageRoute.CLASSES_VOITURE.size, Regex("\"[a-z_]+\"").findAll(f.substringAfter("],[")).count())
    }
}
