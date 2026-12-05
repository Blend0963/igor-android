package work.igor.commun.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Lire à voix haute » : la voix saute le code, les liens et les tableaux, et dit le reste par morceaux que le site accepte. */
class LireAVoixHauteTest {
    @Test fun `code, links and tables are skipped, the words kept`() {
        val t = """
            ## Ce qui ressort
            Le **bureau** monte de 58 % : voir [le graphique](https://example.invalid/x).
            ```bash
            rm -rf /
            ```
            | Pièce | kWh |
            |---|---|
            | Salon | 15 |
            Plus de détails sur https://example.invalid/y ici.
            Utilisez `ls` pour voir.
        """.trimIndent()
        assertEquals(listOf("Ce qui ressort. Le bureau monte de 58 % : voir le graphique. Plus de détails sur ici. Utilisez pour voir."), LireAVoixHaute.morceaux(t))
    }

    @Test fun `a long answer is cut between sentences, 600 characters at most`() {
        val phrase = "Une phrase de taille moyenne pour l'essai. "
        val t = phrase.repeat(40)
        val m = LireAVoixHaute.morceaux(t)
        assertTrue(m.size > 1)
        assertTrue(m.all { it.length <= LireAVoixHaute.MAX })
        assertTrue(m.all { it.endsWith(".") })
        assertEquals(t.trim().replace(Regex("\\s+"), " "), m.joinToString(" "))
    }

    @Test fun `a sentence longer than the limit is cut on a space`() {
        val t = ("mot ".repeat(400)).trim()
        val m = LireAVoixHaute.morceaux(t)
        assertTrue(m.all { it.length <= LireAVoixHaute.MAX && !it.startsWith(" ") })
        assertEquals(t, m.joinToString(" "))
    }

    @Test fun `nothing to say gives nothing`() {
        assertEquals(emptyList<String>(), LireAVoixHaute.morceaux("```\ncode\n```"))
    }
}
