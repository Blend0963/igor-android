package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeTrajet

/** Le relief selon l'usage (conception GPS du 10 décembre 2026, § 5). */
class ReliefTest {
    private fun auto(u: UsageCarte) = Relief.allume(ModeRelief.AUTO, u)

    @Test fun `toujours et jamais ont le dernier mot`() {
        assertTrue(Relief.allume(ModeRelief.TOUJOURS, UsageCarte(trajet = ModeTrajet.VOITURE)))
        assertFalse(Relief.allume(ModeRelief.JAMAIS, UsageCarte(seance = true, themeRandonnee = true)))
    }

    @Test fun `auto allume pour la montre, un trace GPX, la marche, le velo et le theme Randonnee`() {
        assertTrue(auto(UsageCarte(seance = true)))
        assertTrue(auto(UsageCarte(traceAffiche = true)))
        assertTrue(auto(UsageCarte(trajet = ModeTrajet.A_PIED)))
        assertTrue(auto(UsageCarte(trajet = ModeTrajet.VELO)))
        assertTrue(auto(UsageCarte(themeRandonnee = true)))
    }

    @Test fun `auto eteint en guidage voiture et en transports, meme avec un trace affiche`() {
        assertFalse(auto(UsageCarte(trajet = ModeTrajet.VOITURE, traceAffiche = true, themeRandonnee = true)))
        assertFalse(auto(UsageCarte(trajet = ModeTrajet.TRANSPORTS)))
        assertFalse(auto(UsageCarte(trajetVoiture = true, themeRandonnee = true)))
        // La séance de la montre ouverte l'emporte (on la regarde, on ne conduit pas).
        assertTrue(auto(UsageCarte(seance = true, trajetVoiture = true)))
    }

    @Test fun `ailleurs, auto suit le theme`() {
        assertFalse(auto(UsageCarte()))
        assertTrue(auto(UsageCarte(themeRandonnee = true)))
    }

    @Test fun `le reglage d avant est relu - calque allume Auto, eteint Jamais`() {
        assertEquals(ModeRelief.AUTO, ReglagesCarte.lis("v=2;theme=igor;eclairage=auto;calques=trafic,relief,trajets;vue=3d").relief)
        assertEquals(ModeRelief.JAMAIS, ReglagesCarte.lis("v=2;theme=igor;eclairage=auto;calques=trafic,trajets;vue=3d").relief)
        assertEquals(ModeRelief.AUTO, ReglagesCarte.lis("v=2;theme=igor").relief)
        // Le calque n'est plus gardé parmi les calques.
        assertFalse(Calque.RELIEF in ReglagesCarte.lis("calques=trafic,relief").calques)
        // Le nouveau réglage, écrit puis relu.
        for (m in ModeRelief.entries) {
            val r = ReglagesCarte(relief = m, perso = "0123456789ab")
            assertEquals(r, ReglagesCarte.lis(r.enTexte()))
        }
        // Auto s'écrit comme avant : le texte par défaut ne change pas.
        assertEquals("v=2;theme=igor;eclairage=auto;calques=trafic,relief,trajets;vue=3d", ReglagesCarte().enTexte())
        assertEquals(ModeRelief.JAMAIS, ReglagesCarte.lis("calques=trafic,relief;relief=jamais").relief)
    }
}
