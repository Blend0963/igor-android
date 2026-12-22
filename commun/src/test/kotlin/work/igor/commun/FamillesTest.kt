package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les tuiles rangées par famille (croquis 172, planche A). */
class FamillesTest {
    private fun t(e: String?, n: String) = TileSpec(entity = e, name = n, icon = null)

    @Test fun `lumieres, scenes, appareils, dans cet ordre, l'ordre du tableau garde dans chacune`() {
        val r = rangeParFamille(listOf(t("fan.a", "Ventilateur"), t("light.a", "Salon"), t("scene.a", "Tamisée"), t("light.b", "Cuisine"), t("cover.a", "Volet")))
        assertEquals(listOf(Famille.Lumieres, Famille.Scenes, Famille.Appareils), r.map { it.famille })
        assertEquals(listOf("Salon", "Cuisine"), r[0].tuiles.map { it.name })
        assertEquals(listOf("Ventilateur", "Volet"), r[2].tuiles.map { it.name })
    }

    @Test fun `une tuile sans entite reste avec celle qui la precede`() {
        val r = rangeParFamille(listOf(t("light.a", "Salon"), t(null, "Tout éteindre"), t("fan.a", "Ventilateur")))
        assertEquals(listOf("Salon", "Tout éteindre"), r.first { it.famille == Famille.Lumieres }.tuiles.map { it.name })
    }

    @Test fun `une seule famille, pas de rangement, et aucune tuile ne se perd`() {
        assertTrue(rangeParFamille(listOf(t("light.a", "a"), t("light.b", "b"))).isEmpty())
        assertTrue(rangeParFamille(emptyList()).isEmpty())
        val tout = listOf(t("light.a", "a"), t("script.x", "b"), t(null, "c"), t("media_player.z", "d"))
        assertEquals(4, rangeParFamille(tout).sumOf { it.tuiles.size })
    }
}
