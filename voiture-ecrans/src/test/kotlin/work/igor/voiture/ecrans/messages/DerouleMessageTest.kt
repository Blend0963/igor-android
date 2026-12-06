package work.igor.voiture.ecrans.messages

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.MessageVoiture

private const val ID1 = "0f8fad5b-d9cb-469f-a165-70867728950e"
private const val ID2 = "7c9e6679-7425-40de-944b-e07fc1f90ae7"
private val PAUL = MessageVoiture(ID1, "Messagerie", "Paul", "On mange à 20 h ?", 1_000, repondre = true)

/** Des pièces écrites d'avance : ce qui est dit, les réponses données dans l'ordre, ce qui part au téléphone. */
private class Fausses(
    val reponses: ArrayDeque<Boolean?> = ArrayDeque(),
    val dictee: String? = "D'accord, à tout à l'heure",
    val envoi: EnvoiMessage = EnvoiMessage.Envoye,
) : PiecesMessage {
    val dits = mutableListOf<String>()
    val envoyes = mutableListOf<Pair<String, String>>()
    val lus = mutableListOf<String>()
    override suspend fun dit(phrase: String) { dits += phrase }
    override suspend fun ecoute(): String? = dictee
    override suspend fun ouiNon(): Boolean? = reponses.removeFirstOrNull()
    override suspend fun envoie(id: String, texte: String): EnvoiMessage { envoyes += id to texte; return envoi }
    override suspend fun marqueLu(id: String) { lus += id }
}

class DerouleMessageTest {
    @Test fun `la lecture n'est plus en plein ecran, le reste si`() {
        org.junit.Assert.assertFalse(pleinEcran(EtapeMessage.Lecture("Paul · WhatsApp")))
        org.junit.Assert.assertTrue(pleinEcran(EtapeMessage.Dictee("Paul")))
        org.junit.Assert.assertTrue(pleinEcran(EtapeMessage.Envoi("Paul")))
        org.junit.Assert.assertTrue(pleinEcran(EtapeMessage.Fin("Paul", "Envoyé", true)))
    }

    private fun deroule(p: Fausses, liste: List<MessageVoiture> = listOf(PAUL), demande: Boolean = true): List<EtapeMessage?> {
        val etapes = mutableListOf<EtapeMessage?>()
        runTest { DerouleMessage(p) { etapes += it }.deroule(liste, demande) }
        return etapes
    }

    @Test fun `touche, le message est annonce, lu, puis repondre, dicter, relire, envoyer`() {
        val p = Fausses(ArrayDeque(listOf(true, true)))
        val etapes = deroule(p)
        assertEquals(
            listOf("Message de Paul sur Messagerie.", "On mange à 20 h ?", "Répondre ?", "Je vous écoute.", "Vous répondez : « D'accord, à tout à l'heure ». Envoyer ?", "Réponse envoyée."),
            p.dits,
        )
        assertEquals(listOf(ID1 to "D'accord, à tout à l'heure"), p.envoyes)
        assertEquals(listOf(ID1), p.lus)
        assertEquals(
            listOf("Lecture", "Question:Repondre", "Dictee", "Question:Envoyer", "Envoi", "Fin"),
            etapes.filterNotNull().map { it.nom() },
        )
        assertNull(etapes.last())
        // L'écran ne montre jamais le texte du message.
        assertTrue(etapes.filterNotNull().none { it.toString().contains("20 h") })
    }

    @Test fun `annonce automatique — je le lis ? non, rien n'est lu ni marque`() {
        val p = Fausses(ArrayDeque(listOf(false)))
        deroule(p, demande = false)
        assertEquals(listOf("Message de Paul sur Messagerie, je le lis ?"), p.dits)
        assertTrue(p.lus.isEmpty())
    }

    @Test fun `sans reponse rapide, pas de question repondre`() {
        val p = Fausses()
        deroule(p, listOf(PAUL.copy(repondre = false)))
        assertEquals(listOf("Message de Paul sur Messagerie.", "On mange à 20 h ?"), p.dits)
        assertTrue(p.envoyes.isEmpty())
    }

