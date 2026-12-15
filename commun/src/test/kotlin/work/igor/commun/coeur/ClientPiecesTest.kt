package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les boutons ⚡ (`POST /site/app/pieces/agir`) et la météo d'une pièce (`GET /site/app/pieces/meteo`). */
class ClientPiecesTest {
    private val jeton = "AbCdEfGhIjKlMnOpQrStUv"

    @Test fun agirFait() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"message":"C'est allumé.","etats":[{"entite":"light.salon","etat":"on"},{"entite":"bad id","etat":"x"}]}""")
        val r = ClientPieces(p).agir(jeton)
        assertEquals(ResultatAgir.Fait("C'est allumé.", mapOf("light.salon" to "on")), r)
        assertEquals(Triple("POST", "/site/app/pieces/agir", """{"jeton":"$jeton"}"""), p.appels.single())
    }

    @Test fun agirDemandeConfirmationPuisRenvoieLeMemeJeton() = runTest {
        val p = FaussePorte(200 to """{"ok":false,"confirmer":"Ouvrir « Portail » ?"}""", 200 to """{"ok":true,"etats":[]}""")
        val c = ClientPieces(p)
        assertEquals(ResultatAgir.AConfirmer("Ouvrir « Portail » ?"), c.agir(jeton))
        assertEquals(ResultatAgir.Fait(null, emptyMap()), c.agir(jeton, confirme = true))
        assertEquals("""{"jeton":"$jeton","confirme":true}""", p.appels[1].third)
    }

    @Test fun laConfirmationRenvoieLeNonceDeLaQuestion() = runTest {
        val nonce = "NoNcE_0123456789abcdef"
        val jeton = "JetonDuNonce0123456789"
        val p = FaussePorte(200 to """{"ok":false,"confirmer":"Ouvrir « Portail » ?","nonce":"$nonce"}""", 200 to """{"ok":true,"etats":[]}""")
        val c = ClientPieces(p)
        assertEquals(ResultatAgir.AConfirmer("Ouvrir « Portail » ?"), c.agir(jeton))
        // Un autre client (le branchement en crée un par toucher) retrouve le nonce du même jeton.
        assertEquals(ResultatAgir.Fait(null, emptyMap()), ClientPieces(p).agir(jeton, confirme = true))
        assertEquals("""{"jeton":"$jeton","confirme":true,"nonce":"$nonce"}""", p.appels[1].third)
    }

    @Test fun uneQuestionReposeeApresConfirmationEstRendue() = runTest {
        // Le nonce a expiré (30 s) : le cœur repose la question, elle revient comme une question.
        val p = FaussePorte(200 to """{"ok":false,"confirmer":"Ouvrir « Portail » ?","nonce":"NoNcE_0123456789abcdeX"}""")
        assertEquals(ResultatAgir.AConfirmer("Ouvrir « Portail » ?"), ClientPieces(p).agir("UnAutreJeton0123456789", confirme = true))
    }

    @Test fun agirRefusEnMots() = runTest {
        val cas = listOf(
            404 to "Ce bouton n'est plus valable.", 403 to "Ce n'est pas permis ici.", 429 to "Trop de touches : attendez un peu.",
            502 to "La maison ne répond pas.", 400 to "Demande refusée.", 401 to "Ce téléphone n'est pas (ou plus) reconnu par le site.",
        )
        cas.forEach { (s, mot) -> assertEquals(ResultatAgir.Refus(mot), ClientPieces(FaussePorte(s to """{"ok":false,"error":"x"}""")).agir(jeton)) }
        assertEquals(ResultatAgir.Refus("La clé n'est pas là."), ClientPieces(FaussePorte(403 to """{"ok":false,"error":"clé absente"}""")).agir(jeton))
    }

    @Test fun unJetonMalFormeNePartPas() = runTest {
        val p = FaussePorte()
        assertEquals(ResultatAgir.Refus("Ce bouton n'est plus valable."), ClientPieces(p).agir("court"))
        assertTrue(p.appels.isEmpty())
    }

    @Test fun meteoDUnLieu() = runTest {
        val p = FaussePorte(200 to "{}")
        assertEquals("{}", ClientPieces(p).meteo("zone.travail"))
        assertEquals("/site/app/pieces/meteo?lieu=zone.travail", p.appels.single().second)
        val q = FaussePorte()
        assertEquals(null, ClientPieces(q).meteo("../etc"))
        assertTrue(q.appels.isEmpty())
    }
}
