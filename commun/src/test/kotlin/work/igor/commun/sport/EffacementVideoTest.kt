package work.igor.commun.sport

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** La vidéo du survol partagée est effacée 2 min après, même si l'écran qui l'a fabriquée est détruit entre-temps. */
@OptIn(ExperimentalCoroutinesApi::class)
class EffacementVideoTest {
    @get:Rule val dossier = TemporaryFolder()

    @Test fun `effacee apres le delai, pas avant`() {
        val test = TestScope(StandardTestDispatcher())
        val f = dossier.newFile("survol-1.mp4")
        EffacementVideo.plusTard(f, 120_000L, test)
        test.advanceTimeBy(119_000L); test.runCurrent()
        assertTrue(f.exists())
        test.advanceTimeBy(2_000L); test.runCurrent()
        assertFalse(f.exists())
    }

    @Test fun `l'ecran detruit n'annule pas l'effacement`() {
        val test = TestScope(StandardTestDispatcher())
        val ecran = CoroutineScope(Job()) // la portée de l'activité, annulée à sa destruction
        val f = dossier.newFile("survol-2.mp4")
        EffacementVideo.plusTard(f, 120_000L, test)
        ecran.cancel()
        test.advanceTimeBy(121_000L); test.runCurrent()
        assertFalse(f.exists())
    }

    @Test fun `la portee par defaut n'est liee a aucun ecran`() {
        assertTrue(EffacementVideo.portee.coroutineContext[Job]?.isActive == true)
    }
}
