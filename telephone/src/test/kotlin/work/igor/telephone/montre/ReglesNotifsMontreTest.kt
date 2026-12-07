package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Privacy

/** Les règles pures des notifications envoyées à la montre. */
class ReglesNotifsMontreTest {
    @Test fun `un code de verification est masque dans le titre et le texte, comme sur l'autoradio`() {
        assertEquals(Privacy.HIDDEN to Privacy.HIDDEN, ReglesNotifsMontre.contenu("Code de vérification", "Votre code : 482 913"))
        assertEquals(Privacy.HIDDEN to Privacy.HIDDEN, ReglesNotifsMontre.contenu("Banque exemple", "Code de confirmation 5521"))
        assertEquals("Camille" to "On se retrouve à 18 h ?", ReglesNotifsMontre.contenu("Camille", "On se retrouve à 18 h ?"))
    }

    @Test fun `decrocher ou raccrocher seulement si un appel qui sonne a ete relaye a la montre`() {
        val appel = AppelRelaye()
        assertFalse(appel.peutAgir())
        appel.sonne("0|org.exemple.telephone|1|null|10001")
        assertTrue(appel.peutAgir())
        assertFalse(appel.fini("une autre clé"))
        assertTrue(appel.peutAgir())
        assertTrue(appel.fini("0|org.exemple.telephone|1|null|10001"))
        assertFalse(appel.peutAgir())
    }
}
