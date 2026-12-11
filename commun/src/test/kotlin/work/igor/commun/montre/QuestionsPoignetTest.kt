package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Wire

/** Les questions toutes faites de la montre (conception « Finir la montre », § 2) : 5 au plus, 60 caractères au plus. */
class QuestionsPoignetTest {
    @Test fun `the defaults of the design, in order`() {
        assertEquals(listOf("Rentrer", "Météo ?", "Prochain rendez-vous ?", "La maison ?", "Mes listes ?"), QuestionsPoignet.DEFAUTS)
        assertEquals(QuestionsPoignet.DEFAUTS, QuestionsPoignet.garde(QuestionsPoignet.DEFAUTS))
        assertEquals(5, QuestionsPoignet.MAX)
        assertEquals(Wire.REPONSE_MAX, QuestionsPoignet.LONGUEUR_MAX)
    }

    @Test fun `five questions at most, sixty characters at most, no blank, no double`() {
        val l = QuestionsPoignet.garde(listOf(" Météo ? ", "", "   ", "météo ?", "A", "B", "C", "D", "E", "F"))
        assertEquals(listOf("Météo ?", "A", "B", "C", "D"), l)
        val longue = "x".repeat(80)
        assertEquals(60, QuestionsPoignet.garde(listOf(longue)).single().length)
    }

    @Test fun `a question is plain text on one line`() {
        assertEquals("Il pleut demain ?", QuestionsPoignet.propre("Il\npleut\t demain​ ?\u0007"))
        // Un emoji n'est jamais coupé en deux.
        val q = "a".repeat(59) + "😀"
        assertEquals("a".repeat(59), QuestionsPoignet.propre(q))
    }

    @Test fun `the editor says what is wrong`() {
        assertNull(QuestionsPoignet.probleme("Météo ?"))
        assertEquals("60 caractères au plus.", QuestionsPoignet.probleme("x".repeat(61)))
        assertNull(QuestionsPoignet.probleme("x".repeat(60)))
        assertEquals("Une question vide ne part pas.", QuestionsPoignet.probleme("   "))
    }

    @Test fun `rentrer is recognised, on foot by default, by bike when said`() {
        assertEquals(ModeRentrer.PIED, QuestionsPoignet.rentrer("Rentrer"))
        assertEquals(ModeRentrer.PIED, QuestionsPoignet.rentrer("rentrer !"))
        assertEquals(ModeRentrer.PIED, QuestionsPoignet.rentrer("Rentrer à pied"))
        assertEquals(ModeRentrer.VELO, QuestionsPoignet.rentrer("Rentrer à vélo"))
        assertEquals(ModeRentrer.VELO, QuestionsPoignet.rentrer("RENTRER EN VELO"))
        assertNull(QuestionsPoignet.rentrer("Météo ?"))
        assertNull(QuestionsPoignet.rentrer("Quand rentrer ?"))
        assertNull(QuestionsPoignet.rentrer("Rentrerons-nous ?"))
    }

    @Test fun `only a question of today is followed`() {
        val q = QuestionsPoignet.DEFAUTS
        assertEquals(QuestionsPoignet.Suite.Rentrer(ModeRentrer.PIED), QuestionsPoignet.suite("Rentrer", q))
        assertEquals(QuestionsPoignet.Suite.Poser("Météo ?"), QuestionsPoignet.suite("Météo ?", q))
        // Une ancienne question (les réglages ont changé), un texte vide ou absent : rien n'est posé.
        assertEquals(QuestionsPoignet.Suite.Rien, QuestionsPoignet.suite("Ouvre le portail", q))
        assertEquals(QuestionsPoignet.Suite.Rien, QuestionsPoignet.suite(null, q))
        assertEquals(QuestionsPoignet.Suite.Rien, QuestionsPoignet.suite("", q))
        assertEquals(QuestionsPoignet.Suite.Rien, QuestionsPoignet.suite("Rentrer", emptyList()))
    }

    @Test fun `the answer is cut at 240 characters, on a word`() {
        assertEquals("Il fait 12 °C.", QuestionsPoignet.coupe("  Il fait   12 °C.  "))
        val long = ("Demain il fera beau sur toute la région, avec un vent faible. ").repeat(8)
        val c = QuestionsPoignet.coupe(long)
        assertTrue(c.length <= 240)
        assertTrue(c.endsWith("…"))
        assertTrue(long.startsWith(c.removeSuffix("…")))
        assertTrue(!c.removeSuffix("…").endsWith(" "))
        // Un seul mot trop long est coupé net.
        assertEquals(240, QuestionsPoignet.coupe("x".repeat(500)).length)
        // Rien de Markdown ; les lignes restent, sans ligne vide (le petit écran de la montre).
        assertEquals("Courses :\n- lait\n- pain", QuestionsPoignet.coupe("**Courses** :\n\n\n- lait\n- `pain`"))
        assertEquals("Igor n'a rien répondu.", QuestionsPoignet.coupe("   "))
    }

    @Test fun `the notifications keep the questions as answers`() {
        val q = listOf("Rentrer", "Météo ?")
        val a = QuestionsPoignet.accueil(q, 7)
        assertEquals(QuestionsPoignet.ID, a.id)
        assertEquals("Igor", a.titre)
        assertEquals(q, a.reponses)
        assertEquals(7, a.quand)
        val r = QuestionsPoignet.reponse("Il fait beau.", q, 8)
        assertEquals("Il fait beau.", r.texte)
        assertEquals(q, r.reponses)
        assertEquals(QuestionsPoignet.ID, r.id)
        val t = QuestionsPoignet.attente("Météo ?", q, 9)
        assertEquals("Météo ?\nIgor réfléchit…", t.texte)
        assertEquals(q, t.reponses)
    }

    @Test fun `the questions are kept in the watch settings, absent means the defaults`() {
        assertEquals(QuestionsPoignet.DEFAUTS, ReglagesMontre().questions)
        assertEquals(QuestionsPoignet.DEFAUTS, ReglagesMontre.lis("{}").questions)
        assertEquals(QuestionsPoignet.DEFAUTS, ReglagesMontre.lis("""{"questions":"Météo"}""").questions)
        val r = ReglagesMontre(questions = listOf("Météo ?", "Rentrer à vélo"))
        assertEquals(r, ReglagesMontre.lis(r.json()))
        // Toutes retirées : la notification « Igor » s'en va (liste vide gardée telle quelle).
        assertEquals(emptyList<String>(), ReglagesMontre.lis(ReglagesMontre(questions = emptyList()).json()).questions)
        // Relues avec les mêmes règles.
        assertEquals(listOf("A", "B", "C", "D", "E"), ReglagesMontre.lis("""{"questions":["A","B","C","D","E","F",3,""]}""").questions)
    }
}
