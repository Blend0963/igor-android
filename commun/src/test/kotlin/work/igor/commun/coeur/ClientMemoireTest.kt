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

/** La mémoire (contrat K4) : réponses écrites à la main, données inventées. */
class ClientMemoireTest {
    private val h = 1_765_000_000_000L

    private val vue = """{"faits":[
        {"id":"m-1","texte":"Vous préférez 19 °C dans la chambre la nuit.","categorie":"preference","confiance":0.9,"cree":${h - 86_400_000},"vu":$h,
         "origine":{"porte":"site","filId":"f-1","a":${h - 86_400_000},"phrase":"Retiens que je veux 19 degrés dans la chambre la nuit"}},
        {"id":"m-2","texte":"Vous vous appelez Camille.","categorie":"identity","confiance":1,"cree":$h},
        {"id":"m-3","texte":"Catégorie nouvelle","categorie":"autre_chose","confiance":"haute","cree":$h,"origine":{"porte":"pigeon","a":$h}},
        {"id":"m-4","categorie":"preference","cree":$h}
    ],"filsSeuls":7,"oublies":[{"id":"o-1","texte":"Le lave-linge est au sous-sol.","oublieA":$h,"raison":"nettoyage"}]}"""

    @Test fun `facts are read with their origin, an unknown category or door kept but named plainly`() = runTest {
        val p = FaussePorte(200 to vue)
        val v = ClientMemoire(p).vue(q = "chambre", categorie = "preference")
        assertEquals("/site/app/memoire?q=chambre&categorie=preference", p.appels[0].second)
        assertEquals(listOf("m-1", "m-2", "m-3"), v.faits.map { it.id })
        val f = v.faits[0]
        assertEquals(OrigineFait("site", "f-1", h - 86_400_000, "Retiens que je veux 19 degrés dans la chambre la nuit"), f.origine)
        assertEquals(0.9, f.confiance, 0.0)
        assertEquals(h, f.vu)
        assertNull(v.faits[1].vu)
        assertEquals("Préférence", Categories.nom("preference"))
        assertEquals("Identité", Categories.nom("identity"))
        assertEquals("Autre", Categories.nom("autre_chose"))
        // Une porte hors liste : gardée, mais montrée comme « ailleurs ».
        assertEquals("Ailleurs", Portes.nom(v.faits[2].origine!!.porte))
        assertEquals("Fil du site", Portes.nom("site"))
        assertEquals(7, v.filsSeuls)
        assertEquals(listOf(Oublie("o-1", "Le lave-linge est au sous-sol.", h, RaisonOubli.NETTOYAGE)), v.oublies)
    }

    @Test fun `someone who is not the owner is told so`() = runTest {
        val e = runCatching { ClientMemoire(FaussePorte(403 to "{}")).vue() }.exceptionOrNull() as SiteException
        assertEquals("Réservé au propriétaire d'Igor.", e.message)
    }

    @Test fun `adding, correcting, forgetting with or without the message, giving back`() = runTest {
        val p = FaussePorte(200 to """{"id":"m-9"}""", 200 to """{"id":"m-1"}""", 200 to "{}", 200 to "{}", 200 to "{}")
        val c = ClientMemoire(p)
        assertEquals("m-9", c.ajoute("Réponses courtes à la voix.", "preference"))
        c.modifie("m-1", texte = "Vous préférez 18 °C.", categorie = "preference")
        c.efface("m-1", message = true)
        c.efface("m-2", message = false)
        c.rend("o-1")
        assertEquals("POST", p.appels[0].first)
        assertEquals("/site/app/memoire", p.appels[0].second)
        assertEquals("PATCH", p.appels[1].first)
        assertEquals("/site/app/memoire/m-1", p.appels[1].second)
        assertEquals("DELETE", p.appels[2].first)
        assertEquals("/site/app/memoire/m-1?message=1", p.appels[2].second)
        assertEquals("/site/app/memoire/m-2", p.appels[3].second)
        assertEquals("POST", p.appels[4].first)
        assertEquals("/site/app/memoire/oublies/o-1/rendre", p.appels[4].second)
    }

    @Test fun `a corrected fact gets a new id (Shodh does not edit), an answer without one keeps the old`() = runTest {
        val p = FaussePorte(200 to """{"id":"m-42"}""", 200 to "{}", 200 to """{"id":"../x"}""")
        val c = ClientMemoire(p)
        assertEquals("m-42", c.modifie("m-1", texte = "Vous préférez 19 °C."))
        assertEquals("m-1", c.modifie("m-1", categorie = "pattern"))
        assertEquals("m-1", c.modifie("m-1", texte = "Encore."))
    }

    @Test fun `a fact longer than the site allows is cut at 500 characters`() = runTest {
        val p = FaussePorte(200 to """{"id":"m-9"}""")
        ClientMemoire(p).ajoute("x".repeat(900), "preference")
        assertEquals(500, Json.parseToJsonElement(p.appels[0].third!!).jsonObject["texte"]!!.jsonPrimitive.content.length)
    }

    @Test fun `an empty fact or an unknown category is never sent`() = runTest {
        val p = FaussePorte()
        val e = runCatching { ClientMemoire(p).ajoute("  ", "preference") }.exceptionOrNull() as SiteException
        assertEquals("Écrivez le fait.", e.message)
        val e2 = runCatching { ClientMemoire(p).ajoute("x", "n'importe") }.exceptionOrNull() as SiteException
        assertEquals("Choisissez une catégorie.", e2.message)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `erasing everything takes two steps and the word`() = runTest {
        val p = FaussePorte(200 to """{"jeton":"abcdef0123456789","nombre":128}""", 200 to """{"efface":128}""")
        val c = ClientMemoire(p)
        val e = c.prepareEffacement()
        assertEquals(128, e.nombre)
        assertFalse(e.toString().contains("abcdef0123456789"))
        assertEquals(128, c.confirmeEffacement(e, "EFFACER"))
        assertEquals("/site/app/memoire/effacement", p.appels[0].second)
        assertEquals("/site/app/memoire/effacement/confirmer", p.appels[1].second)
        val o = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        assertEquals("abcdef0123456789", o["jeton"]!!.jsonPrimitive.content)
        assertEquals("EFFACER", o["mot"]!!.jsonPrimitive.content)
    }

    @Test fun `a wrong word sends nothing, an expired token is said`() = runTest {
        val p = FaussePorte(403 to """{"error":"jeton expiré"}""")
        val c = ClientMemoire(p)
        val e = Effacement("abcdef0123456789", 3)
        val faux = runCatching { c.confirmeEffacement(e, "effacer ") }.exceptionOrNull() as SiteException
        assertEquals("Tapez EFFACER en capitales.", faux.message)
        assertTrue(p.appels.isEmpty())
        val expire = runCatching { c.confirmeEffacement(e, "EFFACER") }.exceptionOrNull() as SiteException
        assertEquals("La confirmation a expiré : recommencez.", expire.message)
    }

    @Test fun `the export is given as the site writes it`() = runTest {
        val p = FaussePorte(200 to """{"faits":[]}""")
        assertEquals("""{"faits":[]}""", ClientMemoire(p).exporte())
        assertEquals("/site/app/memoire/export", p.appels[0].second)
    }
}
