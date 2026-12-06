package work.igor.commun.musique

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La phrase dite d'après ce qui joue (miroir de `musique/phrase.ts` du cœur). Titres et artistes inventés. */
class PhraseMusiqueTest {
    @Test fun `titre et artiste donnent la phrase`() {
        assertEquals("C'est Les Oiseaux du matin, de Lune Rousse.", PhraseMusique.de("Les Oiseaux du matin", "Lune Rousse"))
    }

    @Test fun `il faut un titre ET un artiste`() {
        assertNull(PhraseMusique.de(null, "Lune Rousse"))
        assertNull(PhraseMusique.de("Les Oiseaux", null))
        assertNull(PhraseMusique.de("   ", "Lune Rousse"))
        assertNull(PhraseMusique.de("Les Oiseaux", " "))
    }

    @Test fun `remaster, version, live et feat sont retires du titre`() {
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.de("Le Phare (Remastered 2011)", "Lune Rousse"))
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.de("Le Phare - Radio Edit", "Lune Rousse"))
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.de("Le Phare [Live à Lyon]", "Lune Rousse"))
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.de("Le Phare (feat. Paul Brun)", "Lune Rousse"))
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.de("Le Phare (feat. Paul Brun) - 2009 Remaster", "Lune Rousse"))
        // Une parenthèse qui fait partie du titre reste.
        assertEquals("C'est Le Phare (de nuit), de Lune Rousse.", PhraseMusique.de("Le Phare (de nuit)", "Lune Rousse"))
    }

    @Test fun `deux artistes donnent A et B, au-dela les deux premiers`() {
        assertEquals("C'est X, de A et B.", PhraseMusique.de("X", listOf("A", "B")))
        assertEquals("C'est X, de A et B.", PhraseMusique.de("X", listOf("A", " ", "B", "C")))
        assertNull(PhraseMusique.de("X", emptyList()))
    }

    @Test fun `ni controle, ni invisible, ni guillemets, et des longueurs bornees`() {
        val p = PhraseMusique.de("Le‮ Phare\u0007 « du soir »", "Lune​ \"Rousse\"")!!
        assertEquals("C'est Le Phare du soir, de Lune Rousse.", p)
        val long = PhraseMusique.de("t".repeat(500), "a".repeat(500))!!
        assertTrue(long.contains("t".repeat(120)))
        assertFalse(long.contains("t".repeat(121)))
        assertTrue(long.contains("a".repeat(80)))
        assertFalse(long.contains("a".repeat(81)))
    }

    @Test fun `un titre qui n'est que du nettoyage ne donne rien`() {
        assertNull(PhraseMusique.de("(Remastered)", "Lune Rousse"))
    }

    @Test fun `ce qui joue - accepte seulement en lecture, avec titre et artiste, et pas le nom d'une station`() {
        assertEquals("C'est Le Phare, de Lune Rousse.", PhraseMusique.deCeQuiJoue("Deezer", "Le Phare", "Lune Rousse", joue = true))
        // En pause au moment de la question : ce n'est peut-être pas ce qu'on entend.
        assertNull(PhraseMusique.deCeQuiJoue("Deezer", "Le Phare", "Lune Rousse", joue = false))
        assertNull(PhraseMusique.deCeQuiJoue("Radio", null, "Lune Rousse", joue = true))
        assertNull(PhraseMusique.deCeQuiJoue("Radio", "Le Phare", null, joue = true))
        // La radio qui publie le nom de la station comme titre.
        assertNull(PhraseMusique.deCeQuiJoue("Radio Lune", "Radio Lune", "Lune FM", joue = true))
        assertNull(PhraseMusique.deCeQuiJoue("radio lune", " Radio Lune ", "Lune FM", joue = true))
    }
}
