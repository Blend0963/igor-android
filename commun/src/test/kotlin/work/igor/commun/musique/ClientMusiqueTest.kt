package work.igor.commun.musique

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.coeur.FaussePorte
import java.util.Base64

/** `POST /site/app/igor/musique` (conception du 6 décembre 2026, § 2) : réponses écrites à la main, audio inventé. */
class ClientMusiqueTest {
    /** Un faux m4a : « ftyp » aux octets 4 à 7, de la taille d'un extrait. */
    private val audio = ByteArray(40_000) { (it % 251).toByte() }.also { "ftyp".toByteArray().copyInto(it, 4) }

    @Test fun `le corps part au bon chemin avec v, format et audio en base64`() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"phrase":"C'est Le Phare, de Lune Rousse."}""")
        val r = ClientMusique(p).identifie(audio, "m4a")
        assertEquals(ReponseMusique(true, "C'est Le Phare, de Lune Rousse."), r)
        val (methode, chemin, corps) = p.appels.single()
        assertEquals("POST", methode)
        assertEquals("/site/app/igor/musique", chemin)
        val o = Json.parseToJsonElement(corps!!).jsonObject
        assertEquals(setOf("v", "format", "audio"), o.keys)
        assertEquals("1", o["v"]!!.jsonPrimitive.content)
        assertFalse(o["v"]!!.jsonPrimitive.isString)
        assertEquals("m4a", o["format"]!!.jsonPrimitive.content)
        assertTrue(audio.contentEquals(Base64.getDecoder().decode(o["audio"]!!.jsonPrimitive.content)))
    }

    @Test fun `le numero Deezer est lu, et revalide`() = runTest {
        val ok = ClientMusique(FaussePorte(200 to """{"ok":true,"phrase":"C'est X, de Y.","deezer":"3135556"}""")).identifie(audio, "m4a")
        assertEquals(ReponseMusique(true, "C'est X, de Y.", "3135556"), ok)
        for (mauvais in listOf("\"12a\"", "3135556", "\"\"", "\"${"1".repeat(21)}\"", "null", "{\"id\":\"1\"}", "\"javascript:alert(1)\"")) {
            val r = ClientMusique(FaussePorte(200 to """{"ok":true,"phrase":"C'est X, de Y.","deezer":$mauvais}""")).identifie(audio, "m4a")
            assertEquals(mauvais, ReponseMusique(true, "C'est X, de Y."), r)
        }
        // Pas reconnue, ou refusée : jamais de numéro, quoi que dise le corps.
        val inconnue = ClientMusique(FaussePorte(200 to """{"ok":false,"phrase":"Je ne reconnais pas cette musique.","deezer":"1"}""")).identifie(audio, "m4a")
        assertEquals(null, inconnue.deezer)
        val refus = ClientMusique(FaussePorte(502 to """{"ok":true,"phrase":"x","deezer":"1"}""")).identifie(audio, "m4a")
        assertEquals(null, refus.deezer)
    }

    @Test fun `inconnue - 200 mais pas trouvee`() = runTest {
        val p = FaussePorte(200 to """{"ok":false,"erreur":"inconnue","phrase":"Je ne reconnais pas cette musique."}""")
        assertEquals(ReponseMusique(false, "Je ne reconnais pas cette musique."), ClientMusique(p).identifie(audio, "m4a"))
    }

    @Test fun `chaque statut donne sa phrase, celle du site ou la sienne`() = runTest {
        val attendu = mapOf(
            400 to "Je n'ai pas pu lire l'enregistrement.",
            403 to "Cet appareil ne peut pas le demander.",
            413 to "L'enregistrement est trop lourd.",
            429 to "J'ai assez écouté pour aujourd'hui.",
            502 to "Le service de reconnaissance ne répond pas.",
            503 to "La reconnaissance musicale n'est pas réglée.",
            404 to "Le site n'a pas encore la reconnaissance musicale : mettez Igor à jour.",
            401 to "Cet appareil n'est pas (ou plus) reconnu par le site.",
            500 to "Le site a répondu 500.",
        )
        for ((statut, phrase) in attendu) {
            // Sans phrase dans la réponse (l'attrape-tout du routeur, un site plus ancien) : la phrase de l'application.
            val r = ClientMusique(FaussePorte(statut to """{"error":"x"}""")).identifie(audio, "m4a")
            assertEquals("statut $statut", ReponseMusique(false, phrase), r)
        }
        // Avec la phrase du site : elle est dite.
        val r = ClientMusique(FaussePorte(429 to """{"ok":false,"erreur":"limite","phrase":"J'ai assez écouté pour aujourd'hui."}""")).identifie(audio, "m4a")
        assertEquals(ReponseMusique(false, "J'ai assez écouté pour aujourd'hui."), r)
    }

    @Test fun `un refus ne passe jamais pour un succes, meme si le corps le pretend`() = runTest {
        val r = ClientMusique(FaussePorte(502 to """{"ok":true,"phrase":"C'est X, de Y."}""")).identifie(audio, "m4a")
        assertFalse(r.ok)
    }

    @Test fun `200 illisible, ou sans phrase`() = runTest {
        assertEquals(ReponseMusique(false, "Réponse du site illisible."), ClientMusique(FaussePorte(200 to "<html>")).identifie(audio, "m4a"))
        assertEquals(ReponseMusique(false, "Réponse du site illisible."), ClientMusique(FaussePorte(200 to """{"ok":true}""")).identifie(audio, "m4a"))
        assertEquals(ReponseMusique(false, "Réponse du site illisible."), ClientMusique(FaussePorte(200 to """{"ok":true,"phrase":"   "}""")).identifie(audio, "m4a"))
    }

    @Test fun `la phrase du site est nettoyee et bornee`() = runTest {
        val r = ClientMusique(FaussePorte(200 to "{\"ok\":true,\"phrase\":\"C'est X\\u202E, de Y.${"z".repeat(600)}\"}")).identifie(audio, "m4a")
        assertTrue(r.ok)
        assertFalse(r.phrase.contains('‮'))
        assertTrue(r.phrase.length <= ClientMusique.PHRASE_MAX)
    }

    @Test fun `erreurs reseau et appareil non appaire`() = runTest {
        val reseau = ClientMusique(Porte { _, _, _ -> throw java.io.IOException("coupé") }).identifie(audio, "m4a")
        assertEquals(ReponseMusique(false, "Le site ne répond pas."), reseau)
        val seul = ClientMusique(Porte { _, _, _ -> throw SiteException(0, "Ce téléphone n'est pas appairé.") }).identifie(audio, "m4a")
        assertEquals(ReponseMusique(false, "Ce téléphone n'est pas appairé."), seul)
    }

    @Test fun `rien ne part pour un format inconnu ou un extrait hors bornes`() = runTest {
        val p = FaussePorte()
        val illisible = ReponseMusique(false, "Je n'ai pas pu lire l'enregistrement.")
        assertEquals(illisible, ClientMusique(p).identifie(audio, "mp3"))
        assertEquals(illisible, ClientMusique(p).identifie(ByteArray(7_999), "m4a"))
        assertEquals(illisible, ClientMusique(p).identifie(ByteArray(600_001), "wav"))
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `wav accepte`() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"phrase":"C'est X, de Y."}""")
        ClientMusique(p).identifie(ByteArray(9_000), "wav")
        assertTrue(p.appels.single().third!!.contains("\"format\":\"wav\""))
    }

    @Test fun `l'annulation remonte`() = runTest {
        val p = Porte { _, _, _ -> throw kotlinx.coroutines.CancellationException("fermé") }
        val e = runCatching { ClientMusique(p).identifie(audio, "m4a") }.exceptionOrNull()
        assertTrue(e is kotlinx.coroutines.CancellationException)
    }

    @Test fun `le morceau range dans Reconnues est lu, strictement, et seulement s'il est trouve`() = runTest {
        val id = "0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f21"
        val ok = ClientMusique(FaussePorte(200 to """{"ok":true,"phrase":"C'est X, de Y.","deezer":"1","reconnue":{"id":"$id","autre":1}}""")).identifie(audio, "m4a")
        assertEquals(ReponseMusique(true, "C'est X, de Y.", "1", reconnue = id), ok)
        for (mauvais in listOf("\"$id\"", "{\"id\":\"../x\"}", "{\"id\":12}", "{}", "null", "[]")) {
            val r = ClientMusique(FaussePorte(200 to """{"ok":true,"phrase":"C'est X, de Y.","reconnue":$mauvais}""")).identifie(audio, "m4a")
            assertEquals(mauvais, null, r.reconnue)
        }
        val inconnue = ClientMusique(FaussePorte(200 to """{"ok":false,"phrase":"Je ne reconnais pas.","reconnue":{"id":"$id"}}""")).identifie(audio, "m4a")
        assertEquals(null, inconnue.reconnue)
    }
}
