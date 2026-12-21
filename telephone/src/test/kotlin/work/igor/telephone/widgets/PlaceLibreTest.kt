package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

/** La place libre du widget vivant (16 décembre) : rien n'est étiré, la météo bornée, le reste à la bourse. Purs. */
class PlaceLibreTest {
    @Test fun `sans place libre, chaque bande a sa hauteur de base`() {
        assertEquals(HauteursBandes(PlaceLibre.METEO, PlaceLibre.BOURSE), PlaceLibre.de(0f, meteo = true, bourse = true))
        assertEquals(HauteursBandes(PlaceLibre.METEO, PlaceLibre.BOURSE), PlaceLibre.de(-30f, meteo = true, bourse = true))
    }

    @Test fun `avec les deux bandes, moitie a la meteo, le reste a la bourse`() {
        assertEquals(HauteursBandes(PlaceLibre.METEO + 10f, PlaceLibre.BOURSE + 10f), PlaceLibre.de(20f, meteo = true, bourse = true))
    }

    @Test fun `la meteo ne depasse pas une fois et demie sa base, la bourse a sa borne, le reste reste en bas`() {
        val h = PlaceLibre.de(400f, meteo = true, bourse = true)
        assertEquals(PlaceLibre.METEO * 1.5f, h.meteo, 0.01f)
        assertEquals(PlaceLibre.BOURSE_MAX, h.bourse, 0.01f)
        assertEquals(PlaceLibre.METEO * 1.5f, PlaceLibre.de(400f, meteo = true, bourse = false).meteo, 0.01f)
        assertEquals(PlaceLibre.BOURSE_MAX, PlaceLibre.de(400f, meteo = false, bourse = true).bourse, 0.01f)
    }

    @Test fun `la meteo bornee laisse sa part a la bourse`() {
        // 60 dp libres : la météo prend 30 (sous sa borne de 38), la bourse les 30 autres.
        assertEquals(HauteursBandes(PlaceLibre.METEO + 30f, PlaceLibre.BOURSE + 30f), PlaceLibre.de(60f, meteo = true, bourse = true))
        // 100 dp : la météo est bornée à +38, la bourse prend jusqu'à sa borne.
        val h = PlaceLibre.de(100f, meteo = true, bourse = true)
        assertEquals(PlaceLibre.METEO + 38f, h.meteo, 0.01f)
        assertEquals(PlaceLibre.BOURSE_MAX, h.bourse, 0.01f)
    }

    @Test fun `une bande absente a une hauteur nulle`() {
        assertEquals(HauteursBandes(0f, PlaceLibre.BOURSE + 20f), PlaceLibre.de(20f, meteo = false, bourse = true))
        assertEquals(HauteursBandes(PlaceLibre.METEO + 20f, 0f), PlaceLibre.de(20f, meteo = true, bourse = false))
    }

    @Test fun `la frise grossit d un seul facteur, borne`() {
        assertEquals(1f, FriseMeteo.facteur(FriseMeteo.BLOC), 0.001f)
        assertEquals(0.9f, FriseMeteo.facteur(10f), 0.001f)
        assertEquals(1.4f, FriseMeteo.facteur(500f), 0.001f)
    }

    @Test fun `les fleches de la bourse tournent dans les pages, la page gardee reste dans la liste`() {
        assertEquals(1, PageBourse.apres(0, 3, +1))
        assertEquals(0, PageBourse.apres(2, 3, +1))
        assertEquals(2, PageBourse.apres(0, 3, -1))
        assertEquals(0, PageBourse.apres(5, 0, +1))
        assertEquals(1, PageBourse.montree(7, 3))
        assertEquals(0, PageBourse.montree(-2, 0))
    }

    @Test fun `la bourse ne dessine que 5 pages a la fois, a partir de la page montree (memoire du widget)`() {
        assertEquals(listOf(23, 24, 0, 1, 2), PageBourse.fenetre(23, 25))
        assertEquals(listOf(1, 2, 0), PageBourse.fenetre(1, 3))
        assertEquals(emptyList<Int>(), PageBourse.fenetre(0, 0))
    }
}
