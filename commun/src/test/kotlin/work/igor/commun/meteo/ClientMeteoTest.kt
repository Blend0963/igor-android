package work.igor.commun.meteo

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/** Une porte qui répond d'après un script et retient les appels. */
private class PorteScript(vararg reponses: Pair<Int, String>) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        val (s, t) = file.removeFirst()
        return Answer(s, t)
    }
}

class ClientMeteoTest {
    private val reponse = """{"v":1,"lieu":{"id":"ici","nom":"Levallois-Perret"},"t":1,"departement":null,"procheMaison":false,
        "maintenant":{"temp":9,"ressentie":7,"code":3,"jour":true},"pluie15":[],"heures":[],"jours":[],"air":null,"pollens":null,"vigilance":null,"sources":[]}"""
    private val uuid = "0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f"

    @Test fun `ici part avec la position arrondie au centieme`() = runTest {
        val p = PorteScript(200 to reponse)
        val m = ClientMeteo(p).meteo(LieuMeteo.ICI, 48.89712, 2.28764)
        assertEquals("Levallois-Perret", m.lieu.nom)
        assertEquals(Triple("GET", "/site/app/meteo?lieu=ici&lat=48.90&lon=2.29", null), p.appels.single())
    }

    @Test fun `ici sans position ne part pas, maison et un lieu enregistre partent sans position`() = runTest {
        val p = PorteScript(200 to reponse, 200 to reponse)
        try { ClientMeteo(p).meteo(LieuMeteo.ICI, null, null); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        ClientMeteo(p).meteo(LieuMeteo.MAISON, 48.9, 2.3)
        ClientMeteo(p).meteo(uuid, null, null)
        assertEquals(listOf("/site/app/meteo?lieu=maison", "/site/app/meteo?lieu=$uuid"), p.appels.map { it.second })
    }

    @Test fun `un identifiant de lieu illisible ne part pas`() = runTest {
        val p = PorteScript()
        for (id in listOf("../x", "maison&lat=1", uuid.uppercase(), "")) {
            try { ClientMeteo(p).meteo(id, null, null); fail(id) } catch (e: SiteException) { assertEquals(400, e.status) }
            try { ClientMeteo(p).retire(id); fail(id) } catch (e: SiteException) { assertEquals(400, e.status) }
        }
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `les refus du site sont dits en francais`() = runTest {
        for ((s, mot) in listOf(404 to "position inconnue", 409 to "trop", 429 to "too soon", 503 to "météo indisponible", 403 to "refused")) {
            try { ClientMeteo(PorteScript(s to """{"ok":false,"error":"$mot"}""")).meteo(LieuMeteo.MAISON, null, null); fail() } catch (e: SiteException) {
                assertEquals(s, e.status)
                assertTrue(e.message!!.isNotBlank())
            }
        }
        try { ClientMeteo(PorteScript(200 to "{}")).meteo(LieuMeteo.MAISON, null, null); fail() } catch (e: SiteException) { assertEquals(200, e.status) }
    }

    @Test fun `les lieux enregistres, lire, ajouter, retirer`() = runTest {
        val p = PorteScript(200 to """{"lieux":[{"id":"$uuid","nom":"Bureau"}]}""", 200 to """{"id":"$uuid"}""", 200 to """{"ok":true}""")
        val c = ClientMeteo(p)
        assertEquals(listOf(LieuMeteo(uuid, "Bureau")), c.lieux())
        assertEquals(uuid, c.ajoute("  Bureau\n", 48.87654, 2.3456))
        c.retire(uuid)
        assertEquals("/site/app/meteo/lieux", p.appels[1].second)
        assertEquals("POST", p.appels[1].first)
        assertEquals("""{"nom":"Bureau","lat":48.88,"lon":2.35}""", p.appels[1].third)
        assertEquals(Triple("DELETE", "/site/app/meteo/lieux/$uuid", null), p.appels[2])
    }

    @Test fun `ajouter sans nom ou hors de la Terre ne part pas`() = runTest {
        val p = PorteScript()
        for ((n, lat) in listOf(" " to 1.0, "A" to 95.0, "A" to Double.NaN)) {
            try { ClientMeteo(p).ajoute(n, lat, 2.0); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        }
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `chercher encode la demande, 2 a 80 caracteres`() = runTest {
        val p = PorteScript(200 to """{"ok":true,"lieux":[{"nom":"Saint-Étienne","detail":"France","lat":45.43,"lon":4.39}]}""")
        val r = ClientMeteo(p).cherche(" Saint-Étienne & co ")
        assertEquals("Saint-Étienne", r.single().nom)
        assertEquals("/site/app/meteo/chercher?q=Saint-%C3%89tienne%20%26%20co", p.appels.single().second)
        try { ClientMeteo(p).cherche("a"); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
    }

    @Test fun `le moment se lit par sa route`() = runTest {
        val p = PorteScript(200 to """{"v":1,"a":5,"liste":[]}""")
        assertEquals(MomentListe(5, emptyList()), ClientMeteo(p).moment())
        assertEquals("/site/app/moment", p.appels.single().second)
    }

    @Test fun `la recherche n encode rien que le transport ou le site re-encoderaient, et le chemin signe est celui envoye`() = runTest {
        val keys = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val envois = mutableListOf<Pair<String, Map<String, String>>>()
        val t = object : work.igor.commun.Transport {
            override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
                envois += url to headers
                return Answer(200, """{"ok":true,"lieux":[]}""")
            }
        }
        val site = work.igor.commun.SiteAddress("igor.example", "https://igor.example")
        val c = work.igor.commun.SiteClient(site, work.igor.commun.JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })
        for ((q, attendu) in listOf(
            "L'Isle-sur-la-Sorgue" to "/site/app/meteo/chercher?q=L%27Isle-sur-la-Sorgue",
            "Villeneuve d'Ascq" to "/site/app/meteo/chercher?q=Villeneuve%20d%27Ascq",
        )) {
            envois.clear()
            ClientMeteo(c.porte()).cherche(q)
            val (url, h) = envois.single()
            assertEquals("https://igor.example$attendu", url)
            // Rien que des caractères qu'aucune couche ne réécrit : la requête part telle quelle.
            val uri = java.net.URI(url)
            assertEquals(attendu, uri.rawPath + "?" + uri.rawQuery)
            assertTrue(attendu.substringAfter("?q=").all { it.isLetterOrDigit() || it in "-._~%" })
            val texte = work.igor.commun.Protocol.signingString("0123456789abcdef01234567", "GET", "igor.example", attendu, h["X-Igor-Time"]!!.toLong(), h["X-Igor-Nonce"]!!, work.igor.commun.Protocol.bodyHash(ByteArray(0)))
            val ok = java.security.Signature.getInstance("SHA256withECDSA").apply { initVerify(keys.public); update(texte.toByteArray()) }
                .verify(java.util.Base64.getDecoder().decode(h["X-Igor-Signature"]))
            assertTrue(q, ok)
        }
        assertEquals("a%2Bb%2Fc%3Fd%23e%C3%A9~", ClientMeteo.encode("a+b/c?d#eé~"))
    }
}
