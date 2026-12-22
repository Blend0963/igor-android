package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les icônes au trait du téléphone (croquis 172) : lues par le nom que donne le site, avec ou sans « mdi: ». */
class IconesTraitTest {
    @Test fun `le nom du site se lit avec ou sans son prefixe`() {
        assertNotNull(IconesTrait.de("mdi:lightbulb")); assertNotNull(IconesTrait.de("lightbulb"))
        assertEquals(IconesTrait.de("mdi:window-shutter")!!.trait, IconesTrait.de("window-shutter-open")!!.trait)
        assertNull(IconesTrait.de(null)); assertNull(IconesTrait.de("mdi:sony-playstation")); assertNull(IconesTrait.de(""))
    }

    @Test fun `un trace ne contient que des commandes de chemin, comme ceux du site`() {
        val sur = Regex("^[MmLlHhVvCcSsQqTtAaZz0-9eE.,+\\- ]{1,12000}$")
        for ((n, t) in IconesTrait.TRACES) for (d in listOf(t.trait, t.plein).filter { it.isNotEmpty() }) assertTrue("$n : $d", sur.matches(d))
        assertTrue(IconesTrait.TRACES.size >= 40)
    }
}
