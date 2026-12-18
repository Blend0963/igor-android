package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les panneaux du contrat `ouvre` (site 0.95.0). */
class OuvrePanneauTest {
    @Test fun panneauxDeLaListe() {
        for (p in listOf("maj", "appareils", "meteo", "reveil", "bourse")) assertEquals(Ouvre.Panneau(p), Ouvre.lis("panneau/$p"))
        assertEquals("panneau/maj", Ouvre.Panneau("maj").texte)
    }

    @Test fun autreChoseRefuse() {
        for (v in listOf("panneau/", "panneau/MAJ", "panneau/maj/x", "panneau/reglages", "panneau/maj ", "xpanneau/maj")) assertNull(v, Ouvre.lis(v))
    }
}
