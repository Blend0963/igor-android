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
        assertEquals("Igor peut lire et ajouter", ResumeNote.enTete(b.copy(igor = NiveauIgor.AJOUT)))
        assertEquals("Igor peut lire", ResumeNote.enTete(b.copy(igor = NiveauIgor.LECTURE)))
        assertEquals("fermée à Igor", ResumeNote.enTete(b))
        assertEquals("Igor : local", ResumeNote.enTete(b.copy(igor = NiveauIgor.AJOUT, local = true)))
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

    // Le titre des notes (conception du 11 décembre 2026, § 1) : le « # … » de tête est le titre choisi.

    @Test fun `le titre de tete se separe du texte et s'y remet sans perte`() {
        val corps = "# Idées pour le week-end\n\nAller voir l'expo.\n- [ ] réserver"
        val (titre, texte) = TitreNote.separe(corps)
        assertEquals("Idées pour le week-end", titre)
        assertEquals("Aller voir l'expo.\n- [ ] réserver", texte)
        assertEquals(corps, TitreNote.assemble(titre, texte))
        assertEquals("# Seul\n", TitreNote.assemble(TitreNote.separe("# Seul\n").first, TitreNote.separe("# Seul\n").second))
        // Rien de changé dans l'éditeur : le texte d'origine est gardé tel quel, même mis en forme autrement.
        val serre = "# Titre\nTexte collé"
        assertEquals(serre, TitreNote.enregistre(serre, "Titre", "Texte collé"))
        assertEquals(serre, TitreNote.enregistre(serre, "  Titre ", "Texte collé"))
    }

    @Test fun `un texte sans titre reste entier et le titre vide n'ajoute rien`() {
        assertEquals("" to "Une ligne\nUne autre", TitreNote.separe("Une ligne\nUne autre"))
        assertEquals("Une ligne\nUne autre", TitreNote.assemble("", "Une ligne\nUne autre"))
        assertEquals("Une ligne", TitreNote.assemble("   ", "Une ligne"))
        assertEquals("" to "", TitreNote.separe(""))
        // « #mot » n'est pas un titre Markdown, ni un « # » seul.
        assertEquals("" to "#mot du jour", TitreNote.separe("#mot du jour"))
        assertEquals("" to "#\ntexte", TitreNote.separe("#\ntexte"))
    }

    @Test fun `un sous-titre n'est pas pris pour le titre`() {
        val corps = "## Frais\n- [ ] lait"
        assertEquals("" to corps, TitreNote.separe(corps))
        // Le titre n'est cherché qu'en tête : un « # » plus bas reste dans le texte.
        assertEquals("" to "Bonjour\n# Plus bas", TitreNote.separe("Bonjour\n# Plus bas"))
    }

    @Test fun `les lignes vides en tete ne cachent pas le titre`() {
        assertEquals("Courses" to "- [ ] lait", TitreNote.separe("\n  \n# Courses\n\n- [ ] lait"))
        assertEquals("Courses" to "", TitreNote.separe("\n# Courses  \n\n"))
    }

    @Test fun `le champ titre ajoute, remplace ou retire la ligne de tete`() {
        assertEquals("# Ajouté\n\nTexte", TitreNote.enregistre("Texte", "Ajouté", "Texte"))
        assertEquals("# Nouveau\n\nTexte", TitreNote.enregistre("# Ancien\n\nTexte", "Nouveau", "Texte"))
        assertEquals("Texte", TitreNote.enregistre("# Ancien\n\nTexte", "", "Texte"))
        // Un titre collé sur plusieurs lignes tient sur une.
        assertEquals("# Un deux\n", TitreNote.assemble("Un\ndeux ", ""))
    }

    @Test fun `la creation sans titre n'ecrit plus de titre dans le texte`() {
        assertEquals("", TitreNote.creation(""))
        assertEquals("", TitreNote.creation("   "))
        assertEquals("# Bricolage\n", TitreNote.creation(" Bricolage "))
    }

    @Test fun `le titre provisoire est le titre choisi, sinon la premiere ligne`() {
        assertEquals("Idées", TitreNote.provisoire("\n# Idées\n\nUne expo"))
        assertEquals("Une expo", TitreNote.provisoire("\nUne expo\nautre"))
        assertEquals("lait", TitreNote.provisoire("- [ ] lait"))
        assertEquals("Frais", TitreNote.provisoire("## Frais\n- pain"))
        assertEquals(null, TitreNote.provisoire(" \n"))
    }

    @Test fun `modifier une note separe son titre pour l'editeur`() {
        val e = NotesEtat(notes = listOf(b), ouverte = b.id).modifie(b)
        assertEquals("Idées", e.titreEdition)
        assertEquals("Une expo", e.edition)
    }

    @Test fun `un titre aux espaces doubles, inchange, ne fait pas de nouvelle version`() {
        val origine = "# A  B\n\ntexte"
        val (t, x) = TitreNote.separe(origine)
        assertEquals(origine, TitreNote.enregistre(origine, t, x))
    }
}
