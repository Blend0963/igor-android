package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Test
import work.igor.telephone.page205.Essai246

class VoitureLueTest {
    @Test fun `un trajet effacé quitte la page, un appareil oublié emporte tout`() {
        VoitureLue.trajets = Essai246.trajets
        VoitureLue.efface(Essai246.trajets.first().id)
        assertEquals(Essai246.trajets.drop(1), VoitureLue.trajets)
        val tour = VoitureLue.tour
        VoitureLue.oublie()
        assertNull(VoitureLue.trajets); assertNull(VoitureLue.mois); assertNull(VoitureLue.sante)
        assertNotEquals(tour, VoitureLue.tour)
    }
}
