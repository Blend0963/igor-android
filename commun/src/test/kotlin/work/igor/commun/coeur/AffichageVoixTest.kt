package work.igor.commun.coeur

import org.junit.Assert.assertEquals
import org.junit.Test

/** L'assistant vocal ne montre jamais de Markdown brut (un tableau, des étoiles, des dièses) : même logique que la voix. */
class AffichageVoixTest {
    @Test fun `un texte sans marque est montre tel quel`() {
        val t = "Il fait 21 °C au salon.\nLe chauffage est à 19 °C > 18 °C, c'est_normal."
        assertEquals(t, LireAVoixHaute.affiche(t))
    }

    @Test fun `les marques, titres et tableaux sont retires, les lignes gardees`() {
        val t = """
            ## Consommation
            Le **bureau** monte de 58 %.
            | Pièce | kWh |
            |---|---|
            | Salon | 15 |
            - Voir [le graphique](https://example.invalid/x)
        """.trimIndent()
        assertEquals("Consommation\nLe bureau monte de 58 %.\nVoir le graphique", LireAVoixHaute.affiche(t))
    }

    @Test fun `seulement un tableau - rien de brut`() {
        assertEquals("", LireAVoixHaute.affiche("| a | b |\n|---|---|\n| 1 | 2 |"))
    }
}
