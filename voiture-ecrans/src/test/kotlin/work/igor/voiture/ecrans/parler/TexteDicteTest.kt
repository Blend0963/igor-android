package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Demande 13 : ce que le bandeau de la dictée et l'écran « Parler » gardent d'un long texte (la fin, au début d'un mot). */
class TexteDicteTest {
    @Test fun `un texte court est montre entier, la partie confirmee a part`() {
        assertEquals(Triple(false, "Mets du", " lait"), finDicte("Mets du lait", "Mets du"))
        // Une partie « confirmée » qui n'est pas le début : tout est provisoire.
        assertEquals(Triple(false, "", "Mets du lait"), finDicte("Mets du lait", "Achète"))
    }

    @Test fun `un long texte garde sa fin, au debut d'un mot`() {
        val t = (1..80).joinToString(" ") { "mot$it" }
        val (coupe, clair, reste) = finDicte(t, t.substring(0, 100))
        assertTrue(coupe)
        assertEquals("", clair)
        assertTrue(reste.length <= DICTEE_MONTREE)
        assertTrue(reste.startsWith("mot"))
        assertTrue(t.endsWith(reste))
    }

    @Test fun `la partie confirmee qui deborde dans la fin reste claire`() {
        val t = "a".repeat(300) + " fin du texte"
        val (coupe, clair, reste) = finDicte(t, t.substring(0, 305))
        assertTrue(coupe)
        assertEquals(t.substring(0, 305).takeLast(clair.length), clair)
        assertEquals(t.substring(305), reste)
    }

    @Test fun `l'ecran Parler garde la fin d'une longue phrase`() {
        assertEquals("quel temps fera-t-il demain", phraseEcoute(" quel temps fera-t-il demain "))
        val p = "rappelle-moi demain matin d'appeler le garage pour la révision de la voiture et de passer prendre le pain en rentrant"
        val q = phraseEcoute(p)
        assertTrue(q.startsWith("… "))
        assertTrue(p.endsWith(q.removePrefix("… ")))
        assertTrue(q.length <= PHRASE_ECOUTE_MAX + 2)
    }
}
