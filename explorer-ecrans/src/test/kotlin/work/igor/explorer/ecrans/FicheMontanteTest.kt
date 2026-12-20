package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.explorer.ecrans.sport.appli.FicheMontante

/** La fiche d'une séance défile comme une page (comme l'ancien onglet Sport) : elle monte d'abord, puis son contenu. */
class FicheMontanteTest {
    private val min = 500f
    private val max = 1000f

    @Test fun `le doigt monte la fiche monte avant le contenu`() {
        // delta négatif : le doigt remonte ; la fiche prend 300 px, il ne reste rien au contenu.
        assertEquals(-300f, FicheMontante.avantLeContenu(600f, -300f, max), 0.01f)
        assertEquals(900f, FicheMontante.hauteur(600f, -300f, min, max), 0.01f)
    }

    @Test fun `la fiche en haut laisse defiler le contenu`() {
        assertEquals(0f, FicheMontante.avantLeContenu(max, -200f, max), 0.01f)
    }

    @Test fun `la fiche prend juste ce qui manque pour arriver en haut`() {
        assertEquals(-100f, FicheMontante.avantLeContenu(900f, -400f, max), 0.01f)
        assertEquals(max, FicheMontante.hauteur(900f, -400f, min, max), 0.01f)
    }

    @Test fun `contenu revenu au debut la fiche redescend sans passer sous sa place`() {
        assertEquals(200f, FicheMontante.apresLeContenu(800f, 200f, min), 0.01f)
        assertEquals(300f, FicheMontante.apresLeContenu(800f, 900f, min), 0.01f)
        assertEquals(0f, FicheMontante.apresLeContenu(min, 200f, min), 0.01f)
        assertEquals(min, FicheMontante.hauteur(800f, 900f, min, max), 0.01f)
    }
}
