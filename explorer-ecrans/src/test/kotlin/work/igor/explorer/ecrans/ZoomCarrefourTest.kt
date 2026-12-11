package work.igor.explorer.ecrans

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.guidage.GenreManoeuvre
import work.igor.commun.guidage.SorteJonction
import work.igor.explorer.ecrans.carte.CadrageJonction
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.ZoomJonction
import work.igor.explorer.ecrans.etat.EtatCarte
import work.igor.explorer.ecrans.etat.JonctionsDuGuidage
import work.igor.explorer.ecrans.etat.ManoeuvresDuParcours

/** Un trajet tout droit vers le nord, un point tous les 100 m. Valeurs neutres, inventées. */
private const val LAT0 = 48.80
private const val LON = 2.30
private const val PAS = 0.0008993

private fun pt(i: Double) = PointGeo(LAT0 + i * PAS, LON)

private fun itineraire(etapes: String): Itineraire {
    val pts = (0 until 41).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
    val t = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":4000,"duration":300,"mode":"car","steps":[$etapes]}]}"""
    return Lecture.itineraires(Json.parseToJsonElement(t)).routes.single()
}

private fun pas(a: Int, manoeuvre: String, plus: String = "") = """{"at":$a,"loc":[$LON,${LAT0 + a / 100.0 * PAS}],"maneuver":"$manoeuvre"$plus}"""

class ZoomCarrefourTest {
    private fun kmh(v: Double) = v / 3.6

