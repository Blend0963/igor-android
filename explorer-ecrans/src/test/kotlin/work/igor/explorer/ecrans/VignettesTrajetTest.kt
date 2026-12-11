package work.igor.explorer.ecrans

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.StationPrix
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.VignettesTrajet
import work.igor.commun.explorer.Destination
import java.time.ZoneId

/** Les vignettes des points de la barre du trajet d'Explorer (demande 18, croquis 93) : les règles de l'autoradio. */
class VignettesTrajetTest {
    private val t0 = 9_000_000L
    private val utc = ZoneId.of("UTC")
    private var maintenant = t0
    private val trame = TrameGuidage(
        seq = 0, a = 0, guide = true, reste = ResteTrame(200_000, 7_200, t0 + 7_200_000),
        devant = listOf(
            PointDevant(SortePoint.Radar, 12_000, "Radar fixe 90"),
            PointDevant(SortePoint.Radar, 12_300, "Radar fixe 90"),
            PointDevant(SortePoint.Station, 80_000, "Relais", prix = 1.689, lat = 48.8, lon = 2.3),
        ),
    )

    private fun vignettes() = VignettesTrajet { maintenant }.also { it.trajet.value = VignettesTrajet.Trajet(trame, t0) }
    private fun VignettesTrajet.f() = frise(maintenant, 0.0, 340.0, utc)!!

    @Test fun `the whole trip, close points grouped, up to the arrival`() {
        val f = vignettes().f()
        assertEquals(200_000.0, f.porteeM, 0.0)
        assertEquals(2, f.groupes.first().points.size)
        assertEquals(SorteFrise.Arrivee, f.groupes.last().points.single().sorte)
    }

    @Test fun `one vignette at a time, six seconds, kept by a touch, closed by its own point`() {
        val v = vignettes(); val f = v.f()
        val station = f.points.first { it.sorte == SorteFrise.Station }.id
        assertEquals(DemandePrix(station, 48.8, 2.3), v.touche(station, f, maintenant))
        assertEquals("Relais", v.vue(f, 90.0, maintenant, utc)!!.titre)
        maintenant += 5_000; v.garde(maintenant)
        maintenant += 5_000
        assertNotNull(v.vue(f, 90.0, maintenant, utc))
        maintenant += 1_500
        assertNull(v.vue(f, 90.0, maintenant, utc))
        v.touche(station, f, maintenant)
        assertNotNull(v.ouverte(maintenant))
        v.touche(station, f, maintenant)
        assertNull(v.ouverte(maintenant))
    }

    @Test fun `a group lists its points, each line opens its own vignette`() {
        val v = vignettes(); val f = v.f()
        val g = f.groupes.first()
        assertNull(v.touche(g.id, f, maintenant))
        assertEquals(2, v.vue(f, 90.0, maintenant, utc)!!.membres.size)
        v.touche(g.points.first().id, f, maintenant)
        assertEquals("Radar fixe 90", v.vue(f, 96.0, maintenant, utc)!!.titre)
    }

    @Test fun `the prices of a station, and add it as a stop`() = runTest {
        val v = vignettes(); val f = v.f()
        val station = f.points.first { it.sorte == SorteFrise.Station }.id
        v.prix = { d -> listOf(StationPrix(d.lat, d.lon, "12 route des Saules", "Valombre", mapOf("gazole" to 1.689), setOf("gplc"))) }
        v.touche(station, f, maintenant)
        assertEquals("prix…", v.vue(f, 90.0, maintenant, utc)!!.attente)
        v.demandePrix(DemandePrix(station, 48.8, 2.3))
        val vue = v.vue(f, 90.0, maintenant, utc)!!
        assertEquals("12 route des Saules · Valombre", vue.sousTitre)
        assertEquals("1,689 €", vue.lignes.first { it.nom == "Gazole" }.valeur)
        assertEquals("rupture", vue.lignes.first { it.nom == "GPLc" }.valeur)
        val e = v.etape(f, station)!!
        assertEquals("Relais", e.nom); assertEquals(48.8, e.lat, 0.0)
    }

    @Test fun `no prices - said so, never an error`() = runTest {
        val v = vignettes(); val f = v.f()
        val station = f.points.first { it.sorte == SorteFrise.Station }.id
        v.touche(station, f, maintenant)
        v.demandePrix(DemandePrix(station, 48.8, 2.3))
        assertEquals("prix indisponibles", v.vue(f, 90.0, maintenant, utc)!!.attente)
    }

    @Test fun `Back closes the vignette first, then asks to stop the guidance`() {
        val e = ExplorerEtat()
        e.guidage.actif.value = true
        val v = e.guidage.vignettes
        v.horloge = { maintenant }
        v.trajet.value = VignettesTrajet.Trajet(trame, t0)
        val f = v.f()
        v.touche(f.groupes.first().id, f, maintenant)
        assertTrue(e.retour())
        assertNull(v.ouverte(maintenant))
        assertFalse(e.guidage.confirmeArret.value)
        assertTrue(e.retour())
        assertTrue(e.guidage.confirmeArret.value)
    }

    @Test fun `adding a station as a stop goes to the route`() {
        val e = ExplorerEtat()
        e.itineraires.destination.value = Destination(PointGeo(49.0, 2.1), "Pontoise", emptyList(), emptyList())
        e.guidage.vignettes.ajouteEtape(e, work.igor.commun.guidage.GesteTrajet.Etape(48.8, 2.3, "Relais"))
        assertEquals("Relais", e.itineraires.destination.value!!.etapes.single().nom)
    }
}
