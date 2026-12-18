package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.explorer.ecrans.etat.EtatPanneaux
import work.igor.explorer.ecrans.etat.Panneau

/** Croquis 144 : sur l'écran verrouillé, seul le guidage se manipule ; le reste demande d'abord de déverrouiller. */
class VerrouTest {
    @Test fun `locked, only the guidance and its voice open, anything else asks to unlock first`() {
        var verrouille = true
        var demandes = 0
        val p = EtatPanneaux()
        p.verrouille = { verrouille }
        p.deverrouille = { demandes++ }
        p.ouvre(Panneau.GUIDAGE)
        assertEquals(Panneau.GUIDAGE, p.ouvert.value)
        p.ouvre(Panneau.VOIX)
        assertEquals(Panneau.VOIX, p.ouvert.value)
        assertEquals(0, demandes)
        p.fermeTout()
        for (x in listOf(Panneau.RECHERCHE, Panneau.LIEU, Panneau.TRAJETS, Panneau.CALQUES, Panneau.ITINERAIRES)) {
            p.ouvre(x)
            assertNull(p.ouvert.value)
        }
        p.revientA(Panneau.ITINERAIRES)
        assertNull(p.ouvert.value)
        assertEquals(6, demandes)
        // Déverrouillé : tout s'ouvre comme avant.
        verrouille = false
        p.ouvre(Panneau.RECHERCHE)
        assertEquals(Panneau.RECHERCHE, p.ouvert.value)
        assertEquals(6, demandes)
    }

    @Test fun `a failing lock check never blocks`() {
        val p = EtatPanneaux()
        p.verrouille = { error("pas de KeyguardManager") }
        p.ouvre(Panneau.RECHERCHE)
        assertEquals(Panneau.RECHERCHE, p.ouvert.value)
    }
}
