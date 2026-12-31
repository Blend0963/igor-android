package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.explorer.ecrans.etat.Cadence

class CadenceTest {
    @Test fun `trente images par seconde sur tous les ecrans`() {
        for (hz in listOf(60, 90, 120)) {
            var derniere = 0L; var n = 0
            for (i in 1..hz) { val t = i * 1_000_000_000L / hz; if (Cadence.passe(derniere, t)) { derniere = t; n++ } }
            assertEquals("$hz Hz", 30, n)
        }
    }
}
