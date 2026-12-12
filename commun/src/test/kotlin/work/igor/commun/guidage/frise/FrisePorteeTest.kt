package work.igor.commun.guidage.frise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import java.time.ZoneId

/** La portée de la frise (croquis 93) : 30 km sur l'autoradio, tout le trajet restant sur la barre d'Explorer. */
class FrisePorteeTest {
    private val t0 = 9_000_000L
    private val utc = ZoneId.of("UTC")
    private val devant = listOf(
        PointDevant(SortePoint.Radar, 12_000, "Radar fixe 90"),
        PointDevant(SortePoint.Station, 80_000, "Relais", prix = 1.689, lat = 48.8, lon = 2.3),
        PointDevant(SortePoint.Peage, 150_000, "péage"),
    )
    private val trame = TrameGuidage(seq = 1, a = t0, guide = true, reste = ResteTrame(200_000, 7_200, t0 + 7_200_000), devant = devant)

    @Test fun `by default the frieze keeps thirty kilometres, as on the car unit`() {
        val f = Frise.vue(trame, t0, t0, 0.0, utc)!!
        assertEquals(30_000.0, f.porteeM, 0.0)
        assertEquals(listOf(SorteFrise.Radar, SorteFrise.Suite), f.points.map { it.sorte })
    }

    @Test fun `the whole remaining trip, up to the arrival, for the Explorer bar`() {
        val f = Frise.vue(trame, t0, t0, 0.0, utc, porteeMax = Double.MAX_VALUE, pisteDp = 340.0)!!
        assertEquals(200_000.0, f.porteeM, 0.0)
        assertTrue(f.arriveeDansLaFrise)
        assertEquals(listOf(SorteFrise.Radar, SorteFrise.Station, SorteFrise.Peage, SorteFrise.Arrivee), f.points.map { it.sorte })
        // Placées le long du trajet entier : la station à 80 km sur 200, entre « vous » (ICI) et le bout.
        val station = f.points.first { it.sorte == SorteFrise.Station }
        assertEquals(Frise.ICI + 0.4 * (Frise.BOUT - Frise.ICI), station.x, 1e-9)
    }

    @Test fun `a vignette opens on a point of the whole-trip frieze`() {
        val f = Frise.vue(trame, t0, t0, 0.0, utc, porteeMax = Double.MAX_VALUE, pisteDp = 340.0)!!
        val v = Vignettes()
        val station = f.points.first { it.sorte == SorteFrise.Station }
        val demande = v.touchePoint(station.id, f, t0)
        assertEquals(DemandePrix(station.id, 48.8, 2.3), demande)
        assertEquals("80 km", v.vue(f, trame, 0.0, t0, utc)!!.distance)
    }

    @Test fun `the frieze knows the next waypoint (croquis 106) - inside it, beyond it, or none`() {
        val sans = Frise.vue(trame, t0, t0, 0.0, utc)!!
        assertEquals(false, sans.versEtape); assertEquals(null, sans.etapeX)
        val dedans = Frise.vue(trame.copy(devant = devant + PointDevant(SortePoint.Etape, 15_000, "Boulangerie")), t0, t0, 0.0, utc)!!
        assertEquals(true, dedans.versEtape)
        assertEquals(Frise.ICI + 0.5 * (Frise.BOUT - Frise.ICI), dedans.etapeX!!, 1e-9)
        val loin = Frise.vue(trame.copy(reste = trame.reste!!.copy(etape = work.igor.commun.guidage.EtapeReste("Boulangerie", t0 + 3_600_000))), t0, t0, 0.0, utc)!!
        assertEquals(true, loin.versEtape); assertEquals(null, loin.etapeX)
    }
}
