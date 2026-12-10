package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les réglages de M2 : ce que la montre fait de plus, gardés sur le téléphone, et le retour sur le mur (site). */
class ReglagesM2Test {
    @Test fun `par defaut, meteo, musique, trouver et fleches allumes, la maison eteinte`() {
        val r = ReglagesMontre()
        assertTrue(r.meteo); assertTrue(r.musique); assertTrue(r.trouverTelephone); assertTrue(r.flechesGuidage)
        assertFalse(r.maisonPoignet)
        assertEquals(emptyList<String>(), r.maisonTuiles)
    }

    @Test fun `les nouveaux reglages font l'aller et retour`() {
        val r = ReglagesMontre(meteo = false, musique = false, trouverTelephone = false, flechesGuidage = false, maisonPoignet = true,
            maisonTuiles = listOf("light.salon", "cover.volet"))
        assertEquals(r, ReglagesMontre.lis(r.json()))
    }

    @Test fun `des reglages de M1, sans les nouveaux champs, prennent les valeurs par defaut`() {
        val r = ReglagesMontre.lis("""{"messages":false,"synchroMin":30}""")
        assertFalse(r.messages)
        assertTrue(r.meteo); assertTrue(r.flechesGuidage); assertFalse(r.maisonPoignet)
    }

    @Test fun `les tuiles gardees, six au plus, jamais une serrure ni l'alarme, jamais un nom illisible`() {
        val r = ReglagesMontre.lis("""{"maisonTuiles":["light.a","lock.porte","alarm_control_panel.maison","Pas Un Id","light.a",
            "light.b","light.c","light.d","light.e","light.f","light.g", 3]}""")
        assertEquals(listOf("light.a", "light.b", "light.c", "light.d", "light.e", "light.f"), r.maisonTuiles)
    }

    @Test fun `un champ faux prend sa valeur par defaut`() {
        val r = ReglagesMontre.lis("""{"meteo":"non","maisonPoignet":1,"maisonTuiles":"light.a"}""")
        assertTrue(r.meteo); assertFalse(r.maisonPoignet); assertEquals(emptyList<String>(), r.maisonTuiles)
    }

    @Test fun `le retour sur le mur, faux par defaut, lu avec tolerance et ecrit`() {
        assertFalse(ReglagesSite().murRetour)
        assertFalse(LecturesSite.reglages("""{"seuilHaut":120}""")!!.murRetour)
        assertTrue(LecturesSite.reglages("""{"reglages":{"seuilHaut":120,"murRetour":true}}""")!!.murRetour)
        assertFalse(LecturesSite.reglages("""{"murRetour":"oui"}""")!!.murRetour)
        assertTrue(ReglagesSite(murRetour = true).json().contains("\"murRetour\":true"))
        assertTrue(ReglagesSite().json().contains("\"murRetour\":false"))
    }
}
