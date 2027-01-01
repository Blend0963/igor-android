package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.explorer.ecrans.etat.Allure
import work.igor.explorer.ecrans.etat.Cadence

class CadenceTest {
    @Test fun `trente images par seconde sur tous les ecrans`() {
        for (hz in listOf(60, 90, 120)) {
            var derniere = 0L; var n = 0
            for (i in 1..hz) { val t = i * 1_000_000_000L / hz; if (Cadence.passe(derniere, t)) { derniere = t; n++ } }
            assertEquals("$hz Hz", 30, n)
        }
    }

    @Test fun `vingt quand la batterie baisse`() {
        for (hz in listOf(60, 120)) {
            var derniere = 0L; var n = 0
            for (i in 1..hz) { val t = i * 1_000_000_000L / hz; if (Cadence.passe(derniere, t, Allure.SOBRE.images)) { derniere = t; n++ } }
            assertEquals("$hz Hz", 20, n)
        }
    }

    @Test fun `la carte ne se retient que sur l'ecran deporte`() {
        assertEquals(Allure.PLEINE, Allure.de(deporte = false, sobre = true))
        assertEquals(Allure.TRAJET, Allure.de(deporte = true, sobre = false))
        assertEquals(Allure.SOBRE, Allure.de(deporte = true, sobre = true))
    }
}
