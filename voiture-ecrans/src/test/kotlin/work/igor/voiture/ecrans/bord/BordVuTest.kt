package work.igor.voiture.ecrans.bord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.can.TrajetBord
import work.igor.voiture.can.ValeursBord
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.route.EntreeRoute
import work.igor.voiture.ecrans.route.PiloteRoute
import work.igor.voiture.ecrans.route.ReglesStations

class BordVuTest {
    private val a = Jeu.MAINTENANT
    private val lu = ValeursBord(a, 6.4, 480.0, TrajetBord(8.3, 52.0, 3811.0), TrajetBord(7.1, 48.0, 214.0))

    @Test fun `la voiture passe avant le calcul`() {
        val v = PiloteRoute(zone = Jeu.ZONE).tour(EntreeRoute(a, Jeu.LECTURE, bord = lu, bordRecent = lu, autonomieKm = 470.0, prixLitre = 1.8)).vue
        assertEquals(SourceBord.Direct, v.bord.source)
        assertEquals("6,4", v.bord.conso!!.mot); assertTrue(v.conso!!.reelle)
        assertEquals(480.0, v.bord.autonomieKm!!, 0.0); assertTrue(v.bord.autonomieReelle)
        assertEquals(3811.0, v.bord.trajet2!!.distanceKm!!, 0.0)
        assertEquals("480 km", v.carburant!!.texte)
    }

    @Test fun `sans la voiture, le calcul se dit`() {
        val v = PiloteRoute(zone = Jeu.ZONE).tour(EntreeRoute(a, Jeu.LECTURE, prixLitre = 1.8)).vue
        assertEquals(SourceBord.Calcul, v.bord.source)
        assertFalse(v.bord.trajet!!.reel); assertFalse(v.croisiere!!.reelle)
        assertTrue(v.bord.conso!!.mot.startsWith("≈ "))
        assertNull(v.bord.trajet2); assertNull(v.carburant)
        assertEquals("calculé par Igor", MotsBord.source(v.bord, a))
    }

    @Test fun `la derniere lecture reste, avec son age`() {
        val v = PiloteRoute(zone = Jeu.ZONE).tour(EntreeRoute(a, Jeu.LECTURE, bordRecent = lu.copy(a = a - 180_000), autonomieKm = 476.0)).vue.bord
        assertEquals("lu sur la voiture il y a 3 min", MotsBord.source(v, a))
        assertEquals(476.0, v.autonomieKm!!, 0.0); assertFalse(v.autonomieReelle)
    }

    @Test fun `la reserve se voit dans la tete`() {
        assertEquals("≈ 470 km", BordRegles.carburant(null, 476.0)!!.texte)
        assertEquals("Réserve · ≈ 80 km", BordRegles.carburant(null, 88.0)!!.texte)
        assertTrue(BordRegles.carburant(lu.copy(autonomieKm = 60.0), 300.0)!!.reserve)
        assertNull(BordRegles.carburant(null, null))
    }

    @Test fun `les litres a mettre se deduisent de l'autonomie`() {
        val r = ReglesStations.reservoirBord(500.0, 7.0)!!
        assertEquals(31, r.litresAMettre); assertEquals(500, r.autonomieKm)
        assertNull(ReglesStations.reservoirBord(500.0, null))
    }

    @Test fun `l'arret moteur tournant est en litres par heure`() {
        val b = BordVu(conso = ConsoInstant(0.7, UniteConso.Lh), moteurTourne = true)
        assertEquals("moteur tournant, à l'arrêt · calculé", MotsBord.courbe(b))
        assertEquals("L/h ≈", MotsBord.unite(UniteConso.Lh, false))
    }
}
