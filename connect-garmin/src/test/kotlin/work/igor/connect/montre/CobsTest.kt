// Igor Connect (AGPL-3.0, voir LICENSE) : les cas de CobsCoDecTest de Gadgetbridge (commit 87c7c32), en Kotlin.
// Les trames « météo » de l'essai d'origine ne sont pas reprises (elles portent un jeton et un numéro d'appareil
// réels) : la trame tronquée est rejouée avec des trames inventées. Le fuzzing est réduit (essai plus court).
package work.igor.connect.montre

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.CobsCoDec
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.ICommunicator
import nodomain.freeyourgadget.gadgetbridge.util.GB
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Random

class CobsTest {
    private val cobs = CobsCoDec()
    private fun hex(s: String) = GB.hexStringToByteArray(s)

    private val trameInstinct = "2C00A0139600310F684C1BCA840508020B496E7374696E637420325308496E7374696E6374023253000004B8"

    @Test
    fun `decode une trame en trois morceaux`() {
        cobs.receivedBytes(hex("00022C04A0139623310F684C1BCA840508020B"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("496E7374696E637420325308496E7374696E63"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("74023253010304B800"))
        assertArrayEquals(hex(trameInstinct), cobs.retrieveMessage())
    }

    @Test
    fun `decode une trame en un seul morceau`() {
        cobs.receivedBytes(hex("00022b058813a013029623ffffffffffffa71fffff046c61726a07756e6b6e6f776e0758512d4343373201f9cf00"))
        assertArrayEquals(
            hex("2b008813a0130096" + "00ffffffffffffa71fffff046c61726a07756e6b6e6f776e0758512d4343373201f9cf"),
            cobs.retrieveMessage(),
        )
    }

    @Test
    fun `encode comme Gadgetbridge`() {
        assertArrayEquals(
            hex("002d022b058813a013029623ffffffffffffa71fffff046c61726a07756e6b6e6f776e0758512d4343373201f9cf0100"),
            CobsCoDec.encode(hex("022b058813a013029623ffffffffffffa71fffff046c61726a07756e6b6e6f776e0758512d4343373201f9cf00")),
        )
        assertArrayEquals(
            hex("00022C04A0139623310F684C1BCA840508020B496E7374696E637420325308496E7374696E6374023253010304B800"),
            CobsCoDec.encode(hex(trameInstinct)),
        )
    }

    @Test
    fun `un zero seul au debut`() {
        cobs.receivedBytes(hex("00"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("022C04A0139623310F684C1BCA840508020B"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("496E7374696E637420325308496E7374696E63"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("74023253010304B800"))
        assertArrayEquals(hex(trameInstinct), cobs.retrieveMessage())
    }

    @Test
    fun `un zero seul a la fin`() {
        cobs.receivedBytes(hex("00022C04A0139623310F684C1BCA840508020B"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("496E7374696E637420325308496E7374696E63"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("74023253010304B8"))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(hex("00"))
        assertArrayEquals(hex(trameInstinct), cobs.retrieveMessage())
    }

    @Test
    fun `aller et retour sur les cas de cobs-java`() {
        val suite = ByteArray(255) { it.toByte() } // 0, 1, …, 254
        val cas = listOf(
            byteArrayOf(0, 0, 0, 0),
            byteArrayOf(0, '1'.code.toByte(), '2'.code.toByte(), '3'.code.toByte(), '4'.code.toByte(), '5'.code.toByte()),
            byteArrayOf(0, 1, 2, 3, 4, 5, 0),
            byteArrayOf(1, 2, 3, 4, 5, 0, 6, 7, 8, 9),
            byteArrayOf(0, 1, 2, 3, 4, 5, 0, 6, 7, 8, 9, 0),
            ByteArray(256) { it.toByte() } + byteArrayOf(0), // 0 … 255 puis 0
            ByteArray(255) { (it + 1).toByte() } + byteArrayOf(0), // 1 … 255 puis 0
            ByteArray(255) { (it + 1).toByte() }, // 1 … 255
            ByteArray(9) { (it + 1).toByte() } + byteArrayOf(0) + suite.copyOfRange(10, 255) + ByteArray(255) { (it + 1).toByte() },
            hex("49535a73394d73483159456f515352443069546e466c4b32394d3479336f396a6936543263544954794e576b456f4e36576970473444" +
                "4a6b4c6439657a6256386b30676f4e544e587954326e596e617567334f546449376c535471506e724e4444326664774d7a314272565359" +
                "6c4838794b524b50327a5a3438704961545457384b483571744a6c726948704552364b7a466c54315776337a373954524942467442784c" +
                "3062486f6c386b786a48377750726f5277766546757a596876533731726e6972344e644f70475a6c6a4c65753371554545396a4f556974" +
                "703655774b426b34575970754e4f484b6349364f425468334c753532324b66abababab000B"),
            byteArrayOf(1, 0, 0),
            byteArrayOf(1),
        )
        for (c in cas) {
            cobs.receivedBytes(CobsCoDec.encode(c))
            assertArrayEquals(c, cobs.retrieveMessage())
        }
    }

    @Test
    fun `une trame tronquee ne bloque pas le decodeur`() {
        val longue = CobsCoDec.encode(ByteArray(300) { (it % 251 + 1).toByte() })
        val courte = CobsCoDec.encode(hex("11008813B41300370300000000000037E4"))
        // Le début d'une trame, puis sa fin sans le morceau du milieu (perdu sur la liaison).
        cobs.receivedBytes(longue.copyOfRange(0, 120))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(longue.copyOfRange(240, longue.size))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(courte)
        assertArrayEquals(hex("11008813B41300370300000000000037E4"), cobs.retrieveMessage())
    }

    @Test
    fun `un debordement remet le decodeur a zero`() {
        cobs.receivedBytes(ByteArray(10_000) { 0x55 })
        cobs.receivedBytes(byteArrayOf(0x55))
        assertNull(cobs.retrieveMessage())
        cobs.receivedBytes(CobsCoDec.encode(hex("11008813B41300370300000000000037E4")))
        assertArrayEquals(hex("11008813B41300370300000000000037E4"), cobs.retrieveMessage())
    }

    @Test
    fun `aller et retour au hasard par morceaux`() {
        val hasard = Random(192837465L)
        repeat(2_000) {
            val charge = ByteArray(4 + hasard.nextInt(10_000 / 2 - 6)).also { hasard.nextBytes(it) }
            parMorceaux(charge, 23)
            parMorceaux(charge, 517)
            parMorceaux(charge, 23 + hasard.nextInt(517 - 23))
        }
        for (taille in 1..517) parMorceaux(ByteArray(taille).also { hasard.nextBytes(it) }, 517)
        for (taille in intArrayOf(1, 2, 3, 0xFE, 0xFF, 0x100)) {
            val octets = ByteArray(taille).also { hasard.nextBytes(it) }
            for (x in Byte.MIN_VALUE..Byte.MAX_VALUE) {
                octets[taille - 1] = x.toByte()
                parMorceaux(octets, 23 + hasard.nextInt(517 - 23))
            }
            for (tous in Byte.MIN_VALUE..Byte.MAX_VALUE) {
                octets.fill(tous.toByte())
                parMorceaux(octets, 517)
            }
        }
    }

    private fun parMorceaux(charge: ByteArray, mtu: Int) {
        val morceau = ICommunicator.calcMaxWriteChunk(mtu)
        val code = CobsCoDec.encode(charge)
        var debut = 0
        while (debut < code.size) {
            val fin = minOf(code.size, debut + morceau)
            cobs.receivedBytes(code.copyOfRange(debut, fin))
            debut = fin
        }
        assertArrayEquals(charge, cobs.retrieveMessage())
    }
}
