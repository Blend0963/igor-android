package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce qui part du téléphone vers la montre (croquis 84, écran 11). */
class FiltreMontreTest {
    private val r = ReglagesMontre()
    private val jour = Contexte(minuteDuJour = 14 * 60)
    private val nuit = Contexte(minuteDuJour = 23 * 60 + 30)
    private val matin = Contexte(minuteDuJour = 6 * 60 + 59)
    private fun n(sorte: SorteNotif, favori: Boolean = false, app: String = "app.message") = NotifPhone(app, sorte, favori)

    @Test fun `le jour, messages, appels, agenda et Igor passent, les autres applications non`() {
        assertTrue(passe(n(SorteNotif.Message), r, jour))
        assertTrue(passe(n(SorteNotif.Appel), r, jour))
        assertTrue(passe(n(SorteNotif.Agenda), r, jour))
        assertTrue(passe(n(SorteNotif.Igor), r, jour))
        assertFalse(passe(n(SorteNotif.Autre, app = "app.jeu"), r, jour))
    }

    @Test fun `les autres applications, toutes ou seulement celles choisies`() {
        assertTrue(passe(n(SorteNotif.Autre, app = "app.jeu"), r.copy(autres = true), jour))
        assertTrue(passe(n(SorteNotif.Autre, app = "app.banque"), r.copy(applications = setOf("app.banque")), jour))
        assertFalse(passe(n(SorteNotif.Autre, app = "app.jeu"), r.copy(applications = setOf("app.banque")), jour))
    }

    @Test fun `les reglages par sorte coupent`() {
        assertFalse(passe(n(SorteNotif.Message), r.copy(messages = false), jour))
        assertFalse(passe(n(SorteNotif.Appel), r.copy(messages = false), jour))
        assertFalse(passe(n(SorteNotif.Agenda), r.copy(agenda = false), jour))
    }

    @Test fun `la nuit, seulement les appels et messages des favoris, et Igor`() {
        assertFalse(passe(n(SorteNotif.Message), r, nuit))
        assertFalse(passe(n(SorteNotif.Appel), r, nuit))
        assertFalse(passe(n(SorteNotif.Agenda), r, nuit))
        assertTrue(passe(n(SorteNotif.Appel, favori = true), r, nuit))
        assertTrue(passe(n(SorteNotif.Message, favori = true), r, nuit))
        assertTrue(passe(n(SorteNotif.Igor), r, nuit))
        // 6 h 59 : encore la nuit ; le filtre éteint : tout passe.
        assertFalse(passe(n(SorteNotif.Message), r, matin))
        assertTrue(passe(n(SorteNotif.Message), r.copy(filtreNuit = false), nuit))
    }

    @Test fun `une nuit reglee qui ne passe pas minuit`() {
        val sieste = r.copy(nuitDebut = 13 * 60, nuitFin = 15 * 60)
        assertFalse(passe(n(SorteNotif.Message), sieste, jour))
        assertTrue(passe(n(SorteNotif.Message), sieste, nuit))
    }

    @Test fun `en seance, les appels seulement`() {
        val sport = jour.copy(enSeance = true)
        assertTrue(passe(n(SorteNotif.Appel), r, sport))
        assertFalse(passe(n(SorteNotif.Message), r, sport))
        assertFalse(passe(n(SorteNotif.Igor), r, sport))
        assertTrue(passe(n(SorteNotif.Message), r.copy(filtreSport = false), sport))
    }

    @Test fun `en voiture, rien, l'autoradio s'en charge`() {
        val voiture = jour.copy(enVoiture = true)
        for (s in SorteNotif.entries) assertFalse(s.name, passe(n(s, favori = true), r, voiture))
        assertTrue(passe(n(SorteNotif.Message), r.copy(filtreVoiture = false), voiture))
    }

    @Test fun `les reponses rapides seulement si la notification en a une et si le reglage le veut`() {
        assertEquals(listOf("Oui", "Non", "Plus tard"), reponses(NotifPhone("a", SorteNotif.Message, repondable = true), r))
        assertEquals(emptyList<String>(), reponses(NotifPhone("a", SorteNotif.Message, repondable = false), r))
        assertEquals(emptyList<String>(), reponses(NotifPhone("a", SorteNotif.Message, repondable = true), r.copy(reponsesRapides = false)))
    }

    @Test fun `la musique en cours ne va jamais a la montre, quel que soit le lecteur, en lecture comme en pause`() {
        val media = "android.app.Notification\$MediaStyle"
        for (enCours in listOf(true, false)) {
            assertFalse(partirait(SignesNotif(enCours = enCours, categorie = "transport")))
            assertFalse(partirait(SignesNotif(enCours = enCours, style = media)))
            assertFalse(partirait(SignesNotif(enCours = enCours, style = "android.app.Notification\$DecoratedMediaCustomViewStyle")))
            assertFalse(partirait(SignesNotif(enCours = enCours, session = true)))
        }
    }

    @Test fun `ni les permanentes ni les resumes de groupe, mais un appel qui sonne et un message, si`() {
        assertFalse(partirait(SignesNotif(enCours = true))); assertFalse(partirait(SignesNotif(resume = true, categorie = "msg")))
        assertTrue(partirait(SignesNotif(enCours = true, categorie = "call")))
        assertTrue(partirait(SignesNotif(categorie = "msg", style = "android.app.Notification\$MessagingStyle"))); assertTrue(partirait(SignesNotif()))
    }

    @Test fun `la sorte d'une notification`() {
        assertEquals(SorteNotif.Appel, sorteDe("x", "call", propre = false))
        assertEquals(SorteNotif.Message, sorteDe("x", "msg", propre = false))
        assertEquals(SorteNotif.Message, sorteDe("com.google.android.apps.messaging", null, propre = false))
        assertEquals(SorteNotif.Agenda, sorteDe("x", "event", propre = false))
        assertEquals(SorteNotif.Agenda, sorteDe("x", "reminder", propre = false))
        assertEquals(SorteNotif.Igor, sorteDe("work.igor.telephone", "msg", propre = true))
        assertEquals(SorteNotif.Autre, sorteDe("x", null, propre = false))
    }

    @Test fun `les reglages se gardent en JSON et se relisent avec tolerance`() {
        val a = r.copy(autres = true, applications = setOf("app.banque"), nuitDebut = 23 * 60, synchroMin = 30)
        assertEquals(a, ReglagesMontre.lis(a.json()))
        assertEquals(ReglagesMontre(), ReglagesMontre.lis("pas du json"))
        assertEquals(ReglagesMontre(), ReglagesMontre.lis(null))
        // Une valeur hors bornes revient au défaut ; la synchronisation, à l'une des quatre permises.
        assertEquals(15, ReglagesMontre.lis("""{"synchroMin":7,"nuitDebut":99999}""").synchroMin)
        assertEquals(22 * 60, ReglagesMontre.lis("""{"nuitDebut":99999}""").nuitDebut)
    }
}
