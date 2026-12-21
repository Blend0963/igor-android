package work.igor.commun.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** La fin de trajet décidée par le téléphone (croquis 147, B) : les scénarios du tableau, un par essai. */
class FinTrajetTest {
    private val min = 60_000L
    private var maison: PointGeo? = null
    private val f = FinTrajet { maison }

    /** Roule vers l'est à 20 m/s, un point toutes les 5 s, [n] points ; rend l'heure d'après. */
    private fun roule(de: Long, n: Int, depuisM: Double = 0.0): Long {
        var t = de
        repeat(n) { i -> f.position(PointGeo(48.0, 2.0 + (depuisM + i * 100) / 74_400.0), 20.0, t); t += 5_000 }
        return t
    }

    /** Monte, roule 10 km, s'arrête ; rend l'heure de l'arrêt. */
    private fun trajet(de: Long = 0): Long {
        f.voiture(true, de)
        val t = roule(de, 101)
        f.position(PointGeo(48.0, 2.0 + 10_000 / 74_400.0), 0.0, t)
        return t
    }

    @Test fun `1 destination reached then the car left, recorded at once`() {
        f.voiture(true, 0)
        assertTrue(f.guidage("Lyon", 24.6, emptyList(), 0).tient)
        val t = roule(0, 101)
        f.arrivee(); f.guidageFini(arrive = true, t)
        val s = f.voiture(false, t + 30_000)
        assertTrue("$s", s is FinTrajet.Suite.Enregistre)
        s as FinTrajet.Suite.Enregistre
        assertEquals("Lyon", s.part.arrivee)
        assertEquals(24.6, s.part.peagesEur!!, 0.0)
        assertFalse(f.enTrajet)
    }

    @Test fun `2 car left at home, recorded at once`() {
        maison = PointGeo(48.0005, 2.0 + 10_000 / 74_400.0)
        val t = trajet()
        assertTrue(f.voiture(false, t + 5_000) is FinTrajet.Suite.Enregistre)
    }

    @Test fun `3 and 6 car left elsewhere, asked after 1 min, closed alone 10 min later`() {
        val t = trajet()
        assertNull(f.voiture(false, t))
        assertEquals(PointGeo(48.0, 2.0 + 10_000 / 74_400.0).lat, f.stationACherche()!!.lat, 1e-9)
        assertNull(f.stationACherche())
        f.station(false)
        assertNull(f.tic(t + 59_000))
        val q = f.tic(t + min)
        assertTrue("$q", q is FinTrajet.Suite.Demande && !q.plein)
        assertNull(f.tic(t + 10 * min))
        val e = f.tic(t + 11 * min)
        assertTrue("$e", e is FinTrajet.Suite.Enregistre)
        // La fin est l'heure où la voiture a été quittée, pas celle de la fermeture.
        assertEquals(t, (e as FinTrajet.Suite.Enregistre).part.fin)
    }

    @Test fun `3 the station is waited for 2 min at most before asking`() {
        val t = trajet()
        f.voiture(false, t)
        assertNull(f.tic(t + 90_000))
        assertTrue(f.tic(t + 2 * min) is FinTrajet.Suite.Demande)
    }

    @Test fun `back in the car after the question, it is withdrawn and the trip goes on`() {
        val t = trajet()
        f.voiture(false, t); f.station(false)
        assertTrue(f.tic(t + min) is FinTrajet.Suite.Demande)
        assertEquals(FinTrajet.Suite.Retire, f.voiture(true, t + 5 * min))
        val u = roule(t + 5 * min, 50, depuisM = 10_100.0)
        f.voiture(false, u); f.station(false)
        f.tic(u + min)
        val e = f.tic(u + 11 * min) as FinTrajet.Suite.Enregistre
        assertEquals(0L, e.part.debut)
        assertEquals(15_000.0, e.part.distanceM, 300.0)
    }

    @Test fun `4 Bluetooth lost while driving fast, nothing`() {
        f.voiture(true, 0)
        val t = roule(0, 50)
        f.voiture(false, t)
        var u = roule(t, 40, depuisM = 5_000.0)
        repeat(30) { assertNull(f.tic(u)); u = roule(u, 1, depuisM = 9_000.0 + it * 100) }
        assertTrue(f.enTrajet)
    }

    @Test fun `5 near a fuel station, asked at 2 min with Plein fait, closed alone at 20 min`() {
        val t = trajet()
        f.voiture(false, t); f.station(true)
        assertNull(f.tic(t + min))
        val q = f.tic(t + 2 * min)
        assertTrue("$q", q is FinTrajet.Suite.Demande && q.plein)
        assertNull(f.tic(t + 12 * min))
        val e = f.tic(t + 20 * min)
        assertTrue("$e", e is FinTrajet.Suite.Enregistre && e.plein)
    }

