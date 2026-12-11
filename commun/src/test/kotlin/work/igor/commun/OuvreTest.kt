package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La destination fermée d'une notification (`ouvre`, chantier « agenda et notes » § 5) : ses trois formes, rien d'autre. */
class OuvreTest {
    private val u = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

    @Test fun `the three forms of the contract`() {
        assertEquals(Ouvre.Note(u), Ouvre.lis("note/$u"))
        assertEquals(Ouvre.Agenda(u, null), Ouvre.lis("agenda/$u"))
        assertEquals(Ouvre.Agenda(u, 1_765_000_000_000L), Ouvre.lis("agenda/${u}_1765000000000"))
        // L'occurrence telle que le site la nomme (« <uuid>_<début> »), et le texte, à l'identique.
        assertEquals("${u}_1765000000000", (Ouvre.lis("agenda/${u}_1765000000000") as Ouvre.Agenda).occurrence)
        assertEquals(u, (Ouvre.lis("agenda/$u") as Ouvre.Agenda).occurrence)
        for (t in listOf("note/$u", "agenda/$u", "agenda/${u}_0", "agenda/${u}_123456789012345")) assertEquals(t, Ouvre.lis(t)!!.texte)
    }

    @Test fun `anything else is ignored`() {
        listOf(
            null, "", "note/", "note/$u/", "note/${u}x", "note/${u.uppercase()}", "Note/$u", " note/$u", "note/$u ", "note/$u\n",
            "agenda/${u}_", "agenda/${u}_1234567890123456", "agenda/${u}_-1", "agenda/${u}_12a", "note/${u}_123",
            "fil/$u", "tableau/maison", "conversation", "agenda/../$u", "note/${u.drop(1)}", "note/$u$u",
            "https://exemple.fr/note/$u", "note/zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz",
        ).forEach { assertNull("« $it »", Ouvre.lis(it)) }
    }

    @Test fun `the pattern is the contract's, letter for letter`() {
        assertEquals("^(note|agenda)/[0-9a-f-]{36}(_[0-9]{1,15})?$", Ouvre.MOTIF.pattern)
        // Le motif du contrat laisse passer 36 tirets ou chiffres sans forme d'uuid : on le suit tel quel.
        assertEquals(Ouvre.Note("-".repeat(36)), Ouvre.lis("note/" + "-".repeat(36)))
    }

    @Test fun `a note is never given a start`() {
        assertNull(Ouvre.lis("note/${u}_5"))
    }
}
