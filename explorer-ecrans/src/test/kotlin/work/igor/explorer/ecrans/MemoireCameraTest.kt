package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.MouvementCarte
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.MemoireCamera

/** La vue d'avant un vol (croquis 164, planche D) : gardée au premier vol, rendue une fois au retour, avec le même mouvement. */
class MemoireCameraTest {
    private val avant = CameraCarte(PointGeo(45.0, 5.0), 8.0, 0.0, 0.0)
    private val ailleurs = CameraCarte(PointGeo(45.2, 5.3), 14.0, 20.0, 40.0)

    @Test fun laVueDAvantEstRendueUneFois() {
        val m = MemoireCamera()
        m.garde(avant, MouvementCarte.EPINGLE)
        assertEquals(avant to MouvementCarte.EPINGLE, m.rends())
        assertNull(m.rends())
    }

    @Test fun deuxVolsDeSuiteGardentLaPremiereVue() {
        val m = MemoireCamera()
        m.garde(avant, MouvementCarte.EPINGLE)
        // Un autre départ touché depuis la fiche du premier : le retour va toujours à la vue d'avant le premier vol.
        m.garde(ailleurs, MouvementCarte.EPINGLE)
        assertEquals(avant, m.rends()?.first)
    }

    @Test fun uneCameraInconnueNeGardeRienEtOublierEfface() {
        val m = MemoireCamera()
        m.garde(null, MouvementCarte.SEANCE)
        assertNull(m.rends())
        m.garde(avant, MouvementCarte.SEANCE)
        m.oublie()
        assertNull(m.rends())
    }
}
