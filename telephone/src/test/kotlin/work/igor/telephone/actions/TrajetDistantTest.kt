package work.igor.telephone.actions

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
}
