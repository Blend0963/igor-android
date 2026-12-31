package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.theme.ThemeIgor
import java.io.File

/** Les fonds des widgets sont écrits en XML, hors de portée de [ThemeIgor] : ils doivent en garder les gris (croquis 182). */
class FondsWidgetTest {
    private fun couleurs(chemin: String) = Regex("\"#(?:[0-9A-Fa-f]{2})?([0-9A-Fa-f]{6})\"|>#(?:[0-9A-Fa-f]{2})?([0-9A-Fa-f]{6})<").findAll(File("src/main/res/$chemin").readText())
        .map { (it.groupValues[1] + it.groupValues[2]).uppercase() }.toList()
    private fun hex(c: Long) = "%06X".format(c and 0xFFFFFF)

    @Test fun `aucun gris bleuté`() {
        val fichiers = File("src/main/res/drawable").list()!!.filter { it.startsWith("widget_") && it != MUSIQUE }.map { "drawable/$it" } + "values/colors.xml"
        assertTrue(fichiers.size >= 2)
        for (f in fichiers) for (c in couleurs(f)) assertTrue("$f : #$c", c.substring(0, 2) == c.substring(2, 4) && c.substring(2, 4) == c.substring(4, 6))
    }

    /** Le seul fond coloré : le violet de la musique, tel que validé au croquis 243. */
    @Test fun `le violet du widget Musique`() = assertEquals(listOf("3A3350", "282533", "262330"), couleurs("drawable/$MUSIQUE"))

    @Test fun `les mêmes gris que le thème`() {
        assertEquals(hex(ThemeIgor.MATIERE), couleurs("drawable/widget_fond_verre.xml").single())
        assertEquals(hex(ThemeIgor.MATIERE), couleurs("values/colors.xml").single())
    }

    private companion object { const val MUSIQUE = "widget_fond_musique.xml" }
}
