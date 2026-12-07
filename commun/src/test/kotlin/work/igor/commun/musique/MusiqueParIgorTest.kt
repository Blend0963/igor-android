package work.igor.commun.musique

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Reply
import work.igor.commun.Talk

/** « C'est quoi cette chanson ? » comprise par l'IA (la puce `musique`), et le lien « Ouvrir dans Deezer ». */
class MusiqueParIgorTest {
    private fun actions(json: String) = Json.parseToJsonElement(json) as JsonArray

    @Test fun `la puce musique demande l'ecoute, aucune autre`() {
        assertTrue(MusiqueParIgor.demandee(actions("""[{"kind":"musique","label":"Musique · écoute"}]""")))
        assertTrue(MusiqueParIgor.demandee(actions("""[{"kind":"on","label":"Salon · allumé"},{"kind":"musique","label":"x"}]""")))
        assertFalse(MusiqueParIgor.demandee(actions("""[{"kind":"set","label":"Musique · écoute"}]""")))
        assertFalse(MusiqueParIgor.demandee(actions("""[{"kind":"Musique"},{"kind":{"x":1}},3,"musique",null]""")))
        assertFalse(MusiqueParIgor.demandee(actions("[]")))
        assertFalse(MusiqueParIgor.demandee(null))
    }

    @Test fun `le numero Deezer, chiffres seulement, 20 au plus`() {
        assertEquals("3135556", MusiqueParIgor.numeroDeezer("3135556"))
        assertEquals("1".repeat(20), MusiqueParIgor.numeroDeezer("1".repeat(20)))
        for (mauvais in listOf(null, "", "1".repeat(21), "12a", "-1", " 12", "12/../x", "١٢", "12\n", "1.5")) {
            assertNull(mauvais, MusiqueParIgor.numeroDeezer(mauvais))
            assertNull(mauvais, MusiqueParIgor.lienDeezer(mauvais))
        }
        assertEquals("https://www.deezer.com/track/3135556", MusiqueParIgor.lienDeezer("3135556"))
        assertEquals("Ouvrir dans Deezer", MusiqueParIgor.OUVRIR_DEEZER)
    }

    @Test fun `la conversation garde que la reponse demande l'ecoute`() = runTest {
        val t = Talk(ask = { Reply("J'écoute.", listOf("Musique · écoute"), ecouteMusique = true) }, transcribe = { _, _ -> "" })
        t.say("écoute cette musique")
        assertTrue(t.lines.value.last().ecouteMusique)
        val u = Talk(ask = { Reply("Il fait 21 degrés.", emptyList()) }, transcribe = { _, _ -> "" })
        u.say("quel temps")
        assertFalse(u.lines.value.last().ecouteMusique)
    }
}
