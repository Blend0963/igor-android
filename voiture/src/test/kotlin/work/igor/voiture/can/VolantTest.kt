package work.igor.voiture.can

import org.junit.Assert.*
import org.junit.Test
import work.igor.voiture.can.SuiviVolant.Companion.BOITIER
import work.igor.voiture.can.SuiviVolant.Companion.TELEPHONE

class VolantTest {
    private fun suivi() = SuiviVolant("igor", setOf("igor", "fabricant"))
    private fun SuiviVolant.va(p: String, a: Long = 0, appel: Boolean = false) = fenetre(p, "$p.Page", a, appel)

    @Test fun `le premier bouton fait ecouter Igor`() {
        val s = suivi(); s.va("igor")
        assertEquals(ActionVolant.Ecoute(true), s.va(TELEPHONE)); s.va("igor")
        assertEquals(ActionVolant.Ecoute(true), s.va(TELEPHONE))
        s.va("waze"); assertEquals(ActionVolant.Ecoute(false), s.va(TELEPHONE)); assertEquals("waze", s.avant)
    }
    @Test fun `jamais pendant un appel ni ouvert du doigt`() {
        val s = suivi(); s.va("igor")
        assertEquals(ActionVolant.Aucune, s.va(TELEPHONE, appel = true))
        s.ouvre(TELEPHONE, 1_000); assertEquals(ActionVolant.Aucune, s.va(TELEPHONE, 2_000))
        s.va("fabricant"); assertEquals(ActionVolant.Aucune, s.va(TELEPHONE)); assertEquals(ActionVolant.Aucune, s.va(TELEPHONE))
        assertEquals(ActionVolant.Aucune, suivi().va(TELEPHONE))
    }
    @Test fun `une ouverture attendue trop ancienne ne compte plus`() {
        val s = suivi(); s.va("igor"); s.ouvre(TELEPHONE, 1_000)
        assertEquals(ActionVolant.Ecoute(true), s.va(TELEPHONE, 9_000))
    }
    @Test fun `le volet de la voix par-dessus Waze laisse Waze devant`() {
        val s = suivi(); s.va("waze"); s.fenetre("igor", "work.igor.telephone.AskActivity", 0, false)
        assertEquals(ActionVolant.Ecoute(false), s.va(TELEPHONE)); assertEquals("waze", s.avant)
    }
    @Test fun `le second bouton ouvre le bord meme pendant un appel`() {
        val s = suivi(); s.va("waze")
        assertEquals(ActionVolant.Bord, s.va(BOITIER, appel = true))
    }
    @Test fun `un message ou la barre du systeme ne change rien`() {
        val s = suivi(); s.va("igor")
        s.va("com.android.systemui"); s.fenetre("autre", "android.widget.Toast\$TN", 0, false)
        assertEquals("igor", s.avant)
        assertEquals(ActionVolant.Aucune, s.fenetre(TELEPHONE, "android.app.Dialog", 0, false))
    }
    @Test fun `retour apres quinze secondes sans toucher`() {
        val r = RetourBord(true, 0); assertFalse(r.fini(14_999)); r.touche(10_000); assertFalse(r.fini(20_000)); assertTrue(r.fini(25_000))
        assertFalse(RetourBord(false, 0).fini(9_999_999))
    }
}
