// Igor Connect (AGPL-3.0, voir LICENSE) : les essais de la règle du lien Bluetooth avant la session.
package work.igor.connect

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LienMontreTest {
    private val aucun = 10 // BluetoothDevice.BOND_NONE
    private val enCours = 11 // BOND_BONDING
    private val lie = 12 // BOND_BONDED

    @Test
    fun `liee, la session s'ouvre tout de suite`() = runTest {
        var pauses = 0
        assertTrue(LienMontre.attendreLien({ lie }) { pauses++ })
        assertEquals(0, pauses)
    }

    @Test
    fun `sans lien, la session ne s'ouvre pas`() = runTest {
        assertFalse(LienMontre.attendreLien({ aucun }) { })
    }

    @Test
    fun `juste apres l'appairage, on attend la fin du lien en cours`() = runTest {
        val etats = ArrayDeque(listOf(enCours, enCours, enCours, lie))
        assertTrue(LienMontre.attendreLien({ etats.removeFirst() }) { })
    }

    @Test
    fun `un lien en cours qui echoue ne laisse pas ouvrir`() = runTest {
        val etats = ArrayDeque(listOf(enCours, aucun))
        assertFalse(LienMontre.attendreLien({ etats.removeFirst() }) { })
    }

    @Test
    fun `un lien qui n'en finit pas est abandonne apres le delai`() = runTest {
        var attendu = 0L
        assertFalse(LienMontre.attendreLien({ enCours }) { attendu += it })
        assertTrue(attendu >= LienMontre.ATTENTE_LIEN_MS)
        assertTrue(attendu < LienMontre.ATTENTE_LIEN_MS + 2_000)
    }
}