    @Test fun `the manoeuvres as the window sees them`() {
        val r = itineraire(listOf(
            pas(500, "STRAIGHT", ""","refs":["A 99"]"""), pas(1000, "MOTORWAY_EXIT_RIGHT", ""","text":"Prenez la sortie 14""""),
            pas(1300, "ROUNDABOUT_RIGHT", ""","exit":"3""""), pas(2000, "TURN_LEFT"), pas(2500, "BEAR_RIGHT"), pas(4000, "ARRIVE"),
        ).joinToString(","))
        val l = ManoeuvresDuParcours(Parcours(r)).liste
        assertEquals(listOf(GenreManoeuvre.TOUT_DROIT, GenreManoeuvre.SORTIE, GenreManoeuvre.ROND_POINT, GenreManoeuvre.CARREFOUR, GenreManoeuvre.CARREFOUR, GenreManoeuvre.ARRIVEE), l.map { it.genre })
        // La patte d'oie : deux branches à moins de 35°. Le virage à gauche : 90°.
        assertEquals(30.0, l[4].ecartBranches!!, 0.01)
        assertEquals(90.0, l[3].ecartBranches!!, 0.01)
        assertTrue(l[2].anneau > 0)
    }

    @Test fun `the zoom - centre on the ring, arrival heading, only tightens, back after the exit`() {
        val r = itineraire(pas(1000, "ROUNDABOUT_RIGHT", ""","exit":"2"""") + "," + pas(4000, "ARRIVE"))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        fun va(i: Double, v: Double = kmh(50.0), t: Long = 0) = j.avance(p, i * 100, v, true, null, pt(i), true, null, t)
        assertNull(va(7.0).zoom)
        val z = va(8.1, t = 1_000).zoom!!
        // Centre : entre l'entrée et la sortie de l'anneau ; cap d'arrivée : le nord.
        assertEquals(LAT0 + 10.25 * PAS, z.jonction.lat, PAS * 0.05); assertEquals(LON, z.jonction.lon, 1e-9)
        assertEquals(0.0, z.cap, 0.5)
        // Cadré (CadrageJonction) : 200 m avant, large (la voiture en bas de la zone, la jonction au milieu).
        assertTrue("${z.zoom}", z.zoom in CadrageJonction.ZOOM_MIN_VILLE..16.5)
        assertEquals(1_000, z.depuis)
        // Il se resserre en approchant, jusqu'à 17,5 au plus ; ralentir ou reculer dans le cadre ne le desserre pas.
        val z2 = va(9.6, t = 5_000).zoom!!
        assertTrue(z2.zoom > z.zoom); assertTrue(z2.zoom <= CadrageJonction.ZOOM_MAX)
        assertEquals(z.jonction, z2.jonction); assertEquals(1_000, z2.depuis)
        assertEquals(z2.zoom, va(9.5, kmh(10.0), t = 6_000).zoom!!.zoom, 1e-9)
        val z3 = va(10.2, kmh(20.0), t = 8_000).zoom!!
        assertTrue(z3.zoom >= z2.zoom && z3.zoom <= CadrageJonction.ZOOM_MAX)
        assertNull(va(11.0, t = 12_000).zoom)
    }

    @Test fun `motorway zoom stays between 14,5 and 17,5, chained to the roundabout without going back`() {
        val r = itineraire(listOf(
            pas(500, "STRAIGHT", ""","refs":["A 99"]"""), pas(2000, "MOTORWAY_EXIT_RIGHT", ""","text":"Prenez la sortie 14""""),
            pas(2250, "ROUNDABOUT_RIGHT", ""","exit":"1""""), pas(4000, "ARRIVE"),
        ).joinToString(","))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        fun va(i: Double, v: Double, t: Long) = j.avance(p, i * 100, v, true, null, pt(i), true, null, t)
        assertNull(va(15.0, kmh(120.0), 0).zoom)
        val z = va(16.2, kmh(120.0), 1_000).zoom!!
        assertTrue(z.autoroute); assertTrue(z.zoom in CadrageJonction.ZOOM_MIN_AUTOROUTE..15.5)
        assertTrue(va(19.9, kmh(90.0), 10_000).zoom!!.zoom in 16.5..CadrageJonction.ZOOM_MAX)
        // 40 m après le nez : le rond-point est à 250 m, on y glisse sans repasser par la 3D.
        val e = va(20.45, kmh(60.0), 12_000)
        assertEquals(SorteJonction.ROND_POINT, e.jonction!!.sorte); assertTrue(e.jonction!!.enchainee)
        val g = e.zoom!!
        assertFalse(g.autoroute); assertTrue(g.enchainee); assertEquals(2250.0, g.cle, 15.0); assertEquals(12_000, g.depuis)
    }

    @Test fun `no zoom off the route, for what only the car radio shows, setting off, chip touched for this junction`() {
        val r = itineraire(pas(1000, "ROUNDABOUT_RIGHT") + "," + pas(2000, "ENTRANCE_RAMP") + "," + pas(4000, "ARRIVE"))
        val p = Parcours(r)
        val j = JonctionsDuGuidage()
        assertNotNull(j.avance(p, 850.0, kmh(30.0), true, null, pt(8.5), true, null, 0).zoom)
        // Hors itinéraire : ni fenêtre, ni zoom.
        j.avance(p, 860.0, kmh(30.0), false, null, pt(8.6), true, null, 1_000).let { assertNull(it.jonction); assertNull(it.zoom) }
        // Le réglage coupé : la fenêtre reste (l'autoradio), pas le zoom.
        j.avance(p, 870.0, kmh(30.0), true, null, pt(8.7), false, null, 2_000).let { assertNotNull(it.jonction); assertNull(it.zoom) }
        // La puce touchée pour ce rond-point.
        val cle = j.avance(p, 880.0, kmh(30.0), true, null, pt(8.8), true, null, 3_000).zoom!!.cle
        assertNull(j.avance(p, 890.0, kmh(30.0), true, null, pt(8.9), true, cle, 4_000).zoom)
        // L'insertion : la vue de l'autoradio seulement.
        j.avance(p, 1850.0, kmh(90.0), true, null, pt(18.5), true, null, 30_000).let {
            assertEquals(SorteJonction.AUTORADIO_SEUL, it.jonction!!.sorte); assertNull(it.zoom)
        }
    }

    @Test fun `the map state - the chip, the setting kept, the pins hidden during the zoom`() {
        var garde: ReglagesCarte? = null
        val c = EtatCarte(ReglagesCarte()) { garde = it }
        assertNull(c.zoomJonction.value)
        assertEquals(ReglagesCarte(), ReglagesCarte.lis(ReglagesCarte().enTexte()))
        assertFalse(ReglagesCarte().enTexte().contains("carrefour"))
        c.zoomCarrefour(false)
        assertFalse(garde!!.zoomCarrefour)
        assertFalse(ReglagesCarte.lis(garde!!.enTexte()).zoomCarrefour)
        c.zoomCarrefour(true)
        assertTrue(ReglagesCarte.lis(garde!!.enTexte()).zoomCarrefour)
        c.refuseZoomJonction()
        assertNull(c.jonctionRefusee)
        // Les alertes, les radars, l'arrivée et la voiture restent ; les lieux se cachent.
        val m = ZoomJonction.COUCHES_MASQUEES
        for (k in listOf(Couche.ALERTES, Couche.RADARS, Couche.DESTINATION, Couche.VOITURE, Couche.ITINERAIRE)) assertFalse(k.name, k in m)
        for (k in listOf(Couche.LIEUX, Couche.LIEUX_IGOR, Couche.STATIONS, Couche.CATEGORIES)) assertTrue(k.name, k in m)
    }
}
