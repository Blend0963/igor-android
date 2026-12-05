package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.DeviceRules

/** Igor choisi comme assistant d'Android, puis retiré : quand le dire, quand se taire (plan 7, lot A8). */
class AssistantRappelTest {
    private val moi = "work.igor.telephone"
    private val service = "$moi/.IgorVoiceService"
    private val autre = "com.exemple.assistant/.Service"
    private val choisi = AssistantMemoire(choisi = true)

    @Test fun `the role says it when Android has one`() {
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, roleTenu = true, assistant = null, service = null))
        assertEquals(EstAssistant.Non, AssistantRegles.estIgor(moi, roleTenu = false, assistant = null, service = null))
        assertEquals(EstAssistant.Non, AssistantRegles.estIgor(moi, roleTenu = false, assistant = autre, service = autre))
    }

    @Test fun `before roles, the two settings say it`() {
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, null, assistant = service, service = ""))
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, null, assistant = "", service = service))
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, null, assistant = null, service = "$moi/$moi.IgorVoiceService"))
        assertEquals(EstAssistant.Non, AssistantRegles.estIgor(moi, null, assistant = "", service = ""))
        assertEquals(EstAssistant.Non, AssistantRegles.estIgor(moi, null, assistant = autre, service = null))
        // Un paquet dont le nom commence comme celui d'Igor n'est pas Igor.
        assertEquals(EstAssistant.Non, AssistantRegles.estIgor(moi, null, assistant = "$moi.faux/.Service", service = ""))
    }

    @Test fun `a single sign for Igor is enough, whatever the others say`() {
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, roleTenu = false, assistant = service, service = ""))
        assertEquals(EstAssistant.Oui, AssistantRegles.estIgor(moi, roleTenu = true, assistant = autre, service = autre))
    }

    @Test fun `nothing readable, nothing known, nothing said`() {
        assertEquals(EstAssistant.Inconnu, AssistantRegles.estIgor(moi, null, null, null))
        assertFalse(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Inconnu, choisi))
        assertEquals(choisi, AssistantRegles.constate(choisi, EstAssistant.Inconnu))
    }

    @Test fun `seen as the assistant, it is remembered, and the count starts again`() {
        assertEquals(AssistantMemoire(choisi = true), AssistantRegles.constate(AssistantMemoire(), EstAssistant.Oui))
        assertEquals(AssistantMemoire(choisi = true), AssistantRegles.constate(AssistantMemoire(true, 2, true), EstAssistant.Oui))
        // Ne plus l'être n'efface rien : c'est justement ce qu'il faut dire.
        assertEquals(choisi, AssistantRegles.constate(choisi, EstAssistant.Non))
        assertEquals(AssistantMemoire(), AssistantRegles.constate(AssistantMemoire(), EstAssistant.Non))
    }

    @Test fun `it speaks only when Igor was the assistant and no longer is`() {
        assertTrue(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Non, choisi))
        assertFalse(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Oui, choisi))
        // Jamais choisi : rien à regretter.
        assertFalse(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Non, AssistantMemoire()))
        // Pas appairé : rien.
        assertFalse(AssistantRegles.doitDire(DeviceRules.PHONE, false, EstAssistant.Non, choisi))
    }

    @Test fun `never on the tablet nor the car radio, nor before the role is known`() {
        assertFalse(AssistantRegles.doitDire(DeviceRules.TABLET, true, EstAssistant.Non, choisi))
        assertFalse(AssistantRegles.doitDire(DeviceRules.CAR, true, EstAssistant.Non, choisi))
        assertFalse(AssistantRegles.doitDire(null, true, EstAssistant.Non, choisi))
        assertTrue(AssistantRegles.doitDire("invite", true, EstAssistant.Non, choisi))
    }

    @Test fun `later said twice, it stops insisting, until asked again in the settings`() {
        val une = AssistantRegles.plusTard(choisi)
        assertEquals(AssistantMemoire(choisi = true, plusTard = 1), une)
        assertTrue(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Non, une))
        val deux = AssistantRegles.plusTard(une)
        assertTrue(deux.silence)
        assertFalse(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Non, deux))
        // Une troisième fois ne change plus rien.
        assertEquals(deux, AssistantRegles.plusTard(deux))
        val encore = AssistantRegles.reactive(deux)
        assertEquals(choisi, encore)
        assertTrue(AssistantRegles.doitDire(DeviceRules.PHONE, true, EstAssistant.Non, encore))
    }
}
