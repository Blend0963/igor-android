package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Les notes (conception du 10 décembre 2026) : réponses écrites à la main, données inventées. */
class ClientNotesTest {
    private val h = 1_765_000_000_000L

    private fun note(id: String, corps: String, extra: String = "") =
        """{"id":"$id","proprietaire":"anna","commune":false,"sorte":"note","titre":"${corps.lineSequence().first().removePrefix("# ")}","corps":${Json.encodeToString(kotlinx.serialization.json.JsonPrimitive.serializer(), kotlinx.serialization.json.JsonPrimitive(corps))},"etiquettes":["maison"],"epinglee":false,"igor":"fermee","local":false,"version":3,"cree":$h,"modifiee":${h + 1000},"par":"telephone","conflit":false$extra}"""

    @Test fun `the list is read, unknown words take the most careful value`() = runTest {
        val p = FaussePorte(200 to """{"notes":[
            ${note("note-0001", "# Idées\nUn texte")},
            ${note("note-0002", "# Courses", ""","sorte":"liste","igor":"ajout","commune":true""").replace("\"sorte\":\"note\",", "").replace("\"igor\":\"fermee\",", "").replace("\"commune\":false,", "")},
            {"id":"note-0003","corps":"x","igor":"grand-ouvert","sorte":"bizarre","version":1},
            {"id":"../etc","corps":"x","version":1},
            {"id":"note-0005","version":1}
        ],"maintenant":${h + 5000}}""")
        val l = ClientNotes(p).liste()
        assertEquals("/site/app/notes", p.appels[0].second)
        assertEquals(listOf("note-0001", "note-0002", "note-0003"), l.notes.map { it.id })
        assertEquals(h + 5000, l.maintenant)
        assertEquals("Idées", l.notes[0].titre)
        assertEquals(SorteNote.LISTE, l.notes[1].sorte)
        assertEquals(NiveauIgor.AJOUT, l.notes[1].igor)
        assertTrue(l.notes[1].commune)
        // Un niveau inconnu : fermée ; une sorte inconnue : une note.
        assertEquals(NiveauIgor.FERMEE, l.notes[2].igor)
        assertEquals(SorteNote.NOTE, l.notes[2].sorte)
        assertEquals("x", l.notes[2].titre)
    }

    @Test fun `since asks for the changes and the trash`() = runTest {
        val p = FaussePorte(200 to """{"notes":[${note("note-0001", "# A", ""","supprimee":${h + 9}""")}],"maintenant":$h}""")
        val l = ClientNotes(p).liste(depuis = h - 10)
        assertEquals("/site/app/notes?depuis=${h - 10}", p.appels[0].second)
        assertEquals(h + 9, l.notes[0].supprimee)
    }

    @Test fun `creating sends an id chosen by the phone and the level of Igor`() = runTest {
        val p = FaussePorte(200 to """{"note":${note("tel-abcdef12", "# Courses")},"deja":true}""")
        val (n, deja) = ClientNotes(p).cree(NouvelleNote("tel-abcdef12", "# Courses", SorteNote.LISTE, commune = true, igor = NiveauIgor.AJOUT))
        assertEquals("tel-abcdef12", n.id)
        assertTrue(deja)
        assertEquals("POST", p.appels[0].first)
        val o = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("tel-abcdef12", o["id"]!!.jsonPrimitive.content)
        assertEquals("liste", o["sorte"]!!.jsonPrimitive.content)
        assertEquals("ajout", o["igor"]!!.jsonPrimitive.content)
        assertEquals("true", o["commune"]!!.jsonPrimitive.content)
    }

    @Test fun `a new note is closed to Igor by default`() = runTest {
        val p = FaussePorte(200 to """{"note":${note("tel-abcdef12", "# A")},"deja":false}""")
        ClientNotes(p).cree(NouvelleNote("tel-abcdef12", "# A"))
        val o = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("fermee", o["igor"]!!.jsonPrimitive.content)
        assertEquals("note", o["sorte"]!!.jsonPrimitive.content)
    }

