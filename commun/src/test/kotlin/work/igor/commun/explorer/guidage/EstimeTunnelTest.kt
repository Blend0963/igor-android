package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo

/** La position estimée le long de l'itinéraire quand le GPS se tait (tunnel). */
class EstimeTunnelTest {
    @Test fun `le GPS se tait 3 s, la position avance le long de l itineraire a la derniere vitesse`() {
        val e = EstimeTunnel()
        e.gps(1000.0, 20.0, 0)
        assertNull("pas encore silencieux", e.pas(2000, null, 10_000.0))
        assertEquals(1060.0, e.pas(3000, null, 10_000.0)!!, 0.5)
        assertEquals(1080.0, e.pas(4000, null, 10_000.0)!!, 0.5)
        assertTrue(e.actif(4000))
    }

    @Test fun `avec la vitesse reelle (OBD) c est elle qui compte, seconde par seconde`() {
        val e = EstimeTunnel()
        e.gps(0.0, 20.0, 0)
        assertEquals(60.0, e.pas(3000, 20.0, 10_000.0)!!, 0.5)
        // La voiture ralentit dans le tunnel (bouchon) : 5 m/s, puis à l'arrêt.
        assertEquals(65.0, e.pas(4000, 5.0, 10_000.0)!!, 0.5)
        assertEquals(65.0, e.pas(5000, 0.0, 10_000.0)!!, 0.5)
    }

    @Test fun `un vrai point GPS met fin a l estimation`() {
        val e = EstimeTunnel()
        e.gps(0.0, 20.0, 0)
        e.pas(5000, null, 10_000.0)
        e.gps(130.0, 20.0, 6000)
        assertFalse(e.actif(6000))
        assertNull(e.pas(7000, null, 10_000.0))
    }

    @Test fun `hors de l itineraire, a la fin du trajet ou apres 15 minutes, rien`() {
        val hors = EstimeTunnel(); hors.gps(null, 20.0, 0)
        assertNull(hors.pas(5000, null, 10_000.0))
        val fin = EstimeTunnel(); fin.gps(9_990.0, 20.0, 0)
        assertEquals(10_000.0, fin.pas(5000, null, 10_000.0)!!, 0.01)
        val long = EstimeTunnel(); long.gps(0.0, 1.0, 0)
        assertTrue(long.pas(14 * 60_000L, 1.0, 1e9) != null)  // avec l OBD (sans : 2 min)
        assertNull(long.pas(16 * 60_000L, 1.0, 1e9))
    }

    @Test fun `l OBD qui hoquette garde sa derniere vitesse, pas celle d avant le tunnel`() {
        val e = EstimeTunnel()
        e.gps(0.0, 25.0, 0)
        assertEquals(0.0, e.pas(3000, 0.0, 10_000.0)!!, 0.5)  // bouchon : à l'arrêt
        assertEquals(0.0, e.pas(4000, null, 10_000.0)!!, 0.5)  // la mesure manque : toujours à l'arrêt, pas 25 m/s
    }

    @Test fun `sans OBD, l estime s arrete au bout de 2 min (la flechee reste, sans avancer)`() {
        val e = EstimeTunnel()
        e.gps(0.0, 10.0, 0)
        assertEquals(1190.0, e.pas(119_000, null, 100_000.0)!!, 1.0)
        assertNull(e.pas(121_000, null, 100_000.0))
        assertTrue("toujours actif : le réseau ne ramène pas la flèche", e.actif(121_000))
    }

    @Test fun `le point estime est sur la trace, au cap de la route, avec la route autour pour le repere`() {
        // Une trace droite vers le nord : 10 km, un point par kilomètre.
        val parcours = Parcours(Itineraire((0..10).map { PointGeo(48.0 + it * 0.009, 2.3) }, 0.0, 400.0, 0.0, null, "car", "tomtom", emptyList(), emptyList()))
        val e = EstimeTunnel.sur(parcours, 2500.0)
        assertEquals(48.0 + 0.009 * 2.5, e.point.lat, 0.0002)
        assertEquals(2.3, e.point.lon, 1e-6)
        assertEquals(0.0, e.cap, 1.0)
        // La ligne va de 100 m derrière à 400 m devant.
        assertEquals(500.0, Geodesie.cumuls(e.ligne).last(), 5.0)
        assertEquals(e.point.lat - 0.0009, e.ligne.first().lat, 0.0001)
    }
}
