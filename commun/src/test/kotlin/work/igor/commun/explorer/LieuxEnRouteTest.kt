package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Valeurs neutres, inventées : une aire d'autoroute au nord, une ville au sud. */
class LieuxEnRouteTest {
    private val aire = PointGeo(48.90, 2.30)
    private val ville = PointGeo(48.80, 2.30)
    private fun pres(p: PointGeo, metres: Double) = PointGeo(p.lat + metres / 111_320.0, p.lon)
    private fun poi(id: String, sorte: String, p: PointGeo) = PointInteret(id, sorte, p, id, "")
    private fun lieu(id: String, sousClasse: String, p: PointGeo) = Lieu(id, p, "", sousClasse, id, 3)

    @Test fun `only a car trip followed by the camera - a finger move gives the normal map back`() {
        assertTrue(LieuxEnRoute.actif(trajetVoiture = true, suivi = true))
        assertFalse(LieuxEnRoute.actif(trajetVoiture = true, suivi = false))
        assertFalse(LieuxEnRoute.actif(trajetVoiture = false, suivi = true))
    }

    @Test fun `on the road - areas, fuel, charging always, whatever the zoom, never a parking`() {
        val pois = listOf(poi("aire", "rest", aire), poi("pompe", "fuel", ville), poi("borne", "charging", ville), poi("parc", "parking", ville))
        assertEquals(listOf("aire", "pompe", "borne"), LieuxEnRoute.pointsInteret(pois, emptySet()).map { it.id })
        // Sans zoom minimal en route ; le zoom habituel hors route.
        assertNull(LieuxEnRoute.zoomMin(enRoute = true))
        assertEquals(CoucheLieux.ZOOM_MIN, LieuxEnRoute.zoomMin(enRoute = false))
    }

    @Test fun `restaurants, cafes, toilets, shops only inside a motorway area`() {
        val pois = listOf(
            poi("aire", "rest", aire),
            poi("resto-aire", "restaurant", pres(aire, 120.0)), poi("wc-aire", "toilets", pres(aire, -80.0)),
            poi("cafe-aire", "cafe", pres(aire, 150.0)), poi("boutique-aire", "supermarket", pres(aire, 60.0)),
            poi("resto-ville", "restaurant", ville), poi("resto-loin", "restaurant", pres(aire, 600.0)),
            poi("musee", "museum", pres(aire, 50.0)),
        )
        assertEquals(listOf("aire", "resto-aire", "wc-aire", "cafe-aire", "boutique-aire"), LieuxEnRoute.pointsInteret(pois, emptySet()).map { it.id })
    }

    @Test fun `the places of Igor's library follow the same rule`() {
        val aires = listOf(aire)
        val lieux = listOf(
            lieu("pompe", "fuel", ville), lieu("parc", "parking", ville), lieu("borne", "charging_station", ville),
            lieu("resto-aire", "restaurant", pres(aire, 100.0)), lieu("snack-aire", "fast_food", pres(aire, -100.0)),
            lieu("resto-ville", "restaurant", ville), lieu("pharmacie", "pharmacy", ville),
        )
        assertEquals(listOf("pompe", "borne", "resto-aire", "snack-aire"), LieuxEnRoute.lieux(lieux, aires, emptySet()).map { it.id })
        // Une aire connue de la bibliothèque compte aussi comme aire.
        assertEquals(listOf(aire), LieuxEnRoute.aires(listOf(poi("aire", "rest", aire), poi("pompe", "fuel", ville)), listOf(lieu("pompe", "fuel", ville))))
    }

    @Test fun `a family switched off by the user stays off`() {
        val pois = listOf(poi("pompe", "fuel", ville), poi("aire", "rest", aire), poi("resto-aire", "restaurant", pres(aire, 50.0)))
        assertEquals(listOf("aire", "resto-aire"), LieuxEnRoute.pointsInteret(pois, setOf(Famille.VOITURE)).map { it.id })
        assertEquals(listOf("pompe", "aire"), LieuxEnRoute.pointsInteret(pois, setOf(Famille.MANGER)).map { it.id })
    }

    @Test fun `Mapbox's own places on the road - fuel, charging only, never a parking, never hidden, at every zoom`() {
        val f = LieuxEnRoute.filtreMapbox(emptySet()).toString()
        for (m in listOf("fuel", "charging-station")) assertTrue(f, f.contains("\"$m\""))
        assertFalse(f, f.contains("parking"))
        assertFalse(f, f.contains("restaurant"))
        // Leurs familles éteintes : rien.
        assertEquals("[\"==\",1,0]", LieuxEnRoute.filtreMapbox(setOf(Famille.VOITURE)).toString())
        assertEquals(0.0, LieuxEnRoute.zoomMapbox(enRoute = true), 0.0)
        assertEquals(Epingles.ZOOM_LIEUX, LieuxEnRoute.zoomMapbox(enRoute = false), 0.0)
    }
}
