package work.igor.explorer.ecrans

import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.explorer.ecrans.etat.PlaceAlertes

/** Les alertes du guidage ne passent jamais sous les boutons de la carte (Nord, 3D, position), quelle que soit la largeur. */
class PlaceAlertesTest {
    @Test fun `alerts always stop before the map buttons column`() {
        for (largeur in 280..1400 step 4) for (marge in listOf(0.0, 8.0, 12.0, 16.0, 24.0, 40.0, 80.0)) {
            val droite = PlaceAlertes.droiteDesAlertes(largeur.toDouble(), marge)
            assertTrue("largeur $largeur, marge $marge", droite + PlaceAlertes.ECART <= PlaceAlertes.gaucheDesBoutons(largeur.toDouble()) + 1e-9)
        }
    }

    @Test fun `alerts keep a usable width on a narrow phone`() {
        assertTrue(PlaceAlertes.droiteDesAlertes(320.0, 12.0) - 12.0 >= 220.0)
    }
}
