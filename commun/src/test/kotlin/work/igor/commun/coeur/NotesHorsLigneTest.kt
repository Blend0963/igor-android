package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le texte d'une note découpé pour l'écran, et la file des gestes faits hors ligne. */
class NotesHorsLigneTest {
    private val corps = "# Courses\n\n## Frais\n- [ ] lait (2 l)\n- [x] beurre\n\n## Divers\n* [X] piles\n- une puce\nDu texte"

    @Test fun `the text is cut into titles, boxes, bullets and text`() {
        val l = LignesNote.decoupe(corps)
        assertEquals(LigneNote.Titre(1, "Courses"), l[0])
        assertEquals(LigneNote.Vide, l[1])
        assertEquals(LigneNote.Titre(2, "Frais"), l[2])
        assertEquals(LigneNote.Case(3, false, "lait (2 l)"), l[3])
        assertEquals(LigneNote.Case(4, true, "beurre"), l[4])
        assertEquals(LigneNote.Case(7, true, "piles"), l[7])
        assertEquals(LigneNote.Puce("une puce"), l[8])
        assertEquals(LigneNote.Texte("Du texte"), l[9])
    }

    @Test fun `toggling a box changes only that line`() {
        val b = LignesNote.bascule(corps, 3)
        assertTrue(b.lines()[3] == "- [x] lait (2 l)")
        assertEquals(corps, LignesNote.bascule(b, 3))
        // Une ligne qui n'est pas une case : rien ne change.
        assertEquals(corps, LignesNote.bascule(corps, 8))
        assertEquals(corps, LignesNote.bascule(corps, 99))
        assertEquals(1 to 3, LignesNote.compte(corps).let { it.first to it.second })
    }

    @Test fun `an item is found by its key, without case, accents or article`() {
        assertEquals(3, LignesNote.ligneDe(corps, "Lait"))
        assertEquals(4, LignesNote.ligneDe(corps, "du Beurre"))
        assertEquals(-1, LignesNote.ligneDe(corps, "pain"))
        assertEquals("oeuf", LignesNote.cle("Les Œufs"))
        assertEquals("epinard", LignesNote.cle("des épinards"))
        assertEquals("lait", LignesNote.cle("2 litres de lait (demi-écrémé)"))
    }

    @Test fun `offline gestures are applied to the copy at once`() {
        val c1 = LignesNote.applique(corps, OpListe.Coche("lait"))
        assertTrue(c1.lines()[3].startsWith("- [x]"))
        val c2 = LignesNote.applique(c1, OpListe.Ajoute("pain"))
        assertEquals("- [ ] pain", c2.lines().last())
        // Déjà là : pas de doublon.
        assertEquals(c2, LignesNote.applique(c2, OpListe.Ajoute("Pain")))
        val c3 = LignesNote.applique(c2, OpListe.VidePanier)
        assertTrue("beurre" !in c3 && "piles" !in c3 && "lait" !in c3)
    }

    @Test fun `the queue keeps order, stops on a network failure and drops lasting refusals`() = runTest {
        val f = FileNotes.lis("")
            .ajoute(Attente.Cree(NouvelleNote("tel-00000001", "# A")))
            .ajoute(Attente.Ops("note-0002", listOf(OpListe.Coche("lait"))))
            .ajoute(Attente.Envoie("note-0003", "# B", 4))
        assertEquals(f, FileNotes.lis(f.texte()))
        val faits = mutableListOf<String>()
        // Le deuxième geste est refusé pour de bon (404) ; le troisième ne passe pas (réseau) et reste.
        val r = f.rejoue { a ->
            faits += a::class.simpleName!!
            when (a) {
                is Attente.Cree -> Unit
                is Attente.Ops -> throw work.igor.commun.SiteException(404, "Cette note n'existe plus.")
                is Attente.Envoie -> throw java.io.IOException("coupé")
            }
        }
        assertEquals(listOf("Cree", "Ops", "Envoie"), faits)
        assertEquals(1, r.faits)
        assertEquals(listOf("Cette note n'existe plus."), r.refus)
        assertEquals(1, r.reste.attente.size)
        assertTrue(r.reste.attente[0] is Attente.Envoie)
        // Un 503 aussi garde le geste.
        val r2 = r.reste.rejoue { throw work.igor.commun.SiteException(503, "pas prêt") }
        assertEquals(1, r2.reste.attente.size)
        assertTrue(FileNotes.lis("{pas du json").attente.isEmpty())
    }

    @Test fun `two of our own sends from the same version chain their base`() {
        val v = SuiteVersions()
        // Deux modifications faites depuis la version 3, avant toute réponse.
        assertEquals(3, v.base("n1", 3))
        v.recu("n1", envoyee = 3, nouvelle = 4)
        assertEquals(4, v.base("n1", 3))
        v.recu("n1", envoyee = 4, nouvelle = 5)
        assertEquals(5, v.base("n1", 3))
        assertEquals(5, v.base("n1", 4))
        // Une opération de liste à nous fait avancer aussi.
        v.recu("n1", envoyee = null, nouvelle = 6)
        assertEquals(6, v.base("n1", 3))
        // Une version que nous n'avons pas dépassée nous-mêmes reste telle quelle (le changement d'ailleurs sera fusionné).
        assertEquals(9, v.base("n1", 9))
        // Une autre note n'est pas touchée.
        assertEquals(3, v.base("n2", 3))
    }
}
