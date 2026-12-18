package work.igor.telephone.actions

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.SuiteGeste

@OptIn(ExperimentalCoroutinesApi::class)
class TrajetDistantTest {
    private val aller = GesteTrajet.Aller(48.9, 2.3, "Maison")
    private fun erreur(o: ActionOutcome) = (o as ActionOutcome.Err).error

    @Test fun `Explorer runs - the gesture goes to its engine, a refusal comes back with its reason`() = runTest {
        val recus = mutableListOf<GesteTrajet>()
        var ouvertures = 0
        val moteur: suspend (GesteTrajet) -> SuiteGeste = { g -> recus += g; if (g is GesteTrajet.Etape) SuiteGeste.Refuse("Pas de guidage en cours.") else SuiteGeste.Fait }
        assertTrue(TrajetDistant.traite(aller, { moteur }, { ouvertures++; true }) is ActionOutcome.Ok)
        assertTrue(TrajetDistant.traite(GesteTrajet.Choisir(5, 1), { moteur }, { ouvertures++; true }) is ActionOutcome.Ok)
        assertTrue(TrajetDistant.traite(GesteTrajet.Arreter, { moteur }, { ouvertures++; true }) is ActionOutcome.Ok)
        val refus = TrajetDistant.traite(GesteTrajet.Etape(48.8, 2.2, "Relais"), { moteur }, { ouvertures++; true }) as ActionOutcome.Err
        assertEquals(ActionError.Refused, refus.error); assertEquals("Pas de guidage en cours.", refus.message)
        assertEquals(listOf(aller, GesteTrajet.Choisir(5, 1), GesteTrajet.Arreter, GesteTrajet.Etape(48.8, 2.2, "Relais")), recus)
        // Explorer tournait : il n'est jamais rouvert.
        assertEquals(0, ouvertures)
    }

    @Test fun `Explorer closed - going opens it and waits for its engine`() = runTest {
        var moteur: (suspend (GesteTrajet) -> SuiteGeste)? = null
        val recus = mutableListOf<GesteTrajet>()
        var ouvertures = 0
        val o = TrajetDistant.traite(aller, { moteur }, {
            ouvertures++
            // Explorer met trois secondes à s'ouvrir et à lancer son moteur.
            launch { delay(3_000); moteur = { g -> recus += g; SuiteGeste.Fait } }
            true
        })
        assertTrue(o is ActionOutcome.Ok)
        assertEquals(1, ouvertures); assertEquals(listOf<GesteTrajet>(aller), recus)
    }

    @Test fun `Explorer closed and cannot be opened, or never ready - a failure that says to open Igor on the phone`() = runTest {
        val pas = TrajetDistant.traite(aller, { null }, { false }) as ActionOutcome.Err
        assertEquals(ActionError.Failed, pas.error); assertEquals(TrajetDistant.SANS_EXPLORER, pas.message)
        val jamais = TrajetDistant.traite(aller, { null }, { true }) as ActionOutcome.Err
        assertEquals(ActionError.Failed, jamais.error); assertEquals(TrajetDistant.SANS_EXPLORER, jamais.message)
    }

    @Test fun `Explorer closed - a stop and a choice are refused without opening it, stopping has nothing to stop`() = runTest {
        var ouvertures = 0
        assertEquals(ActionError.Refused, erreur(TrajetDistant.traite(GesteTrajet.Etape(48.8, 2.2, "Relais"), { null }, { ouvertures++; true })))
        assertEquals(ActionError.Refused, erreur(TrajetDistant.traite(GesteTrajet.Choisir(5, 0), { null }, { ouvertures++; true })))
        assertTrue(TrajetDistant.traite(GesteTrajet.Arreter, { null }, { ouvertures++; true }) is ActionOutcome.Ok)
        assertEquals(0, ouvertures)
    }

    @Test fun `an engine that fails or never answers - a failure, never a hang`() = runTest {
        assertEquals(ActionError.Failed, erreur(TrajetDistant.traite(aller, { { throw IllegalStateException("panne") } }, { true })))
        assertEquals(ActionError.Failed, erreur(TrajetDistant.traite(aller, { { delay(60_000); SuiteGeste.Fait } }, { true })))
    }