    @Test fun `sending a text gives the merge or the conflict copy`() = runTest {
        val p = FaussePorte(
            200 to """{"note":${note("note-0001", "# A\nb")},"fusion":"fusionnee"}""",
            200 to """{"note":${note("note-0001", "# A\nc")},"fusion":"copie","copie":${note("note-0009", "# A (conflit, téléphone, 10 déc. 14:32)", ""","conflit":true""".let { "" })}}""",
        )
        val c = ClientNotes(p)
        val r1 = c.envoie("note-0001", "# A\nb", 3)
        assertEquals(Fusion.FUSIONNEE, r1.fusion)
        assertNull(r1.copie)
        assertEquals("PUT", p.appels[0].first)
        assertEquals("""{"corps":"# A\nb","base":3}""", p.appels[0].third)
        val r2 = c.envoie("note-0001", "# A\nd", 3)
        assertEquals(Fusion.COPIE, r2.fusion)
        assertEquals("note-0009", r2.copie!!.id)
    }

    @Test fun `list operations and dictation`() = runTest {
        val p = FaussePorte(
            200 to """{"note":${note("note-0002", "# Courses")},"ajoutes":["lait"],"deja":["pain"],"inconnus":[],"refuses":[]}""",
            200 to """{"note":${note("note-0002", "# Courses")},"ajoutes":["œufs","beurre"],"deja":[],"inconnus":[],"refuses":[]}""",
        )
        val c = ClientNotes(p)
        val r = c.ops("note-0002", listOf(OpListe.Ajoute("lait", "2 l"), OpListe.Coche("pain"), OpListe.VidePanier))
        assertEquals(listOf("lait"), r.ajoutes)
        assertEquals(listOf("pain"), r.deja)
        assertEquals("/site/app/notes/note-0002/ops", p.appels[0].second)
        val ops = Json.parseToJsonElement(p.appels[0].third!!).jsonObject["ops"]!!.jsonArray
        assertEquals("""{"op":"ajoute","texte":"lait","quantite":"2 l"}""", ops[0].toString())
        assertEquals("""{"op":"coche","texte":"pain"}""", ops[1].toString())
        assertEquals("""{"op":"vide_panier"}""", ops[2].toString())
        val d = c.dicte("note-0002", "des œufs et du beurre")
        assertEquals(listOf("œufs", "beurre"), d.ajoutes)
        assertEquals("/site/app/notes/note-0002/dicter", p.appels[1].second)
        assertEquals("""{"phrase":"des œufs et du beurre"}""", p.appels[1].third)
    }

    @Test fun `settings send only what is given, delete and restore`() = runTest {
        val p = FaussePorte(200 to """{"note":${note("note-0001", "# A")}}""", 200 to """{"ok":true}""", 200 to """{"note":${note("note-0001", "# A")}}""")
        val c = ClientNotes(p)
        c.regle("note-0001", igor = NiveauIgor.LECTURE, local = true)
        assertEquals("PATCH", p.appels[0].first)
        assertEquals("""{"igor":"lecture","local":true}""", p.appels[0].third)
        c.supprime("note-0001")
        assertEquals("DELETE", p.appels[1].first)
        c.restaure("note-0001")
        assertEquals("/site/app/notes/note-0001/restaurer", p.appels[2].second)
    }

    @Test fun `refusals are said in words and nothing leaves with a bad id`() = runTest {
        val p = FaussePorte(403 to """{"error":"réservé à l'auteur de la note"}""", 404 to """{"error":"note inconnue"}""")
        val c = ClientNotes(p)
        val e1 = runCatching { c.regle("note-0001", commune = false) }.exceptionOrNull() as SiteException
        assertEquals("Seul l'auteur de la note peut changer cela.", e1.message)
        val e2 = runCatching { c.lis("note-0001") }.exceptionOrNull() as SiteException
        assertEquals("Cette note n'existe plus.", e2.message)
        val e3 = runCatching { c.lis("../x") }.exceptionOrNull() as SiteException
        assertEquals(0, e3.status)
        assertEquals(2, p.appels.size)
        val e4 = runCatching { ClientNotes(FaussePorte()).dicte("note-0001", "  ") }.exceptionOrNull() as SiteException
        assertEquals("Rien à ajouter.", e4.message)
    }

    @Test fun `a note survives a round trip through the phone's copy`() = runTest {
        val p = FaussePorte(200 to """{"notes":[${note("note-0001", "# Idées\nUn texte", ""","epinglee":true,"local":true""".let { "" })}],"maintenant":$h}""")
        val n = ClientNotes(p).liste().notes[0]
        val relue = ClientNotes.depuisCopie(ClientNotes.versCopie(listOf(n)))
        assertEquals(listOf(n), relue)
        assertTrue(ClientNotes.depuisCopie("pas du json").isEmpty())
        assertFalse(n.conflit)
    }
}
