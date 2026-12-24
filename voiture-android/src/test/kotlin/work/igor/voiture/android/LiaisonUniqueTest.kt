package work.igor.voiture.android

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.android.bluetooth.FilsBloquants
import work.igor.voiture.android.bluetooth.PlaceUnique
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

/** Une seule connexion à l'adaptateur, et jamais un appel du Bluetooth qui fige la lecture. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiaisonUniqueTest {
    @Test fun `la seconde connexion attend que la premiere soit fermee`() = runTest {
        val place = PlaceUnique()
        val une = FausseLiaison(); val autre = FausseLiaison()
        val a = place.garde(une); val b = place.garde(autre)
        a.ouvre()
        val t = launch { b.ouvre() }
        advanceTimeBy(5_000)
        assertFalse(autre.ouverte)
        a.ferme()
        t.join()
        assertFalse(une.ouverte)
        assertTrue(autre.ouverte)
        b.ferme()
        assertFalse(place.prise)
    }

    @Test fun `si la premiere reste ouverte, la seconde y renonce sans jamais s'ouvrir`() = runTest {
        val place = PlaceUnique()
        val a = place.garde(FausseLiaison()); val autre = FausseLiaison(); val b = place.garde(autre)
        a.ouvre()
        val e = runCatching { b.ouvre() }.exceptionOrNull()
        assertTrue(e is IOException)
        b.ferme()
        assertFalse(autre.ouverte)
        assertTrue(place.prise)
        a.ferme()
        assertFalse(place.prise)
    }

    @Test fun `une ouverture ratee ou arretee rend la place`() = runTest {
        val place = PlaceUnique()
        runCatching { place.garde(FausseLiaison("absent")).ouvre() }
        assertFalse(place.prise)
        val t = launch { place.garde(LiaisonQuiAttend()).ouvre() }
        advanceTimeBy(1_000)
        assertTrue(place.prise)
        t.cancelAndJoin()
        assertFalse(place.prise)
    }

    @Test fun `un appel qui ne rend jamais la main est abandonne et ferme`() = runBlocking {
        val fils = FilsBloquants()
        val porte = CountDownLatch(1)
        val ferme = AtomicBoolean(false)
        val debut = System.nanoTime()
        val e = runCatching { fils.fais("Écriture", 200, { ferme.set(true); porte.countDown() }) { porte.await() } }.exceptionOrNull()
        assertTrue(e is IOException)
        assertTrue((System.nanoTime() - debut) / 1_000_000 < 3_000)
        assertTrue(fils.attendsLaFin(3_000))
        assertTrue(ferme.get())
    }

    @Test fun `le resultat et l'erreur d'un appel passent tels quels`() = runBlocking {
        val fils = FilsBloquants()
        assertEquals(7, fils.fais("x", 1_000, {}) { 7 })
        assertEquals("cassé", runCatching { fils.fais("x", 1_000, {}) { throw IOException("cassé") } }.exceptionOrNull()?.message)
    }
}