    @Test fun `phone out of the car - going, a stop and a choice are refused, stopping still goes`() = runTest {
        val recus = mutableListOf<GesteTrajet>()
        val moteur: suspend (GesteTrajet) -> SuiteGeste = { g -> recus += g; SuiteGeste.Fait }
        var ouvertures = 0
        for (g in listOf(aller, GesteTrajet.Etape(48.8, 2.2, "Relais"), GesteTrajet.Choisir(5, 0))) {
            val o = TrajetDistant.traite(g, { moteur }, { ouvertures++; true }, enVoiture = { false }) as ActionOutcome.Err
            assertEquals(ActionError.Refused, o.error); assertEquals(TrajetDistant.HORS_VOITURE, o.message)
        }
        assertTrue(TrajetDistant.traite(GesteTrajet.Arreter, { moteur }, { true }, enVoiture = { false }) is ActionOutcome.Ok)
        assertEquals(listOf<GesteTrajet>(GesteTrajet.Arreter), recus); assertEquals(0, ouvertures)
    }

    @Test fun `six gestures a minute at most, stopping is never held back`() = runTest {
        var t = 0L
        val cadence = work.igor.commun.SmsLimit(TrajetDistant.GESTES_PAR_MINUTE, 60_000) { t }
        val moteur: suspend (GesteTrajet) -> SuiteGeste = { SuiteGeste.Fait }
        repeat(6) { assertTrue(TrajetDistant.traite(aller, { moteur }, { true }, cadence = cadence) is ActionOutcome.Ok) }
        assertEquals(ActionError.Limit, erreur(TrajetDistant.traite(aller, { moteur }, { true }, cadence = cadence)))
        assertTrue(TrajetDistant.traite(GesteTrajet.Arreter, { moteur }, { true }, cadence = cadence) is ActionOutcome.Ok)
        t = 60_001
        assertTrue(TrajetDistant.traite(aller, { moteur }, { true }, cadence = cadence) is ActionOutcome.Ok)
    }

    @Test fun `the whole gesture stays within ten seconds, opening included`() = runTest {
        var moteur: (suspend (GesteTrajet) -> SuiteGeste)? = null
        val debut = currentTime
        val o = TrajetDistant.traite(aller, { moteur }, {
            // Explorer met 7 s à s'ouvrir, puis son moteur 5 s à répondre : trop long en tout.
            launch { delay(7_000); moteur = { delay(5_000); SuiteGeste.Fait } }
            true
        })
        assertEquals(ActionError.Failed, erreur(o))
        assertTrue(currentTime - debut <= TrajetDistant.BUDGET_MS)
    }

    @Test fun `reopening the map only opens Explorer, and says so when it cannot`() = runTest {
        var ouvertures = 0
        val moteur: suspend (GesteTrajet) -> SuiteGeste = { error("le moteur n'a rien à faire") }
        assertTrue(TrajetDistant.traite(GesteTrajet.Ouvrir, { moteur }, { ouvertures++; true }) is ActionOutcome.Ok)
        assertTrue(TrajetDistant.traite(GesteTrajet.Ouvrir, { null }, { ouvertures++; true }) is ActionOutcome.Ok)
        assertEquals(2, ouvertures)
        assertEquals(ActionError.Failed, erreur(TrajetDistant.traite(GesteTrajet.Ouvrir, { null }, { false })))
        // Hors de la voiture, comme les autres gestes sauf « arrêter » : refusé.
        assertEquals(ActionError.Refused, erreur(TrajetDistant.traite(GesteTrajet.Ouvrir, { null }, { true }, enVoiture = { false })))
    }

    @Test fun `the map colour of the remote screen is kept, without opening Explorer, even out of the car or past the limit`() = runTest {
        val gardes = mutableListOf<Boolean>()
        var ouvertures = 0
        val recus = mutableListOf<GesteTrajet>()
        val moteur: suspend (GesteTrajet) -> SuiteGeste = { g -> recus += g; SuiteGeste.Fait }
        val cadence = work.igor.commun.SmsLimit(0, 60_000) { 0L }
        assertTrue(TrajetDistant.traite(GesteTrajet.Carte(true), { null }, { ouvertures++; true }, enVoiture = { false }, cadence = cadence, garde = { gardes += it }) is ActionOutcome.Ok)
        assertTrue(TrajetDistant.traite(GesteTrajet.Carte(false), { moteur }, { ouvertures++; true }, garde = { gardes += it }) is ActionOutcome.Ok)
        assertEquals(listOf(true, false), gardes)
        assertEquals(0, ouvertures); assertEquals(emptyList<GesteTrajet>(), recus)
    }
}