    @Test fun `envoyer ? non — rien ne part`() {
        val p = Fausses(ArrayDeque(listOf(true, false)))
        deroule(p)
        assertTrue(p.envoyes.isEmpty())
        assertEquals("Je n'envoie rien.", p.dits.last())
    }

    @Test fun `rien entendu a la dictee, ou pas de reponse — on s'arrete proprement`() {
        val p = Fausses(ArrayDeque(listOf(true)), dictee = "  ")
        deroule(p)
        assertEquals("Je n'ai rien entendu : rien n'est envoyé.", p.dits.last())
        val q = Fausses(ArrayDeque(listOf(null)))
        deroule(q)
        assertTrue(q.envoyes.isEmpty())
    }

    @Test fun `chaque issue de l'envoi a sa phrase`() {
        for ((e, phrase) in listOf(
            EnvoiMessage.PasDeReponse to "Cette application ne permet pas de répondre.",
            EnvoiMessage.Introuvable to "Ce message n'est plus sur le téléphone.",
            EnvoiMessage.HorsLigne to "Le téléphone ne répond pas.",
            EnvoiMessage.Refuse to "Le téléphone refuse la réponse.",
            EnvoiMessage.Echec to "La réponse n'est pas partie.",
        )) {
            val p = Fausses(ArrayDeque(listOf(true, true)), envoi = e)
            deroule(p)
            assertEquals(phrase, p.dits.last())
        }
    }

    @Test fun `plusieurs messages — du plus ancien au plus recent, une dictee trop longue est coupee`() {
        val p = Fausses(ArrayDeque(listOf(false, false)), dictee = "a".repeat(700))
        deroule(p, listOf(PAUL.copy(id = ID2, a = 2_000, de = ""), PAUL))
        assertEquals("Message de Paul sur Messagerie.", p.dits[0])
        assertEquals("Message sur Messagerie.", p.dits[3])
        val q = Fausses(ArrayDeque(listOf(true, true)), dictee = "a".repeat(700))
        deroule(q)
        assertEquals(500, q.envoyes.single().second.length)
    }

    @Test fun `oui ou non, entendus`() {
        for (t in listOf("oui", "Oui !", "ouais", "vas-y", "d'accord", "oui, envoie", "OK")) assertEquals(t, true, OuiNon.lit(t))
        for (t in listOf("non", "Non merci", "laisse tomber", "annule", "pas maintenant")) assertEquals(t, false, OuiNon.lit(t))
        for (t in listOf("", "peut-être", "bonjour")) assertNull(t, OuiNon.lit(t))
    }

    @Test fun `lis mes messages, dit a Igor`() {
        for (t in listOf("Lis mes messages", "lire mes messages", "Igor, lis-moi mes messages.", "mes messages")) assertTrue(t, OrdreMessages.demande(t))
        for (t in listOf("envoie un message à Paul", "quels messages a-t-on de la maison", "allume la lumière")) assertFalse(t, OrdreMessages.demande(t))
    }

    @Test fun `les nouveaux messages a annoncer — rien au premier coup d'oeil, puis seulement les nouveaux`() {
        val n = NouveauxMessages()
        assertEquals(emptyList<MessageVoiture>(), n.voit(listOf(PAUL)))
        val autre = PAUL.copy(id = ID2, a = 2_000)
        assertEquals(listOf(autre), n.voit(listOf(autre, PAUL)))
        assertEquals(emptyList<MessageVoiture>(), n.voit(listOf(autre, PAUL)))
        n.oublie()
        assertEquals(emptyList<MessageVoiture>(), n.voit(listOf(autre)))
    }

    @Test fun `le mot de la carte — qui et ou, jamais le texte`() {
        assertEquals("Paul · Messagerie", MotsMessage.carte(PAUL))
        assertEquals("Messagerie", MotsMessage.carte(PAUL.copy(de = "")))
    }
}

private fun EtapeMessage.nom(): String = when (this) {
    is EtapeMessage.Question -> "Question:${question.name}"
    is EtapeMessage.Lecture -> "Lecture"
    is EtapeMessage.Dictee -> "Dictee"
    is EtapeMessage.Envoi -> "Envoi"
    is EtapeMessage.Fin -> "Fin"
}