    @Test fun `7 night stop with guidance not arrived, paused, one trip when leaving again`() {
        f.voiture(true, 0)
        f.guidage("Marseille", null, emptyList(), 0)
        val t = roule(0, 101)
        f.voiture(false, t)
        for (h in 1..10) assertNull(f.tic(t + h * 60 * min))
        val matin = t + 11 * 60 * min
        assertNull(f.voiture(true, matin))
        assertTrue(f.guidage("Marseille", null, emptyList(), matin).let { it.tient && it.suite == null })
        val u = roule(matin, 101, depuisM = 10_000.0)
        f.arrivee(); f.guidageFini(true, u)
        val e = f.voiture(false, u) as FinTrajet.Suite.Enregistre
        assertEquals(0L, e.part.debut)
        assertEquals("Marseille", e.part.arrivee)
    }

    @Test fun `7 a paused trip is closed when guidance goes elsewhere`() {
        f.voiture(true, 0)
        f.guidage("Marseille", null, emptyList(), 0)
        val t = roule(0, 101)
        f.voiture(false, t)
        f.voiture(true, t + 60 * min)
        val g = f.guidage("Nice", null, emptyList(), t + 60 * min)
        assertTrue("${g.suite}", g.suite is FinTrajet.Suite.Enregistre)
        assertTrue(f.enTrajet)
    }

    @Test fun `8 still in the car but motionless 10 min, asked, withdrawn if it moves`() {
        val t = trajet()
        var u = t
        while (u < t + 10 * min - 10_000) { assertNull(f.position(PointGeo(48.0, 2.0 + 10_000 / 74_400.0), 0.0, u)); assertNull(f.tic(u)); u += 10_000 }
        val q = f.tic(t + 10 * min)
        assertTrue("$q", q is FinTrajet.Suite.Demande)
        assertEquals(FinTrajet.Suite.Retire, f.position(PointGeo(48.0, 2.0 + 10_200 / 74_400.0), 10.0, t + 11 * min))
    }

    @Test fun `11 Terminer by mistake, leaving again within 10 min offers to resume, resuming makes one trip`() {
        val t = trajet()
        f.voiture(false, t); f.station(false)
        f.tic(t + min)
        val e = f.terminer(t + 2 * min) as FinTrajet.Suite.Enregistre
        assertEquals(FinTrajet.Suite.ProposeReprise, f.voiture(true, t + 8 * min))
        f.reprendre()
        val u = roule(t + 8 * min, 50, depuisM = 10_100.0)
        val fin = f.voiture(false, u).let { f.station(false); f.tic(u + min); f.terminer(u + min) } as FinTrajet.Suite.Enregistre
        assertEquals(e.part.id, fin.remplace)
        assertEquals(e.part.debut, fin.part.debut)
    }

    @Test fun `11 no offer to resume after 10 min`() {
        val t = trajet()
        f.voiture(false, t)
        f.terminer(t + min)
        assertNull(f.voiture(true, t + 12 * min))
    }

    @Test fun `Je repars, the question goes, no closing at 10 min`() {
        val t = trajet()
        f.voiture(false, t); f.station(false)
        f.tic(t + min)
        assertEquals(FinTrajet.Suite.Retire, f.jeRepars())
        assertNull(f.tic(t + 30 * min))
        assertTrue(f.enTrajet)
        assertNull(f.voiture(true, t + 40 * min))
    }

    @Test fun `too short a trip ends without a record`() {
        f.voiture(true, 0)
        roule(0, 3)
        f.voiture(false, 20_000); f.station(false)
        f.tic(20_000 + min)
        assertNull(f.tic(20_000 + 11 * min))
        assertFalse(f.enTrajet)
    }

    @Test fun `GPS is wanted in the car and for 3 min after`() {
        assertFalse(f.ecoute(0))
        val t = trajet()
        assertTrue(f.ecoute(t))
        f.voiture(false, t)
        assertTrue(f.ecoute(t + 2 * min))
        assertFalse(f.ecoute(t + 3 * min))
    }

    @Test fun `Je repars in the car, then a new 10 min stop further on is asked again`() {
        val t = trajet()
        val ici = PointGeo(48.0, 2.0 + 10_000 / 74_400.0)
        var u = t
        while (u <= t + 10 * min) { f.position(ici, 0.0, u); u += 10_000 }
        assertTrue(f.tic(t + 10 * min) is FinTrajet.Suite.Demande)
        assertEquals(FinTrajet.Suite.Retire, f.jeRepars(t + 10 * min))
        val v = roule(t + 11 * min, 20, depuisM = 10_100.0)
        val la = PointGeo(48.0, 2.0 + 12_000 / 74_400.0)
        var w = v
        while (w <= v + 10 * min) { f.position(la, 0.0, w); w += 10_000 }
        assertTrue(f.tic(v + 10 * min + 10_000) is FinTrajet.Suite.Demande)
    }
}
