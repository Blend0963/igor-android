package work.igor.voiture.ecrans.demarrage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglesSonDemarrageTest {
    @Test fun `coupe par defaut - rien ne joue`() {
        assertFalse(ReglesSonDemarrage.doitJouer(sonAllume = false, musiqueEnCours = false))
    }

    @Test fun `allume et rien ne joue - le son part`() {
        assertTrue(ReglesSonDemarrage.doitJouer(sonAllume = true, musiqueEnCours = false))
    }

    @Test fun `allume mais la musique joue - jamais par-dessus`() {
        assertFalse(ReglesSonDemarrage.doitJouer(sonAllume = true, musiqueEnCours = true))
    }
}
