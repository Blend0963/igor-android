package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint

/** Le bouton « Ajouter en étape » de la vignette d'une station (croquis 68, choix 8). */
class VignettesEtapeTest {
    private val devant = listOf(
        PointDevant(SortePoint.Station, 4_800, "Station de la Vallée", prix = 1.689, lat = 48.91, lon = 2.31),
        PointDevant(SortePoint.Station, 6_000, "Relais sans position", prix = 1.712),
        PointDevant(SortePoint.Radar, 2_100, "Radar fixe 90"),
        PointDevant(SortePoint.Station, -100, "Station passée", prix = 1.7, lat = 48.0, lon = 2.0),
        PointDevant(SortePoint.Station, 9_000, "x".repeat(40), prix = 1.8, lat = 47.0, lon = 1.0),
    )
    private val frise = Frise.vue(Trames.guidee(1, devant = devant), 0, 0, 0.0, Trames.UTC)!!
    private fun id(nom: String) = frise.points.first { it.source?.nom == nom }.id

    @Test fun `a station with its position gives the stop to add`() {
        assertEquals(GesteTrajet.Etape(48.91, 2.31, "Station de la Vallée"), Vignettes.etape(frise, id("Station de la Vallée")))
        assertEquals(40, Vignettes.etape(frise, id("x".repeat(40)))!!.nom.length)
    }

    @Test fun `no button for another point, a station without position, a passed one, or nothing`() {
        assertNull(Vignettes.etape(frise, id("Relais sans position")))
        assertNull(Vignettes.etape(frise, id("Radar fixe 90")))
        assertNull(Vignettes.etape(frise, id("Station passée")))
        assertNull(Vignettes.etape(frise, "inconnu"))
        assertNull(Vignettes.etape(null, id("Station de la Vallée")))
    }
}
