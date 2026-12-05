package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

/** Le verrou devient un choix (6 décembre) : avec un verrou, il est redemandé ; sans, une confirmation à l'écran suffit. */
class GardeTest {
    @Test fun `avec un verrou, il est redemande, meme apres une confirmation`() {
        assertEquals(Garde.Code, LockRules.garde(LockMode.Code, dejaConfirme = false))
        assertEquals(Garde.Code, LockRules.garde(LockMode.Code, dejaConfirme = true))
        assertEquals(Garde.Empreinte, LockRules.garde(LockMode.Biometric, dejaConfirme = true))
    }

    @Test fun `sans verrou, une confirmation a l'ecran, une seule`() {
        assertEquals(Garde.Confirmation, LockRules.garde(LockMode.None, dejaConfirme = false))
        assertEquals(Garde.Passe, LockRules.garde(LockMode.None, dejaConfirme = true))
    }
}
