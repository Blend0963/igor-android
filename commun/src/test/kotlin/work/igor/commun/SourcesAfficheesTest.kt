package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** « Sources affichées › » : la liste des interrupteurs, ce qu'elle garde, ce qu'elle envoie au site. */
class SourcesAfficheesTest {
    private fun st(attrs: String) = EntityState("media_player.videoprojecteur", "on", Json.parseToJsonElement(attrs) as JsonObject)
    private val vp = st("""{"source_list":["HDMI 1","HDMI 2","Wi-Fi","USB"],"source":"HDMI 1"}""")
    private val spec = TileSpec("media_player.videoprojecteur", "Vidéoprojecteur", null, sources = linkedMapOf("HDMI 2" to "Console", "HDMI 1" to "HDMI 1"))

    @Test fun `toutes les sources du lecteur, dans son ordre, affichees selon la tuile, avec leur nom`() {
        val l = SourcesAffichees.lignes(vp, spec)
        assertEquals(listOf("HDMI 1", "HDMI 2", "Wi-Fi", "USB"), l.map { it.source })
        assertEquals(listOf(true, true, false, false), l.map { it.affichee })
        assertEquals(listOf("HDMI 1", "Console", "Wi-Fi", "USB"), l.map { it.nom })
    }

    @Test fun `une source que le site refuserait n'est pas proposee`() {
        val drole = st("""{"source_list":["HDMI 1","HDMI 2 ","<TV>","Bien\u0007","${"x".repeat(61)}"," ","USB"]}""")
        assertEquals(listOf("HDMI 1", "USB"), SourcesAffichees.lignes(drole, null).map { it.source })
        assertTrue(SourcesAffichees.acceptee("Wi-Fi"))
        assertTrue(!SourcesAffichees.acceptee("a\u2028b"))
    }

    @Test fun `une tuile qui ne choisit rien affiche tout`() {
        assertEquals(listOf(true, true, true, true), SourcesAffichees.lignes(vp, TileSpec(vp.entityId, null, null)).map { it.affichee })
        assertEquals(4, SourcesAffichees.lignes(vp, null).count { it.affichee })
    }

    @Test fun `un lecteur sans sources n'a pas la ligne`() {
        assertTrue(SourcesAffichees.lignes(st("""{}"""), spec).isEmpty())
        assertTrue(SourcesAffichees.lignes(EntityState("light.a", "on", JsonObject(emptyMap())), null).isEmpty())
    }

    @Test fun `basculer, sans jamais masquer la derniere`() {
        val l = SourcesAffichees.lignes(vp, spec)
        val moins = SourcesAffichees.bascule(l, "HDMI 2")!!
        assertEquals(listOf("HDMI 1"), SourcesAffichees.visibles(moins))
        assertNull(SourcesAffichees.bascule(moins, "HDMI 1"))
        assertEquals(listOf("HDMI 1", "USB"), SourcesAffichees.visibles(SourcesAffichees.bascule(moins, "USB")!!))
        assertNull(SourcesAffichees.bascule(l, "Inconnue"))
    }

    @Test fun `pas plus de vingt sources affichees`() {
        val many = st("""{"source_list":[${(1..25).joinToString(",") { "\"S$it\"" }}]}""")
        val l = SourcesAffichees.lignes(many, TileSpec(many.entityId, null, null, sources = linkedMapOf("S1" to "S1")))
        var cur = l
        for (i in 2..20) cur = SourcesAffichees.bascule(cur, "S$i")!!
        assertEquals(20, SourcesAffichees.visibles(cur).size)
        assertNull(SourcesAffichees.bascule(cur, "S21"))
        // Une tuile sans choix et plus de vingt sources : les vingt premières sont affichées.
        assertEquals(20, SourcesAffichees.lignes(many, null).count { it.affichee })
    }

    @Test fun `la tuile apres le reglage garde les noms deja donnes, comme le site`() {
        val l = SourcesAffichees.bascule(SourcesAffichees.lignes(vp, spec), "USB")!!
        assertEquals(linkedMapOf("HDMI 1" to "HDMI 1", "HDMI 2" to "Console", "USB" to "USB"), SourcesAffichees.tuile(l))
        assertEquals(listOf("HDMI 1", "HDMI 2", "USB"), SourcesAffichees.tuile(l).keys.toList())
    }

    private class Scripted(private val status: Int, private val body: String = "{}") : Transport {
        val sent = mutableListOf<Pair<String, ByteArray?>>()
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            sent += "$method $url" to body
            return Answer(status, this.body)
        }
    }
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun client(t: Transport) = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `le reglage part signe vers le site, liste des sources affichees`() = runTest {
        val t = Scripted(200, """{"ok":true,"tuiles":2}""")
        assertEquals(Outcome.Done, client(t).sourcesAffichees("media_player.videoprojecteur", listOf("HDMI 1", "HDMI 2")))
        assertEquals("POST https://igor.example/site/app/sources", t.sent.single().first)
        val body = Json.parseToJsonElement(String(t.sent.single().second!!)) as JsonObject
        assertEquals(JsonPrimitive("media_player.videoprojecteur"), body["entity_id"])
        assertEquals(JsonArray(listOf(JsonPrimitive("HDMI 1"), JsonPrimitive("HDMI 2"))), body["visibles"])
        assertEquals(setOf("entity_id", "visibles"), body.keys)
    }

    @Test fun `rien ne part pour un reglage que le site refuserait`() = runTest {
        val t = Scripted(200)
        val c = client(t)
        assertTrue(c.sourcesAffichees("light.a", listOf("HDMI 1")) is Outcome.Failed)
        assertTrue(c.sourcesAffichees("media_player.videoprojecteur", emptyList()) is Outcome.Failed)
        assertTrue(c.sourcesAffichees("media_player.videoprojecteur", (1..21).map { "S$it" }) is Outcome.Failed)
        assertTrue(t.sent.isEmpty())
    }

    @Test fun `les refus du site, en mots`() = runTest {
        val mots = mapOf(
            403 to "Cet appareil n'a pas le droit de régler ce lecteur.",
            404 to "Ce lecteur n'est sur aucune tuile des tableaux de cet appareil.",
            429 to "Trop de réglages d'un coup : réessayez dans quelques minutes.",
            503 to "Le site ne peut pas encore écrire les tableaux : réglez son compte d'écriture.",
            502 to "Home Assistant ne répond pas.",
            400 to "Le site a refusé ce réglage.",
        )
        for ((status, mot) in mots) assertEquals(Outcome.Failed(mot), client(Scripted(status)).sourcesAffichees("media_player.videoprojecteur", listOf("HDMI 1")))
    }
}
