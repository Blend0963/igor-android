package work.igor.commun.sport

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Palier
import work.igor.commun.montre.PlaceCasier

class SilhouetteTest {
    private fun o(id: String, place: PlaceCasier, km: Double = 0.0, usure: Double? = null, retire: Boolean = false, marque: String? = "Hoka") =
        ObjetCasier(id, "Objet $id", marque, place, Categorie.Course, retire, km, 0.0, 1, usure, Palier.COMMUN)

    @Test fun chaquePlaceDuCorpsPorteLObjetLePlusUtiliseEtJamaisUnRetire() {
        val s = Silhouette.de(listOf(o("a", PlaceCasier.PIEDS, 50.0), o("b", PlaceCasier.PIEDS, 300.0), o("c", PlaceCasier.SAC, 900.0, retire = true), o("v", PlaceCasier.VELO, 10.0)))
        assertEquals("b", s.porte[PlaceCasier.PIEDS]?.id)
        assertNull(s.porte[PlaceCasier.SAC])
        assertEquals(Silhouette.PLACES, s.porte.keys.toList())
        assertEquals(1, s.portes)
    }

    @Test fun laPhraseDitLObjetUseOuLeCompte() {
        assertEquals("Casier vide : rien à porter", Silhouette.de(emptyList()).phrase)
        assertEquals("2 objets portés, aucun usé", Silhouette.de(listOf(o("a", PlaceCasier.PIEDS), o("b", PlaceCasier.SAC))).phrase)
        assertEquals("1 objet usé : pieds", Silhouette.de(listOf(o("a", PlaceCasier.PIEDS, usure = 100.0), o("b", PlaceCasier.SAC, usure = 50.0))).phrase)
        assertEquals("2 objets usés : tête, pieds", Silhouette.de(listOf(o("a", PlaceCasier.PIEDS, usure = 120.0), o("t", PlaceCasier.TETE, usure = 100.0))).phrase)
    }

    @Test fun lEtiquetteDitLaPlaceEtLaMarqueSinonLeNom() {
        val s = Silhouette.de(listOf(o("a", PlaceCasier.TETE, marque = "Petzl"), o("b", PlaceCasier.SAC, marque = null)))
        assertEquals("TÊTE\nPETZL", s.etiquette(PlaceCasier.TETE))
        assertEquals("SAC\nOBJET B", s.etiquette(PlaceCasier.SAC))
        assertEquals("BÂTONS", s.etiquette(PlaceCasier.BATONS))
    }
}
