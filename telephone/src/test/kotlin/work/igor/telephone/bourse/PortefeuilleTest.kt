package work.igor.telephone.bourse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.LigneCalculee
import work.igor.commun.bourse.LignePortefeuille
import work.igor.commun.bourse.Portefeuille
import work.igor.commun.bourse.TotalPortefeuille
import work.igor.telephone.widgets.PagesBourse

class PortefeuilleTest {
    private val valeurs = listOf(
        LigneBourse("Air Liquide", "AI.PA", 136.76, "€", -0.85, true, listOf(135.0, 136.76)),
        LigneBourse("S&P 500", "^GSPC", 6012.4, "pts", 0.42, true, emptyList()),
    )
    private val pf = Portefeuille(
        listOf(LigneCalculee("Air Liquide", 42.5, 112.64, 4787.2, 5812.3, 1025.1, 21.41, -0.85, "EUR"),
            LigneCalculee("Nvidia", 3.0, 90.0, 270.0, null, null, null, null, null)),
        TotalPortefeuille(4787.2, 5812.3, 1025.1, 21.41, -0.85), 1, "EUR")

    @Test fun `le portefeuille en tete avec montants et valeurs manquantes`() {
        val p = PagesBourse.de(valeurs, pf, masque = false)
        assertEquals(3, p.size)
        assertEquals("Portefeuille", p[0].nom)
        assertTrue(p[0].sous!!, p[0].sous!!.startsWith("+") && p[0].sous!!.endsWith("€ depuis l'achat · sans 1 valeur"))
        assertTrue(p[0].prix, p[0].prix.contains("5") && p[0].prix.endsWith("€"))
        assertEquals("+21,41 %", p[0].variation)
        assertEquals("Air Liquide", p[1].nom); assertEquals("+21,41 % depuis l'achat", p[1].sous); assertNull(p[2].sous)
        assertEquals("S&P 500", p[2].nom)
    }

    @Test fun `montants masques il ne reste que des pourcentages`() {
        val p = PagesBourse.de(valeurs, pf, masque = true)
        assertEquals("+21,41 %", p[0].variation); assertEquals("", p[0].prix)
        assertFalse(p.any { it.nom.contains("€") || it.sous.orEmpty().contains("€") || it.prix.contains("5 812") || it.variation.contains("€") || it.description.contains("€") })
    }

    @Test fun `sans portefeuille ni ligne la bande reste celle des valeurs`() {
        assertEquals(2, PagesBourse.de(valeurs, null, false).size)
        assertEquals(2, PagesBourse.de(valeurs, pf.copy(lignes = emptyList(), total = null, manquantes = 0), false).size)
    }

    @Test fun `la saisie lit la virgule et refuse les nombres faux`() {
        assertEquals(42.5, SaisiePortefeuille.nombre(" 42,5 ")!!, 0.0)
        assertEquals(1000.0, SaisiePortefeuille.nombre("1 000")!!, 0.0)
        assertNull(SaisiePortefeuille.nombre("0")); assertNull(SaisiePortefeuille.nombre("-3")); assertNull(SaisiePortefeuille.nombre("1e3")); assertNull(SaisiePortefeuille.nombre("abc"))
        val fav = listOf("Air Liquide", "Nvidia", "Or")
        assertEquals(listOf(LignePortefeuille("Air Liquide", 42.5, 112.64)),
            SaisiePortefeuille.lignes(fav, mapOf("Air Liquide" to SaisieLigne("42,5", "112,64"), "Nvidia" to SaisieLigne("", ""))))
        assertNull(SaisiePortefeuille.lignes(fav, mapOf("Nvidia" to SaisieLigne("3", ""))))
        assertEquals(mapOf("Air Liquide" to SaisieLigne("42,5", "112,64"), "Nvidia" to SaisieLigne("3", "90")), SaisiePortefeuille.depuis(pf))
    }
}
