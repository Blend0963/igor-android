package work.igor.commun.coeur

import org.junit.Assert.assertEquals
import org.junit.Test

/** Les rouleaux du réveil : l'indice d'une longue liste vers la valeur, qui boucle, et l'heure « HH:MM ». */
class RouleauTest {
    @Test fun indiceVersValeurBoucle() {
        assertEquals(0, Rouleau.valeur(0, 24))
        assertEquals(23, Rouleau.valeur(23, 24))
        assertEquals(0, Rouleau.valeur(24, 24))
        assertEquals(5, Rouleau.valeur(24 * 1000 + 5, 24))
        assertEquals(59, Rouleau.valeur(-1, 60))
        assertEquals(0, Rouleau.valeur(0, 0))
    }

    @Test fun departAuMilieuSurLaValeur() {
        for (n in listOf(24, 60)) for (v in 0 until n) {
            val i = Rouleau.depart(v, n)
            assertEquals(v, Rouleau.valeur(i, n))
            // Loin des deux bords : on peut tourner longtemps dans les deux sens.
            assert(i > Rouleau.TOTAL / 2 - n && i <= Rouleau.TOTAL / 2 + n) { "indice $i" }
        }
    }

    @Test fun departValeurHorsBornesRamenee() {
        assertEquals(1, Rouleau.valeur(Rouleau.depart(25, 24), 24))
        assertEquals(59, Rouleau.valeur(Rouleau.depart(-1, 60), 60))
    }

    @Test fun hhmm() {
        assertEquals("07:05", Rouleau.hhmm(7, 5))
        assertEquals("00:00", Rouleau.hhmm(0, 0))
        assertEquals("23:59", Rouleau.hhmm(23, 59))
        assertEquals("01:00", Rouleau.hhmm(25, 60))
    }

    @Test fun litHeureEtMinutes() {
        assertEquals(7 to 30, Rouleau.lit("07:30"))
        assertEquals(6 to 45, Rouleau.lit("06:45:00"))
        assertEquals(7 to 0, Rouleau.lit("n'importe quoi"))
    }

    @Test fun deuxChiffres() {
        assertEquals("07", Rouleau.deux(7))
        assertEquals("23", Rouleau.deux(23))
    }
}
