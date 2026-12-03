package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private class AdminScripted(vararg answers: Pair<Int, String>) : Transport {
    val urls = mutableListOf<String>()
    val bodies = mutableListOf<String?>()
    private val queue = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        urls += "$method $url"; bodies += body?.decodeToString()
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
}

/** Contrat § 8 : gérer les appareils depuis l'application (un appareil administrateur). */
class AppareilsTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private val me = "0123456789abcdef01234567"
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, me, clock = { 1_000L })
    private fun body(s: String?) = Json.parseToJsonElement(s!!) as JsonObject

    private val list = """{
      "roles":[{"nom":"telephone","admin":true},{"nom":"tablette","admin":false},{"nom":"Mauvais Rôle!","admin":false}],
      "appareils":[
        {"id":"0123456789abcdef01234567","nom":"Mon téléphone","role":"telephone","empreinte":"ABCD-EFGH-2345","etat":"active","cree":1000,"vu":5000,"verrouille":false,
         "rapporte":{"battery":72,"charging":true,"screen":"on","capacites":["sms","inventee"],"stateAt":4000,"positionAt":4500},"capacites":["sms","inventee","appels"]},
        {"id":"aaaaaaaaaaaaaaaaaaaaaaaa","nom":"Tablette\u0007 du mur","role":"tablette","empreinte":"WXYZ-2345-ABCD","etat":"pending","cree":2000,"vu":null,"verrouille":true},
        {"id":"../etc","nom":"Intrus","role":"tablette","empreinte":"ABCD-EFGH-2345","etat":"active","cree":1,"vu":null,"verrouille":false},
        {"id":"bbbbbbbbbbbbbbbbbbbbbbbb","nom":"Vieux","role":"tablette","empreinte":"pas une empreinte","etat":"active","cree":1,"vu":null,"verrouille":false},
        {"id":"cccccccccccccccccccccccc","nom":"Parti","role":"autoradio","empreinte":"QRST-UVWX-6723","etat":"revoked","cree":3,"verrouille":false}
      ]}"""

    @Test fun `the list of devices, read strictly`() = runTest {
        val t = AdminScripted(200 to list)
        val l = client(t).appareils()
        assertEquals("GET https://igor.example/site/app/appareils", t.urls[0])
        assertEquals(listOf(AdminRole("telephone", true), AdminRole("tablette", false)), l.roles)
        // A bad id or a bad print: left out.
        assertEquals(listOf("0123456789abcdef01234567", "aaaaaaaaaaaaaaaaaaaaaaaa", "cccccccccccccccccccccccc"), l.devices.map { it.id })
        val phone = l.devices[0]
        assertEquals("Mon téléphone", phone.name)
        assertEquals(DeviceStatus.Active, phone.status)
        assertEquals("ABCD-EFGH-2345", phone.fingerprint)
        assertEquals(5000L, phone.seen)
        assertEquals(72, phone.reported!!.battery)
        assertEquals(true, phone.reported!!.charging)
        assertEquals(true, phone.reported!!.screenOn)
        assertEquals(4000L, phone.reported!!.stateAt)
        // Only the closed list of capacities.
        assertEquals(listOf("sms", "appels"), phone.capacites)
        assertTrue(phone.isMe(me))
        val tab = l.devices[1]
        assertEquals("Tablette du mur", tab.name)
        assertEquals(DeviceStatus.Pending, tab.status)
        assertEquals(null, tab.seen)
        assertEquals(true, tab.locked)
        assertEquals(null, tab.reported)
        assertEquals(DeviceStatus.Revoked, l.devices[2].status)
    }

    @Test fun `a list that is not one is said, never half read`() = runTest {
        for (b in listOf("pas du json", "[]", """{"roles":[]}""", """{"appareils":{}}""")) {
            try { client(AdminScripted(200 to b)).appareils(); fail(b) } catch (e: SiteException) { assertEquals("Réponse du site illisible.", e.message) }
        }
    }

    @Test fun `a device that is not an administrator is told so`() = runTest {
        try { client(AdminScripted(403 to """{"error":"not allowed"}""")).appareils(); fail() } catch (e: SiteException) {
            assertEquals(403, e.status)
            assertEquals("Cet appareil n'est pas administrateur.", e.message)
        }
    }

    @Test fun `a site without the page says to update Igor`() = runTest {
        try { client(AdminScripted(404 to "{}")).appareils(); fail() } catch (e: SiteException) {
            assertEquals(404, e.status)
            assertTrue(e.message!!.contains("mettez Igor à jour"))
        }
    }

    @Test fun `a code for a new device, its name cleaned`() = runTest {
        val t = AdminScripted(200 to """{"code":"ABCDEFGH2","expire":301000}""")
        val c = client(t).appareilCode("  Tablette\n du salon  ", "tablette")
        assertEquals(PairingCode("ABCDEFGH2", 301000L), c)
        assertEquals("POST https://igor.example/site/app/appareils/code", t.urls[0])
        val b = body(t.bodies[0])
        assertEquals("Tablette du salon", b["nom"]!!.jsonPrimitive.content)
        assertEquals("tablette", b["role"]!!.jsonPrimitive.content)
    }

    @Test fun `no name or a bad role, nothing is sent`() = runTest {
        val t = AdminScripted()
        for ((n, r) in listOf("   " to "tablette", "Tablette" to "", "Tablette" to "Rôle faux")) {
            try { client(t).appareilCode(n, r); fail("$n/$r") } catch (e: SiteException) { assertEquals(0, e.status) }
        }
        assertEquals(0, t.urls.size)
    }

    @Test fun `a code that does not look like one is not shown`() = runTest {
        for (b in listOf("""{"code":"abc","expire":1}""", """{"code":"ABCDEFGH2"}""", """{"code":"ABCDEFGHI","expire":1}""")) {
            try { client(AdminScripted(200 to b)).appareilCode("T", "tablette"); fail(b) } catch (e: SiteException) { assertEquals("Réponse du site illisible.", e.message) }
        }
    }

    @Test fun `confirm, unlock, revoke and the test notification`() = runTest {
        val t = AdminScripted(200 to """{"ok":true}""", 200 to """{"ok":true}""", 200 to """{"ok":true}""", 200 to """{"ok":true}""")
        val c = client(t)
        val id = "aaaaaaaaaaaaaaaaaaaaaaaa"
        assertEquals(Outcome.Done, c.appareilGeste(DeviceGesture.Confirm, id))
        assertEquals(Outcome.Done, c.appareilGeste(DeviceGesture.Unlock, id))
        assertEquals(Outcome.Done, c.appareilGeste(DeviceGesture.Revoke, id))
        assertEquals(Outcome.Done, c.appareilGeste(DeviceGesture.Test, id))
        assertEquals(listOf("confirmer", "deverrouiller", "revoquer", "essai").map { "POST https://igor.example/site/app/appareils/$it" }, t.urls)
        t.bodies.forEach { assertEquals(id, body(it)["id"]!!.jsonPrimitive.content) }
    }

    @Test fun `revoking oneself or the last administrator is refused plainly`() = runTest {
        val c = client(AdminScripted(409 to """{"error":"un appareil ne se révoque pas lui-même"}""", 409 to """{"error":"c'est le dernier administrateur actif"}"""))
        assertEquals(Outcome.Failed("Cet appareil ne peut pas se révoquer lui-même."), c.appareilGeste(DeviceGesture.Revoke, me))
        assertEquals(Outcome.Failed("C'est le dernier administrateur : il ne peut pas être révoqué."), c.appareilGeste(DeviceGesture.Revoke, "aaaaaaaaaaaaaaaaaaaaaaaa"))
    }

    @Test fun `other refusals are said, a bad id is never sent`() = runTest {
        val t = AdminScripted(404 to "{}", 403 to "{}")
        val c = client(t)
        assertEquals(Outcome.Failed("Cet appareil n'existe plus, ou il n'y a rien à faire."), c.appareilGeste(DeviceGesture.Confirm, "aaaaaaaaaaaaaaaaaaaaaaaa"))
        assertEquals(Outcome.Failed("Cet appareil n'est pas administrateur."), c.appareilGeste(DeviceGesture.Unlock, "aaaaaaaaaaaaaaaaaaaaaaaa"))
        assertTrue(c.appareilGeste(DeviceGesture.Revoke, "../x") is Outcome.Failed)
        assertEquals(2, t.urls.size)
    }

    @Test fun `the administrator role is the one that gives every right`() {
        assertEquals("telephone (tous les droits)", AdminRole("telephone", true).label)
        assertEquals("tablette", AdminRole("tablette", false).label)
    }
}
