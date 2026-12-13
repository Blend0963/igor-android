package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * « Assistant prêt / pas prêt » (mur complet, L6) : le geste de l'assistant qui cesse de marcher alors qu'Igor semble
 * choisi. Les trois signes d'Android (le rôle, `assistant`, `voice_interaction_service`) et le service relié ou non.
 */
class AssistantDiagnosticTest {
    private val moi = "work.igor.telephone"
    private val service = "$moi/.IgorVoiceService"
    private val porte = "$moi/.AssistActivity"
    private val autre = "com.exemple.assistant/.Service"

    private fun d(role: Boolean?, assistant: String?, voix: String?, relie: Boolean) =
        AssistantRegles.diagnostic(moi, role, assistant, voix, relie)

    @Test fun `everything says Igor and the service is bound - ready`() {
        assertEquals(DiagnosticAssistant.PRET, d(true, service, service, relie = true))
        assertEquals(DiagnosticAssistant.PRET, d(null, service, service, relie = true))
        assertEquals(DiagnosticAssistant.PRET, d(null, "", "$moi/$moi.IgorVoiceService", relie = true))
        assertTrue(DiagnosticAssistant.PRET.pret)
    }

    @Test fun `the ASSIST door alone is ready too, without the service`() {
        assertEquals(DiagnosticAssistant.PRET, d(null, porte, "", relie = false))
    }

    @Test fun `chosen but Android did not bind the service - not ready`() {
        val r = d(true, service, service, relie = false)
        assertEquals(DiagnosticAssistant.NON_RELIE, r)
        assertFalse(r.pret)
    }

    @Test fun `one setting rewritten by an automation - inconsistent`() {
        // Tasker a réécrit `assistant` vers un autre, `voice_interaction_service` est resté Igor (ou l'inverse).
        assertEquals(DiagnosticAssistant.INCOHERENT, d(null, autre, service, relie = true))
        assertEquals(DiagnosticAssistant.INCOHERENT, d(null, service, autre, relie = true))
        // Les réglages disent Igor, le rôle d'Android 10 et plus dit un autre (ou l'inverse).
        assertEquals(DiagnosticAssistant.INCOHERENT, d(false, service, service, relie = true))
        assertEquals(DiagnosticAssistant.INCOHERENT, d(true, autre, autre, relie = true))
        // La porte ASSIST d'Igor, mais le service d'un autre : le geste va à l'autre.
        assertEquals(DiagnosticAssistant.INCOHERENT, d(null, porte, autre, relie = false))
        assertFalse(DiagnosticAssistant.INCOHERENT.pret)
    }

    @Test fun `not chosen, or unreadable`() {
        assertEquals(DiagnosticAssistant.PAS_CHOISI, d(false, autre, autre, relie = false))
        assertEquals(DiagnosticAssistant.PAS_CHOISI, d(null, "", "", relie = false))
        assertEquals(DiagnosticAssistant.INCONNU, d(null, null, null, relie = false))
        // Un paquet dont le nom commence comme celui d'Igor n'est pas Igor.
        assertEquals(DiagnosticAssistant.PAS_CHOISI, d(null, "$moi.faux/.Service", "", relie = false))
    }

    @Test fun `the role alone, settings empty - the binding decides`() {
        assertEquals(DiagnosticAssistant.PRET, d(true, "", "", relie = true))
        assertEquals(DiagnosticAssistant.NON_RELIE, d(true, "", "", relie = false))
    }

    @Test fun `each state says what to do, in French`() {
        for (e in DiagnosticAssistant.entries) assertTrue(e.name, e.texte.isNotBlank())
        assertTrue(DiagnosticAssistant.INCOHERENT.texte.contains("Tasker"))
        assertTrue(DiagnosticAssistant.NON_RELIE.texte.contains("de nouveau"))
    }
}
