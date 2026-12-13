package work.igor.commun

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.ClientFils
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.EvenementFil
import work.igor.commun.coeur.LecteurFlux
import work.igor.commun.coeur.PiecesIgor
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** `X-Igor-Pieces` annoncé sur les questions à Igor et les messages des fils ; la composition lue partout où elle revient. */
class PiecesTransportTest {
    private class Retenu(vararg answers: Pair<Int, String>) : Transport {
        val sent = mutableListOf<Pair<String, Map<String, String>>>()
        private val queue = ArrayDeque(answers.toList())
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            sent += url to headers
            val (s, t) = queue.removeFirst()
            return Answer(s, t)
        }
    }

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun client(t: Transport, annonce: String? = PiecesIgor.annonce()) =
        SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L }, piecesAnnoncees = annonce)

    private val question = javaClass.getResource("/pieces/question.json")!!.readText()

    @Test fun laQuestionAnnonceLesPiecesEtLitLaComposition() = runTest {
        val t = Retenu(200 to """{"answer":"Quelle lampe ?","actions":[],"composition":$question}""")
        val r = client(t).ask("allume")
        assertEquals(PiecesIgor.annonce(), t.sent.single().second["X-Igor-Pieces"])
        assertTrue(r.composition!!.pieces.single().contenu is ContenuPiece.Question)
    }

    @Test fun sansAnnonceNiCompositionRienNeChange() = runTest {
        val t = Retenu(200 to """{"answer":"ok","actions":[]}""")
        val r = client(t, annonce = null).ask("x")
        assertTrue(t.sent.single().second.keys.none { it == "X-Igor-Pieces" })
        assertNull(r.composition)
    }

    @Test fun seulementSurIgorEtLesMessagesDesFils() = runTest {
        val t = Retenu(200 to """{"fils":[]}""", 200 to "data: {\"type\":\"fin\",\"texte\":\"ok\",\"composition\":${question.replace("\n", "")}}\n\n")
        val c = client(t)
        ClientFils(c.porte()).liste()
        val evs = ClientFils(c.porte()).envoie("fil-1", "bonjour").toList()
        assertTrue(t.sent[0].second.keys.none { it == "X-Igor-Pieces" })
        assertEquals(PiecesIgor.annonce(), t.sent[1].second["X-Igor-Pieces"])
        val fin = evs.single() as EvenementFil.Fin
        assertEquals("pEx00000002", fin.composition!!.question)
    }

    @Test fun lEvenementFinEtLaRelectureDUnFil() = runTest {
        val l = LecteurFlux()
        l.lis("data: {\"type\":\"fin\",\"texte\":\"t\",\"composition\":{\"v\":9}}")
        assertNull((l.lis("") as EvenementFil.Fin).composition)
        val q = question.replace("\n", "")
        val p = work.igor.commun.coeur.FaussePortePublique(200 to """{"id":"fil-1","titre":"T","messages":[{"role":"user","texte":"allume","a":1,"composition":$q},{"role":"assistant","texte":"Quelle lampe ?","a":2,"composition":$q}]}""")
        val f = ClientFils(p).lit("fil-1")
        assertNull(f.messages[0].composition)
        assertEquals(1, f.messages[1].composition!!.pieces.size)
    }

    @Test fun laConversationGardeLaComposition() = runTest {
        val compo = PiecesIgor.lis(question)
        val talk = Talk(ask = { Reply("Quelle lampe ?", emptyList(), composition = compo) }, transcribe = { _, _ -> "" })
        talk.say("allume")
        assertEquals(compo, talk.lines.value.last().composition)
    }
}
