package work.igor.voiture.musique

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaceDuTitreTest {
    @Test fun `l'ecart d'un titre ne passe pas au suivant`() {
        val p = PlaceDuTitre(); p.nouveau(0); p.site(92_000, 1_000, true); assertEquals(93_000L, p.position(2_000))
        p.nouveau(100_000); assertEquals(500L, p.position(500))
        // Le site parle encore du titre d'avant, puis du nouveau : pris tel quel, même un petit écart.
        p.site(180_000, 1_000, false); assertEquals(1_000L, p.position(1_000))
        p.site(5_000, 2_000, true); assertEquals(5_000L, p.position(2_000))
        // Ensuite, quelques secondes de retard du site ne font pas sauter la barre.
        p.site(18_000, 20_000, true); assertEquals(23_000L, p.position(20_000))
    }

    @Test fun `une place choisie tient quand le son revient a zero`() {
        val p = PlaceDuTitre(); p.nouveau(0); p.va(60_000, 10_000, 1_000); assertEquals(60_000L, p.position(10_000))
        p.nouveau(2_000); assertEquals(60_000L, p.position(0))
        // Une autre fois, bien plus tard, elle ne vaut plus.
        p.va(60_000, 0, 3_000); p.nouveau(90_000); assertEquals(0L, p.position(0))
    }

    @Test fun `le service tient entre un stop et le morceau suivant`() = runTest {
        var fois = 0; val t = TenueMusique(backgroundScope) { fois++ }
        t.enMain(true); assertTrue(t.tenue); t.enMain(false); advanceTimeBy(5_000); assertTrue(t.tenue)
        t.enMain(true); advanceTimeBy(20_000); assertTrue(t.tenue)
        t.enMain(false); advanceTimeBy(TenueMusique.ATTENTE_MS + 1); assertFalse(t.tenue); assertEquals(3, fois)
        t.enMain(false); advanceTimeBy(20_000); assertEquals(3, fois)
    }

    @Test fun `un geste plus recent n'est pas un refus a dire`() {
        assertNull(ReponseMusique.Refus(ClientPartout.REMPLACE, 409).aDire); assertEquals("Non.", ReponseMusique.Refus("Non.", 409).aDire)
    }
}
