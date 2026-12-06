package work.igor.clavier.noyau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojisTest {
    private fun symboles(q: String, max: Int = Emojis.MAX_SUGGESTIONS) = Emojis.cherche(q, max = max).map { it.symbole }

    @Test fun laTableEstChargee() {
        assertTrue("la table embarquée doit être lue", Emojis.TABLE.size > 100)
    }

    @Test fun requeteVideNeRendRien() {
        assertTrue(Emojis.cherche("").isEmpty())
        assertTrue(Emojis.cherche("   ").isEmpty())
    }

    @Test fun motsCourantsTrouventLeBonEmoji() {
        assertTrue("café → ☕", symboles("café").contains("☕"))
        assertTrue("chat → 🐱", symboles("chat").contains("🐱"))
        assertTrue("maison → 🏠", symboles("maison").contains("🏠"))
        assertTrue("voiture → 🚗", symboles("voiture").contains("🚗"))
        assertTrue("pizza → 🍕", symboles("pizza").contains("🍕"))
    }

    @Test fun lesAccentsNeChangentRien() {
        assertEquals(symboles("cafe"), symboles("café"))
        assertTrue(symboles("coeur").contains("❤️"))
        assertTrue(symboles("cœur").contains("❤️"))
    }

    @Test fun leMeilleurPasseDevant() {
        // « maison » : le mot est le nom entier de 🏠, qui passe donc devant « maison avec jardin ».
        assertEquals("🏠", symboles("maison").first())
        // « coeur » : un cœur vient en tête (plusieurs cœurs existent ; peu importe lequel, mais pas autre chose).
        assertTrue(Emojis.cherche("coeur").first().nom.contains("cœur"))
    }

    @Test fun laBarreNeDepassePasLaLimite() {
        val r = Emojis.cherche("c")
        assertTrue(r.size <= Emojis.MAX_SUGGESTIONS)
    }

    @Test fun motInconnuNeRendRien() {
        assertTrue(symboles("xyzzykeyboard").isEmpty())
    }

    @Test fun leChampDeRechercheMarchePareillement() {
        // Le champ de recherche du panneau cherche par le même moteur, avec plus de résultats.
        val r = Emojis.cherche("fleur", max = 20)
        assertTrue(r.size >= 2)
        assertTrue(r.all { it.nom.isNotEmpty() })
    }

    @Test fun lesCategoriesExistent() {
        val cats = Emojis.categories()
        assertTrue(cats.contains("Émotions"))
        assertTrue(cats.contains("Nourriture"))
        assertFalse(cats.isEmpty())
    }
}
