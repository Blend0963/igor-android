// Igor Connect (AGPL-3.0, voir LICENSE) : le secours de la synchronisation (croquis 145, tâche 7).
package work.igor.connect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecoursSynchroTest {
    private val min = 60_000L
    private val t = 1_000_000_000L

    @Test fun `rien si la synchro a 10 min avec synchroMin 15`() = assertFalse(SecoursSynchro.doitSynchroniser(t, t - 10 * min, 15))
    @Test fun `rien juste sous synchroMin plus 5`() = assertFalse(SecoursSynchro.doitSynchroniser(t, t - 20 * min, 15))
    @Test fun `une demande au dela de synchroMin plus 5`() = assertTrue(SecoursSynchro.doitSynchroniser(t, t - 21 * min, 15))
    @Test fun `une demande si jamais synchronisee`() = assertTrue(SecoursSynchro.doitSynchroniser(t, null, 15))
    @Test fun `une heure de synchro dans le futur ne bloque pas`() = assertTrue(SecoursSynchro.doitSynchroniser(t, t + 120 * min, 15))
}
