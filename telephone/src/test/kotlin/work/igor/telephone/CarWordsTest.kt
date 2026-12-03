package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.telephone.actions.carQuiet
import work.igor.telephone.actions.carWords

/** L'écran Téléphone de l'autoradio : un refus du site est dit tel quel, discrètement. */
class CarWordsTest {
    @Test fun `a refusal with the site's reason is shown as it is, quietly`() {
        val away = ActionOutcome.Err(ActionError.Refused, "Le téléphone n'est pas dans la voiture.")
        assertEquals("Le téléphone n'est pas dans la voiture.", carWords(away))
        assertTrue(carQuiet(away))
        val bare = ActionOutcome.Err(ActionError.Refused)
        assertEquals("Sur le téléphone, allumez « Télécommande de l'autoradio » et la capacité demandée.", carWords(bare))
        assertFalse(carQuiet(bare))
        assertFalse(carQuiet(ActionOutcome.Err(ActionError.Timeout, "x")))
    }
}
