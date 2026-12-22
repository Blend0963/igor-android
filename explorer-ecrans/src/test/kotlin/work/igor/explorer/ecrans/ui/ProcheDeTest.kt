package work.igor.explorer.ecrans.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La lueur de la manœuvre à 50 m (comme sur l'autoradio), lue dans la distance affichée. */
class ProcheDeTest {
    @Test fun `a 50 m ou moins, pas avant, jamais en kilometres`() {
        assertTrue(procheDe("50 m")); assertTrue(procheDe("20 m")); assertTrue(procheDe(" 0 m "))
        assertFalse(procheDe("60 m")); assertFalse(procheDe("1,4 km")); assertFalse(procheDe("50 km")); assertFalse(procheDe("")); assertFalse(procheDe("bientôt"))
    }
}
