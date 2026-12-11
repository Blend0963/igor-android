package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote

class EtatNotesTest {
    @Test fun `ajouter coupe une phrase dite comme une liste collee, une ligne par article`() {
        assertEquals(listOf("lait", "pain", "œufs"), SaisieListe.elements("lait, pain et œufs"))
        assertEquals(listOf("lait", "pain", "2 kg de pommes", "beurre"),
            SaisieListe.elements("- [ ] lait\n- [x] pain\r\n• 2 kg de pommes\n\n* beurre\n"))
        assertEquals(listOf("café"), SaisieListe.elements("  1. café  "))
        assertEquals(emptyList<String>(), SaisieListe.elements(" \n - \n"))
    }

    private fun note(id: String, corps: String, modifiee: Long, sorte: SorteNote = SorteNote.NOTE, epinglee: Boolean = false, supprimee: Long? = null, igor: NiveauIgor = NiveauIgor.FERMEE, local: Boolean = false) =
        Note(id, "anna", false, sorte, corps.lineSequence().first().removePrefix("# "), corps, listOf("maison"), epinglee, igor, local, 1, 0, modifiee, "site", false, supprimee)

    private val a = note("note-aaaa", "# Courses\n- [ ] lait\n- [x] pain", 10, SorteNote.LISTE)
    private val b = note("note-bbbb", "# Idées\nUne expo", 30)
    private val c = note("note-cccc", "# Épinglée\ntexte", 5, epinglee = true)
    private val d = note("note-dddd", "# Jetée\ntexte", 50, supprimee = 60)

    @Test fun `pinned first, then the newest, without the trash`() {
        assertEquals(listOf("note-cccc", "note-bbbb", "note-aaaa"), NotesEtat(notes = listOf(a, b, c, d)).visibles().map { it.id })
    }

    @Test fun `the search ignores case and accents`() {
        assertEquals(listOf("note-cccc"), NotesEtat(notes = listOf(a, b, c), recherche = "EPINGL").visibles().map { it.id })
        assertEquals(3, NotesEtat(notes = listOf(a, b, c), recherche = "maison").visibles().size)
    }

    @Test fun `the summary and the voice`() {
        assertEquals("1 à prendre", ResumeNote.sous(a))
        assertEquals("Une expo", ResumeNote.sous(b))
        assertEquals("fermée à Igor", ResumeNote.igor(b))
        assertEquals("Igor : lecture", ResumeNote.igor(b.copy(igor = NiveauIgor.LECTURE)))
        assertEquals("Igor : local", ResumeNote.igor(b.copy(igor = NiveauIgor.LECTURE, local = true)))
        assertEquals("Courses. Reste à prendre : lait.", ResumeNote.parole(a))
        assertEquals("Idées.\nUne expo", ResumeNote.parole(b))
    }

    @Test fun `le texte dicte s'ajoute a la saisie de la liste ouverte, rien n'est ajoute tout seul`() {
        val e = NotesEtat(notes = listOf(a, b), ouverte = a.id, saisie = "lait", dictee = true)
        val e1 = e.dicte("du pain et des œufs", a.id)
        assertEquals("lait du pain et des œufs", e1.saisie)
        assertFalse(e1.dictee)
        assertEquals(e.notes, e1.notes)
        assertTrue(e1.file.attente.isEmpty())
        // La note a changé entre-temps : le texte ne va pas dans une autre.
        assertEquals("", e.copy(ouverte = b.id, saisie = "").dicte("pain", a.id).saisie)
    }
}
