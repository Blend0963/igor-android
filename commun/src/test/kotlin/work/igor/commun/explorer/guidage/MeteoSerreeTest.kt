package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo

/** Croquis 79 : des relevés de météo serrés près de la voiture, des zones qui finissent où finit le mauvais temps, relus en route. */
class MeteoSerreeTest {
    /** Une route droite vers le nord, un point par kilomètre environ ([km] km). */
    private fun parcours(km: Int) = Parcours(Itineraire((0..km).map { PointGeo(48.0 + it * 0.009, 2.3) }, 0.0, km * 40.0, 0.0, null, "car", "tomtom", emptyList(), emptyList()))
    private fun m(k: String?) = MeteoPoint(PointGeo(48.0, 2.3), 1_700_000_000, 4.0, "Brouillard", k, if (k == null) "" else "Brouillard", "feux de brouillard", 0.0, 0.2, null)

    @Test fun `every five kilometres over the first thirty, twelve readings at most`() {
        val p = parcours(50)
        val (pts, ds) = MeteoDuTrajet.pointsSerres(p, 0.0, 1000.0)
        assertEquals(pts.size, ds.size)
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 30), ds.take(7).map { Math.round(it / 1000).toInt() })
        assertEquals(p.total, ds.last(), 1e-6)
        assertTrue(ds.zipWithNext().all { (a, b) -> b - a <= 5_001 })
        // Long trajet : jamais plus de 12 (le plafond de route_weather), toujours jusqu'au bout.
        val loin = parcours(400)
        val (pl, dl) = MeteoDuTrajet.pointsSerres(loin, 0.0, 1000.0)
        assertEquals(MeteoDuTrajet.MAX_POINTS, pl.size); assertEquals(loin.total, dl.last(), 1e-6)
        // Depuis le milieu du trajet : les 30 km d'après la voiture.
        val (_, dm) = MeteoDuTrajet.pointsSerres(loin, 100_000.0, 1000.0)
        assertEquals(105_000.0, dm[1], 1.0)
        // Presque arrivé : deux relevés, la voiture et l'arrivée.
        val (_, dc) = MeteoDuTrajet.pointsSerres(p, p.total - 2000, 1000.0)
        assertEquals(2, dc.size)
    }

    @Test fun `fifty kilometres with fog from 0 to 35 km give a zone ending near 35, not 25`() {
        val p = parcours(50)
        for (fin in listOf(34_000.0, 35_000.0, 36_000.0)) {
            val (_, ds) = MeteoDuTrajet.pointsSerres(p, 0.0, 1000.0)
            val z = MeteoDuTrajet.zones(p, 0.0, ds, ds.map { m(if (it <= fin) "fog" else null) }).zones.single()
            assertEquals(0.0, z.a, 1e-6)
            assertEquals("fin réelle $fin", fin, z.b, 2_500.0)
        }
        // Avant, deux relevés seulement (départ et arrivée) : la zone finissait à mi-chemin, 25 km.
        val (_, avant) = MeteoDuTrajet.points(p, 0.0, 1000.0)
        assertEquals(25_000.0, MeteoDuTrajet.zones(p, 0.0, avant, avant.map { m(if (it <= 35_000) "fog" else null) }).zones.single().b, 100.0)
    }

    @Test fun `read again every fifteen minutes or twenty kilometres, at once on a new route, twelve an hour at most`() {
        val r = RelectureMeteo()
        val t = 1_000_000L
        assertTrue(r.doitLire(t, 0.0))
        assertFalse(r.doitLire(t + 60_000, 5_000.0))
        assertTrue(r.doitLire(t + 15 * 60_000, 6_000.0))
        assertFalse(r.doitLire(t + 16 * 60_000, 15_000.0))
        assertTrue(r.doitLire(t + 17 * 60_000, 26_000.0))
        // Un nouvel itinéraire : relu tout de suite, mais jamais deux fois dans la minute.
        r.nouveauParcours()
        assertFalse(r.doitLire(t + 17 * 60_000 + 30_000, 0.0))
        assertTrue(r.doitLire(t + 18 * 60_000, 0.0))
        // Une lecture ratée se refait une minute plus tard.
        r.echec()
        assertTrue(r.doitLire(t + 19 * 60_000, 100.0))
        // Des recalculs sans fin : 12 lectures par heure, pas plus.
        val s = RelectureMeteo(); var n = 0
        for (k in 0 until 3600) { if (k % 30 == 0) s.nouveauParcours(); if (s.doitLire(t + k * 1000L, 0.0)) n++ }
        assertEquals(RelectureMeteo.PLAFOND_HEURE, n)
    }
}
