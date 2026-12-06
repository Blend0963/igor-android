package work.igor.telephone.voiture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.telephone.voiture.FocusMusique.Etat
import work.igor.telephone.voiture.FocusMusique.Geste

class FocusMusiqueTest {
    /** Le gestionnaire audio simulé : ce qui lui est demandé, et le focus qu'il tient pour nous. */
    private class Porte(var accorde: Boolean = true, var casse: Boolean = false) : FocusMusique.Porte {
        val journal = mutableListOf<String>()
        var tenu: Etat = Etat.Aucun
        override fun demande(e: Etat): Boolean {
            journal += "demande $e"
            if (casse) throw IllegalStateException("panne")
            if (accorde) tenu = e
            return accorde
        }
        override fun rend() { journal += "rend"; tenu = Etat.Aucun }
    }

    @Test fun `the transitions are pure and minimal`() {
        assertEquals(emptyList<Geste>(), FocusMusique.gestes(Etat.Aucun, Etat.Aucun))
        assertEquals(emptyList<Geste>(), FocusMusique.gestes(Etat.Ecoute, Etat.Ecoute))
        assertEquals(listOf(Geste.Demande(Etat.Ecoute)), FocusMusique.gestes(Etat.Aucun, Etat.Ecoute))
        assertEquals(listOf(Geste.Demande(Etat.Parole)), FocusMusique.gestes(Etat.Aucun, Etat.Parole))
        // De la parole à l'écoute : la nouvelle demande remplace l'ancienne (même écouteur), la musique ne repart pas.
        assertEquals(listOf(Geste.Demande(Etat.Ecoute)), FocusMusique.gestes(Etat.Parole, Etat.Ecoute))
        // De l'écoute à la parole : rendre d'abord, sinon Android garde la musique en pause au lieu de la baisser.
        assertEquals(listOf(Geste.Rend, Geste.Demande(Etat.Parole)), FocusMusique.gestes(Etat.Ecoute, Etat.Parole))
        assertEquals(listOf(Geste.Rend), FocusMusique.gestes(Etat.Ecoute, Etat.Aucun))
        assertEquals(listOf(Geste.Rend), FocusMusique.gestes(Etat.Parole, Etat.Aucun))
    }

    @Test fun `listen pauses, speech ducks, the end gives the focus back`() {
        val p = Porte()
        val f = FocusMusique(p)
        f.ecoute(); assertEquals(Etat.Ecoute, p.tenu)
        f.parole(); assertEquals(Etat.Parole, p.tenu)
        f.ecoute(); assertEquals(Etat.Ecoute, p.tenu)
        f.aucun(); assertEquals(Etat.Aucun, p.tenu)
        assertEquals(listOf("demande Ecoute", "rend", "demande Parole", "demande Ecoute", "rend"), p.journal)
        assertEquals(Etat.Aucun, f.etat)
    }

    @Test fun `the same state twice asks nothing more, and releasing twice is harmless`() {
        val p = Porte()
        val f = FocusMusique(p)
        f.parole(); f.parole(); f.aucun(); f.aucun()
        assertEquals(listOf("demande Parole", "rend"), p.journal)
    }

    @Test fun `a refused request leaves nothing held`() {
        val p = Porte(accorde = false)
        val f = FocusMusique(p)
        f.ecoute()
        assertEquals(Etat.Aucun, f.etat)
        assertEquals(Etat.Aucun, p.tenu)
        assertEquals(listOf("demande Ecoute", "rend"), p.journal)
    }

    @Test fun `a failing audio manager leaves nothing held and does not throw`() {
        val p = Porte(casse = true)
        val f = FocusMusique(p)
        f.ecoute()
        assertEquals(Etat.Aucun, f.etat)
        assertEquals("rend", p.journal.last())
    }

    @Test fun `an error inside the block gives the focus back`() = runTest {
        val p = Porte()
        val f = FocusMusique(p)
        try {
            f.pendant { ecoute(); parole(); throw IllegalStateException("le site ne répond pas") }
            fail()
        } catch (_: IllegalStateException) {}
        assertEquals(Etat.Aucun, p.tenu)
        assertEquals(Etat.Aucun, f.etat)
    }

    @Test fun `a cancellation gives the focus back`() = runTest {
        val p = Porte()
        val f = FocusMusique(p)
        val bloque = CompletableDeferred<Unit>()
        val j = launch { f.pendant { ecoute(); bloque.await() } }
        testScheduler.runCurrent()
        assertEquals(Etat.Ecoute, p.tenu)
        j.cancel(CancellationException("écran fermé"))
        j.join()
        assertEquals(Etat.Aucun, p.tenu)
        assertTrue(j.isCancelled)
    }

    @Test fun `the normal end of the block gives the focus back`() = runTest {
        val p = Porte()
        val f = FocusMusique(p)
        assertEquals(42, f.pendant { parole(); 42 })
        assertEquals(Etat.Aucun, p.tenu)
    }
}
