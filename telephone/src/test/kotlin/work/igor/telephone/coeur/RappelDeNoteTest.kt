package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Ouvre
import work.igor.commun.coeur.Attente
import work.igor.commun.coeur.ClientNotes
import work.igor.commun.coeur.FileNotes
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.NouvelleNote
import work.igor.commun.coeur.SorteNote
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** « Me le rappeler » dans une note (chantier § 5) : quand, et ce que dit le rappel. Données inventées. */
class RappelDeNoteTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun le(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun note(sorte: SorteNote = SorteNote.NOTE, local: Boolean = false, titre: String = "Banque", igor: NiveauIgor = NiveauIgor.LECTURE, corps: String = "# $titre\n- [ ] lait\n- [x] pain") =
        Note("3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c", "", false, sorte, titre, corps, emptyList(), false, igor, local, 1, 0, 0, "telephone", false)

    @Test fun `in one hour, this evening, tomorrow morning, a date`() {
        val m = le(11, 10, 12) + 30_000
        assertEquals(le(11, 11, 13), RappelDeNote.quand(QuandNote.DANS_1H, m, zone))
        assertEquals(le(11, 19), RappelDeNote.quand(QuandNote.CE_SOIR, m, zone))
        assertEquals(le(12, 8), RappelDeNote.quand(QuandNote.DEMAIN_MATIN, m, zone))
        assertEquals(le(15, 14, 30), RappelDeNote.quand(QuandNote.DATE, m, zone, LocalDate.of(2026, 12, 15), "14:30"))
        // Une date passée, ou une heure illisible : rien ne part.
        assertNull(RappelDeNote.quand(QuandNote.DATE, m, zone, LocalDate.of(2026, 12, 11), "09:00"))
        assertNull(RappelDeNote.quand(QuandNote.DATE, m, zone, LocalDate.of(2026, 12, 15), "25:00"))
        assertNull(RappelDeNote.quand(QuandNote.DATE, m, zone, null, "09:00"))
    }

    @Test fun `this evening is offered only before the evening`() {
        assertEquals(QuandNote.entries, RappelDeNote.choix(le(11, 17, 59), zone))
        assertEquals(listOf(QuandNote.DANS_1H, QuandNote.DEMAIN_MATIN, QuandNote.DATE), RappelDeNote.choix(le(11, 18, 30), zone))
        assertNull(RappelDeNote.quand(QuandNote.CE_SOIR, le(11, 18, 30), zone))
    }

    @Test fun `what the reminder says, the title, never the items, nothing of a private note`() {
        assertEquals("Banque", RappelDeNote.texte(note()))
        assertEquals("Courses", RappelDeNote.texte(note(SorteNote.LISTE, titre = "Courses")))
        assertEquals("Note privée", RappelDeNote.texte(note(local = true)))
        assertEquals(500, RappelDeNote.texte(note(titre = "x".repeat(800))).length)
    }

    @Test fun `a note closed to Igor says only « Votre note », even with a title line`() {
        assertEquals("Votre note", RappelDeNote.texte(note(igor = NiveauIgor.FERMEE)))
        assertEquals("Votre note", RappelDeNote.texte(note(SorteNote.LISTE, titre = "Courses", igor = NiveauIgor.FERMEE)))
        // Gardée au modèle local : « Note privée » d'abord.
        assertEquals("Note privée", RappelDeNote.texte(note(local = true, igor = NiveauIgor.FERMEE)))
        assertEquals("Banque", RappelDeNote.texte(note(igor = NiveauIgor.AJOUT)))
    }

    @Test fun `without a real title line, the first line of the text never goes on the lock screen`() {
        // Le site prend la première ligne comme titre quand il n'y a pas de ligne « # … ».
        val code = note(titre = "Code du portail 4521", corps = "Code du portail 4521\nderrière le pot")
        assertEquals("Note", RappelDeNote.texte(code))
        assertEquals("Liste", RappelDeNote.texte(note(SorteNote.LISTE, titre = "lait", corps = "- [ ] lait\n- [ ] pain")))
        // Un titre plus bas que la première ligne, ou un « #mot-clé » sans espace, n'en est pas un.
        assertEquals("Note", RappelDeNote.texte(note(titre = "4521", corps = "4521\n# Portail")))
        assertEquals("Note", RappelDeNote.texte(note(titre = "#portail 4521", corps = "#portail 4521")))
        assertEquals("Note", RappelDeNote.texte(note(titre = "", corps = "")))
        assertEquals("Note", RappelDeNote.texte(note(titre = "x", corps = "#   \nx")))
        // Une vraie ligne de titre, après des lignes vides : son texte.
        assertEquals("Portail", RappelDeNote.texte(note(titre = "Portail", corps = "\n  # Portail  \n4521")))
    }

    @Test fun `a note still waiting to reach the site cannot carry a reminder yet`() {
        val n = note()
        assertNull(RappelDeNote.empechement(n, FileNotes(emptyList())))
        val f = FileNotes(emptyList()).ajoute(Attente.Cree(NouvelleNote(n.id, n.corps)))
        assertTrue(RappelDeNote.empechement(n, f)!!.isNotBlank())
    }

    @Test fun `a note made on this phone can be opened from a notification`() {
        val id = ClientNotes.nouvelId()
        assertEquals(Ouvre.Note(id), Ouvre.lis("note/$id"))
    }
}

/** La page Rappels montre la note liée. */
class RappelAvecNoteTest {
    @Test fun `the linked note is named by its title, or plainly`() {
        val r = work.igor.commun.coeur.Rappel("r-1", "Courses", 0, null, listOf(work.igor.commun.coeur.Ou.TELEPHONE), work.igor.commun.coeur.EtatRappel.ACTIF, null, false, note = "n-12345678")
        val e = RappelsEtat(listOf(r), notes = mapOf("n-12345678" to "Courses de Noël"))
        assertEquals("Courses de Noël", e.noteDe(r))
        assertEquals("une note", RappelsEtat(listOf(r)).noteDe(r))
        assertNull(e.noteDe(r.copy(note = null)))
    }
}
