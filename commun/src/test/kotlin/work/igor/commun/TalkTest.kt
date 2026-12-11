package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkTest {
    @Test fun `a question and its answer, with what was done and the cards`() = runTest {
        val scene = Json.parseToJsonElement("""{"type":"custom:igor-tiles-card","tiles":[{"entity":"light.a","name":"A"}]}""") as JsonObject
        val t = Talk(ask = { Reply("C'est fait.", listOf("Salon · 30 %"), listOf(scene)) }, transcribe = { _, _ -> error("no") })
        t.say("  Baisse le salon ")
        assertEquals(2, t.lines.value.size)
        assertEquals(Said(true, "Baisse le salon"), t.lines.value[0])
        val answer = t.lines.value[1]
        assertEquals("C'est fait.", answer.text)
        assertEquals(listOf("Salon · 30 %"), answer.done)
        assertTrue(answer.scene.single() is Card.Tiles)
        assertEquals(null, t.busy.value)
    }

    @Test fun `nothing typed sends nothing`() = runTest {
        var asked = false
        val t = Talk(ask = { asked = true; Reply("", emptyList()) }, transcribe = { _, _ -> "" })
        t.say("   ")
        assertTrue(!asked && t.lines.value.isEmpty())
    }

    @Test fun `the voice goes through the site, then the question`() = runTest {
        var heard: Pair<Int, String>? = null
        val t = Talk(ask = { Reply("Bonsoir.", emptyList()) }, transcribe = { a, m -> heard = a.size to m; "bonsoir" })
        t.spoken(ByteArray(10), "audio/mp4")
        assertEquals(10 to "audio/mp4", heard)
        assertEquals(listOf("bonsoir", "Bonsoir."), t.lines.value.map { it.text })
    }

    @Test fun `a phrase taken by the device (read my messages) goes neither to Igor nor to the thread`() = runTest {
        var asked = false
        val t = Talk(ask = { asked = true; Reply("", emptyList()) }, transcribe = { _, _ -> "lis mes messages" })
        assertTrue(t.spoken(ByteArray(3), "audio/mp4") { it == "lis mes messages" })
        assertTrue(!asked)
        assertTrue(t.lines.value.isEmpty())
        // Une autre phrase part à Igor comme avant
        val u = Talk(ask = { Reply("Bonsoir.", emptyList()) }, transcribe = { _, _ -> "bonsoir" })
        assertTrue(!u.spoken(ByteArray(3), "audio/mp4") { false })
        assertEquals(listOf("bonsoir", "Bonsoir."), u.lines.value.map { it.text })
    }

    @Test fun `le texte du micro en direct part comme une question dite, sans retranscrire`() = runTest {
        var transcrit = false
        val t = Talk(ask = { Reply("Bonsoir.", emptyList()) }, transcribe = { _, _ -> transcrit = true; "" })
        assertTrue(!t.entendu { "bonsoir" })
        assertTrue(!transcrit)
        assertEquals(listOf("bonsoir", "Bonsoir."), t.lines.value.map { it.text })
        // Le secours en panne : dit dans la conversation, rien ne part.
        val u = Talk(ask = { Reply("", emptyList()) }, transcribe = { _, _ -> "" })
        u.entendu { throw SiteException(502, "Transcription indisponible.") }
        assertEquals(listOf(Said(false, "Transcription indisponible.", failed = true)), u.lines.value)
    }

    @Test fun `nothing heard is said, nothing asked`() = runTest {
        var asked = false
        val t = Talk(ask = { asked = true; Reply("", emptyList()) }, transcribe = { _, _ -> "  " })
        t.spoken(ByteArray(3), "audio/mp4")
        assertTrue(!asked)
        assertEquals(listOf(Said(false, "Je n'ai rien entendu.", failed = true)), t.lines.value)
    }

    @Test fun `a failure is said in the thread, the question kept`() = runTest {
        val t = Talk(ask = { throw SiteException(502, "Igor ne répond pas.") }, transcribe = { _, _ -> throw java.io.IOException("x") })
        t.say("bonsoir")
        assertEquals(Said(false, "Igor ne répond pas.", failed = true), t.lines.value[1])
        t.spoken(ByteArray(3), "audio/mp4")
        assertEquals(Said(false, "Le site ne répond pas.", failed = true), t.lines.value[2])
    }

    @Test fun `the thread keeps the last hundred lines`() = runTest {
        val t = Talk(ask = { Reply("ok", emptyList()) }, transcribe = { _, _ -> "" })
        repeat(60) { t.say("q$it") }
        assertEquals(100, t.lines.value.size)
        assertEquals("ok", t.lines.value.last().text)
    }
}
