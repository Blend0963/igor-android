package work.igor.commun

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class HautParleurTest {
    @Test fun `le periphérique de communication des Android 12, le drapeau avant`() {
        assertEquals(HautParleur.Methode.DrapeauHautParleur, HautParleur.methode(26))
        assertEquals(HautParleur.Methode.DrapeauHautParleur, HautParleur.methode(30))
        assertEquals(HautParleur.Methode.PeripheriqueDeCommunication, HautParleur.methode(31))
        assertEquals(HautParleur.Methode.PeripheriqueDeCommunication, HautParleur.methode(34))
    }

    @Test fun `quatre essais à 300 ms, 1 s, 2 s et 4 s, puis rien`() {
        val attentes = generateSequence(0) { it + 1 }.map { HautParleur.attenteAvant(it, true) }.takeWhile { it != null }.toList()
        assertEquals(4, attentes.size)
        assertEquals(listOf(300L, 1_000L, 2_000L, 4_000L), attentes.runningFold(0L) { t, a -> t + a!! }.drop(1))
        assertNull(HautParleur.attenteAvant(4, true))
    }

    @Test fun `plus d'essai quand l'appel est terminé`() {
        assertNull(HautParleur.attenteAvant(0, false))
        assertNull(HautParleur.attenteAvant(2, false))
    }
}
