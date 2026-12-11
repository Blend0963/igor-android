package work.igor.telephone.meteo

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.meteo.LieuMeteo

/** Les onglets de l'écran Météo : Maison · Ici · lieux enregistrés ; à la maison, une seule page. */
class OngletsMeteoTest {
    private val bureau = LieuMeteo("0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f", "Bureau")

    @Test fun `maison, ici, puis les lieux enregistres`() {
        assertEquals(listOf("maison", "ici", bureau.id), OngletsMeteo.de(listOf(bureau), procheMaison = false).map { it.id })
        assertEquals(listOf("Maison", "Ici", "Bureau"), OngletsMeteo.de(listOf(bureau), procheMaison = false).map { it.titre })
    }

    @Test fun `a moins de 300 m de la maison, une seule page`() {
        val o = OngletsMeteo.de(listOf(bureau), procheMaison = true)
        assertEquals(listOf("ici", bureau.id), o.map { it.id })
        assertEquals("À la maison", o[0].titre)
    }

    @Test fun `l onglet demande, sinon la maison, et la maison devient ici quand on y est`() {
        val o = OngletsMeteo.de(listOf(bureau), procheMaison = false)
        assertEquals(bureau.id, OngletsMeteo.choisi(bureau.id, o))
        assertEquals("maison", OngletsMeteo.choisi(null, o))
        assertEquals("maison", OngletsMeteo.choisi("0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e99", o))
        assertEquals("ici", OngletsMeteo.choisi("maison", OngletsMeteo.de(emptyList(), procheMaison = true)))
    }

    @Test fun `ici ne part jamais sans choix explicite`() {
        assertEquals(false, ConsentementIci.davance(positionDuTelephone = false, accepte = false))
        assertEquals(true, ConsentementIci.davance(positionDuTelephone = true, accepte = false))
        assertEquals(true, ConsentementIci.davance(positionDuTelephone = false, accepte = true))
    }
}
