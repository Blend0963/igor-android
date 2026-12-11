package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Un rappel attaché à une note (contrat K5, champ facultatif `note`, site 0.78.0) : données inventées. */
class RappelNoteTest {
    private val h = 1_765_000_000_000L
    private val note = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"

    @Test fun `the note goes with the reminder`() = runTest {
        val p = FaussePorte(200 to """{"id":"r-9"}""")
        assertEquals("r-9", ClientRappels(p).cree(NouveauRappel("Courses", h, note = note)))
        val o = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals(note, o["note"]!!.jsonPrimitive.content)
    }

    @Test fun `without a note, the field is not sent (an older site would refuse it)`() = runTest {
        val p = FaussePorte(200 to """{"id":"r-9"}""")
        ClientRappels(p).cree(NouveauRappel("Courses", h))
        assertFalse(Json.parseToJsonElement(p.appels[0].third!!).jsonObject.containsKey("note"))
    }

    @Test fun `an unreadable note id is not sent at all`() = runTest {
        val p = FaussePorte()
        val e = runCatching { ClientRappels(p).cree(NouveauRappel("Courses", h, note = "../x")) }.exceptionOrNull() as SiteException
        assertEquals(0, e.status)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `a site older than 0_78 refuses the unknown field, said simply`() = runTest {
        val p = FaussePorte(400 to """{"error":"champ inconnu : note"}""")
        val e = runCatching { ClientRappels(p).cree(NouveauRappel("Courses", h, note = note)) }.exceptionOrNull() as SiteException
        assertEquals(400, e.status)
        assertEquals(ClientRappels.NOTE_REFUSEE, e.message)
        // Sans note, un 400 garde la phrase habituelle.
        val q = FaussePorte(400 to """{"error":"texte vide"}""")
        val f = runCatching { ClientRappels(q).cree(NouveauRappel("Courses", h)) }.exceptionOrNull() as SiteException
        assertEquals("Le site a refusé la demande.", f.message)
    }

    @Test fun `the linked note is read back, an unreadable one left out`() = runTest {
        val p = FaussePorte(200 to """{"rappels":[
            {"id":"r-1","texte":"Courses : 7 articles","quand":$h,"ou":["telephone"],"etat":"actif","note":"$note"},
            {"id":"r-2","texte":"Sans note","quand":$h,"etat":"actif"},
            {"id":"r-3","texte":"Note illisible","quand":$h,"etat":"actif","note":"../../etc"},
            {"id":"r-4","texte":"Note nulle","quand":$h,"etat":"actif","note":null}
        ]}""")
        val l = ClientRappels(p).liste()
        assertEquals(note, l[0].note)
        assertNull(l[1].note)
        assertNull(l[2].note)
        assertNull(l[3].note)
    }
}

/** Le widget de l'agenda garde les réponses brutes et les relit hors ligne, avec la même lecture que le client. */
class AgendaBrutTest {
    @Test fun `the raw answers read back as the client reads them`() = runTest {
        val cal = """{"fuseau":"Europe/Paris","calendriers":[{"id":"c-1","nom":"Maison","couleur":"#B48CE0","sorte":"local","ecriture":true,"montre":true,"defaut":true}]}"""
        val ev = """{"occurrences":[{"id":"e-1","evenement":"e-1","calendrier":"c-1","titre":"Dentiste","debut":10,"fin":20,"journee":false},{"id":"../x","titre":"Non","debut":1,"fin":2}]}"""
        val p = FaussePorte(200 to cal, 200 to ev)
        val c = ClientAgenda(p)
        val a = ClientAgenda.lisAgenda(c.calendriersBruts())
        val l = ClientAgenda.lisOccurrences(c.evenementsBruts(java.time.LocalDate.of(2026, 12, 1), java.time.LocalDate.of(2026, 12, 31)))
        assertEquals("Europe/Paris", a.fuseau)
        assertEquals(listOf("c-1"), a.calendriers.map { it.id })
        assertEquals(listOf("e-1"), l.map { it.id })
        assertEquals("/site/app/agenda/evenements?de=2026-12-01&a=2026-12-31", p.appels[1].second)
    }
}
