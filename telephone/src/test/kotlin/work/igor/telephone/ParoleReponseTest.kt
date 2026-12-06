package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Igor ne parle que si la question a été dite au micro (règle de l'utilisateur). */
class ParoleReponseTest {
    private val repondu = AskState.Answered("Baisse la lumière", "C'est fait, le salon est à 30 %.", emptyList())

    @Test fun `question dite au micro - la reponse est dite`() {
        val p = ParoleReponse()
        p.ecoute()
        p.envoiParLaVoix()
        assertEquals(listOf("C'est fait, le salon est à 30 %."), p.aDire(repondu))
    }

    @Test fun `question tapee au clavier - aucune voix`() {
        val p = ParoleReponse()
        p.ecoute()
        p.clavier()
        p.envoiAuClavier()
        assertTrue(p.aDire(repondu).isEmpty())
    }

    @Test fun `ecoute puis clavier puis envoi tape - aucune voix meme si l'ecoute avait commence`() {
        val p = ParoleReponse()
        p.ecoute()
        p.envoiAuClavier()
        assertTrue(p.aDire(repondu).isEmpty())
    }

    @Test fun `sans question (volet ouvert puis reponse affichee) - aucune voix`() {
        assertTrue(ParoleReponse().aDire(repondu).isEmpty())
    }

    @Test fun `un echec avec un texte est dit, si la question a ete dite`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        assertEquals(listOf("Igor ne répond pas."), p.aDire(AskState.Failed("Ouvre la porte", "Igor ne répond pas.")))
        val q = ParoleReponse()
        q.envoiAuClavier()
        assertTrue(q.aDire(AskState.Failed("Ouvre la porte", "Igor ne répond pas.")).isEmpty())
    }

    @Test fun `la reponse n'est dite qu'une fois`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        assertEquals(1, p.aDire(repondu).size)
        assertTrue("la même réponse, montrée de nouveau, n'est pas redite", p.aDire(repondu).isEmpty())
    }

    @Test fun `une nouvelle ecoute oublie la facon de la question precedente`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        p.ecoute()
        assertTrue("on écoute : rien n'a encore été demandé", p.aDire(repondu).isEmpty())
    }

    @Test fun `ce qui coupe la voix en cours`() {
        val p = ParoleReponse()
        assertTrue(p.ecoute())
        assertTrue(p.clavier())
        assertTrue(p.envoiAuClavier())
        assertTrue(p.fermeture())
        // Envoyer une question dite ne coupe rien : Igor ne parle pas pendant l'écoute.
        assertEquals(false, p.envoiParLaVoix())
    }

    @Test fun `les etats sans texte a dire`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        assertTrue(p.aDire(AskState.Thinking("…")).isEmpty())
        assertTrue(p.aDire(AskState.Listening("")).isEmpty())
        assertTrue(p.aDire(AskState.Typing("")).isEmpty())
        assertTrue(p.aDire(AskState.Failed(null, "  ")).isEmpty())
        // Toujours en attente de la vraie réponse.
        assertEquals(1, p.aDire(repondu).size)
    }

    @Test fun `une longue reponse est dite en morceaux de 600 caracteres au plus`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        val longue = (1..60).joinToString(" ") { "Voici la phrase numéro $it de la réponse." }
        val morceaux = p.aDire(AskState.Answered("?", longue, emptyList()))
        assertTrue(morceaux.size > 1)
        assertTrue(morceaux.all { it.length <= 600 })
    }

    @Test fun `le code et les liens ne sont pas dits`() {
        val p = ParoleReponse()
        p.envoiParLaVoix()
        assertEquals(listOf("Voir la page."), p.aDire(AskState.Answered("?", "Voir [la page](https://exemple.invalid).\n```\ncode\n```", emptyList())))
    }
}
