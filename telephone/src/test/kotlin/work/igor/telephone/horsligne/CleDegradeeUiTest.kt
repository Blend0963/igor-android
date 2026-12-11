package work.igor.telephone.horsligne

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.degrade.ApercuDegrade

class CleDegradeeUiTest {
    @Test fun `l'etat de l'ecran ne se decrit jamais avec la cle tapee`() {
        val ui = CleDegradeeUi(ApercuDegrade(ApercuDegrade.Sorte.SITE, null, false), saisie = true, edition = true, tape = "cle-inventee-tapee-0001")
        assertFalse(ui.toString().contains("cle-inventee"))
        assertTrue(ui.toString().contains("edition=true"))
    }
}
