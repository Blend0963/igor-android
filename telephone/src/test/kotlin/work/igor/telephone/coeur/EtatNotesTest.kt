package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote

class EtatNotesTest {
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
}
