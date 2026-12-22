package work.igor.explorer.ecrans.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/** Les pictogrammes au trait d'Explorer (croquis 172) : chacun remplace un pictogramme qui existe déjà par son nom. */
class PictosTraitTest {
    @Test fun `chaque trace porte le nom d'un pictogramme d'Explorer`() {
        // « arrow-right » n'existe qu'au trait (la flèche entre deux heures, croquis 172).
        for (n in PictosTrait.TRACES.keys) assertTrue(n, n in Pictos.CHEMINS || n in PictosLieux.CHEMINS || n == "arrow-right")
        assertTrue(PictosTrait.TRACES.size >= 40)
    }

    @Test fun `un trace commence par M et ne contient que des commandes de chemin`() {
        for ((n, t) in PictosTrait.TRACES) for (d in listOf(t.trait, t.plein).filter { it.isNotEmpty() }) {
            assertTrue("$n : $d", d.first() == 'M' || d.first() == 'm')
            assertTrue("$n : caractère inattendu", d.all { it in "MmLlHhVvCcSsQqTtAaZz0123456789.,- e" })
        }
    }
}
