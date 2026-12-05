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

/** Les rappels (contrat K5) : réponses écrites à la main, données inventées. */
class ClientRappelsTest {
    private val h = 1_765_000_000_000L

    private val liste = """{"rappels":[
        {"id":"r-1","texte":"Appeler le plombier","quand":${h + 3_600_000},"ou":["telephone","autoradio"],"etat":"actif","commun":false},
        {"id":"r-2","texte":"Arroser les plantes du bureau","quand":${h + 86_400_000},"repete":{"tous":"semaine","jours":[3,6,9,0]},"ou":["maison","pigeon"],"etat":"suspendu","commun":true},
        {"id":"r-3","texte":"Sortir les poubelles","quand":${h - 3_600_000},"ou":[],"etat":"passe","passeA":${h - 3_600_000},"commun":false},
        {"id":"r-4","texte":"Sans état","quand":$h,"etat":"bizarre"},
        {"id":"r-5","quand":$h,"etat":"actif"}
    ]}"""

    @Test fun `reminders are read, unknown places dropped, phone by default`() = runTest {
        val p = FaussePorte(200 to liste)
        val r = ClientRappels(p).liste()
        assertEquals("/site/app/rappels", p.appels[0].second)
        assertEquals(listOf("r-1", "r-2", "r-3", "r-4"), r.map { it.id })
        assertEquals(listOf(Ou.TELEPHONE, Ou.AUTORADIO), r[0].ou)
        assertNull(r[0].repete)
        // Les jours hors de 1 à 7 sont laissés de côté.
        assertEquals(Repete(Frequence.SEMAINE, listOf(3, 6)), r[1].repete)
        assertEquals(listOf(Ou.MAISON), r[1].ou)
        assertTrue(r[1].commun)
        assertEquals(EtatRappel.SUSPENDU, r[1].etat)
        assertEquals(h - 3_600_000, r[2].passeA)
        // Une liste vide d'endroits : le téléphone, comme le contrat le dit par défaut.
        assertEquals(listOf(Ou.TELEPHONE), r[2].ou)
        // Un état inconnu : actif (il est montré, rien n'est caché).
        assertEquals(EtatRappel.ACTIF, r[3].etat)
    }

    @Test fun `creating sends the text, the time, the repeat and where`() = runTest {
        val p = FaussePorte(200 to """{"id":"r-9"}""")
        val id = ClientRappels(p).cree(NouveauRappel("Bilan énergie", h, Repete(Frequence.SEMAINE, listOf(7)), listOf(Ou.TELEPHONE, Ou.MAISON), commun = false))
        assertEquals("r-9", id)
        assertEquals("POST", p.appels[0].first)
        val o = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("Bilan énergie", o["texte"]!!.jsonPrimitive.content)
        assertEquals(h.toString(), o["quand"]!!.jsonPrimitive.content)
        assertEquals("semaine", o["repete"]!!.jsonObject["tous"]!!.jsonPrimitive.content)
        assertEquals(listOf("telephone", "maison"), o["ou"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("false", o["commun"]!!.jsonPrimitive.content)
    }

    @Test fun `nothing is sent without text or place`() = runTest {
        val p = FaussePorte()
        val c = ClientRappels(p)
        assertEquals("Écrivez le rappel.", (runCatching { c.cree(NouveauRappel(" ", h)) }.exceptionOrNull() as SiteException).message)
        assertEquals("Choisissez au moins un endroit où il sonne.", (runCatching { c.cree(NouveauRappel("x", h, ou = emptyList())) }.exceptionOrNull() as SiteException).message)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `suspending, resuming, deleting and a test ring`() = runTest {
        val p = FaussePorte(200 to "{}", 200 to "{}", 204 to "", 200 to "{}", 200 to "{}")
        val c = ClientRappels(p)
        c.etat("r-1", EtatRappel.SUSPENDU)
        c.etat("r-1", EtatRappel.ACTIF)
        c.supprime("r-1")
        c.essai("r-1")
        c.modifie("r-2", texte = "Arroser", quand = h, ou = listOf(Ou.AUTORADIO))
        assertEquals("PATCH", p.appels[0].first)
        assertEquals("/site/app/rappels/r-1", p.appels[0].second)
        assertEquals("""{"etat":"suspendu"}""", p.appels[0].third)
        assertEquals("""{"etat":"actif"}""", p.appels[1].third)
        assertEquals("DELETE", p.appels[2].first)
        assertEquals("/site/app/rappels/r-1/essai", p.appels[3].second)
        val o = Json.parseToJsonElement(p.appels[4].third!!).jsonObject
        assertEquals(setOf("texte", "quand", "ou"), o.keys)
    }

    @Test fun `a passed reminder cannot be set active again by hand`() = runTest {
        val e = runCatching { ClientRappels(FaussePorte()).etat("r-3", EtatRappel.PASSE) }.exceptionOrNull() as SiteException
        assertEquals(0, e.status)
        assertFalse(e.message.isNullOrEmpty())
    }
}
