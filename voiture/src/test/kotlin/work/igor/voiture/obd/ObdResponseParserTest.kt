package work.igor.voiture.obd

import org.junit.Assert.*
import org.junit.Test

class ObdResponseParserTest {

    @Test
    fun `extracts data bytes from response with headers`() {
        val bytes = ObdResponseParser.extractDataBytes("7E8 04 41 0C 0F A0", 0x0C)
        assertNotNull(bytes)
        assertEquals(2, bytes!!.size)
        assertEquals(0x0F, bytes[0].toInt() and 0xFF)
        assertEquals(0xA0, bytes[1].toInt() and 0xFF)
    }

    @Test
    fun `extracts data bytes from response without headers`() {
        val bytes = ObdResponseParser.extractDataBytes("41 0C 0F A0", 0x0C)
        assertNotNull(bytes)
        assertEquals(2, bytes!!.size)
        assertEquals(0x0F, bytes[0].toInt() and 0xFF)
    }

    @Test
    fun `extracts data bytes from single-byte pid`() {
        val bytes = ObdResponseParser.extractDataBytes("7E8 03 41 0D 3C", 0x0D)
        assertNotNull(bytes)
        assertEquals(1, bytes!!.size)
        assertEquals(0x3C, bytes[0].toInt() and 0xFF)
    }

    @Test
    fun `returns null for NO DATA response`() {
        assertNull(ObdResponseParser.extractDataBytes("NO DATA", 0x0C))
    }

    @Test
    fun `returns null for ERROR response`() {
        assertNull(ObdResponseParser.extractDataBytes("ERROR", 0x0C))
    }

    @Test
    fun `returns null for empty response`() {
        assertNull(ObdResponseParser.extractDataBytes("", 0x0C))
    }

    @Test
    fun `returns null when pid not found in response`() {
        assertNull(ObdResponseParser.extractDataBytes("41 0D 3C", 0x0C))
    }

    @Test
    fun `handles leading and trailing whitespace and newlines`() {
        val bytes = ObdResponseParser.extractDataBytes("\r\n41 0D 3C\r\n", 0x0D)
        assertNotNull(bytes)
        assertEquals(0x3C, bytes!![0].toInt() and 0xFF)
    }

    @Test
    fun `returns null for whitespace-only response`() {
        assertNull(ObdResponseParser.extractDataBytes("   \r\n  ", 0x0C))
    }

    @Test
    fun `returns null for UNABLE TO CONNECT response`() {
        assertNull(ObdResponseParser.extractDataBytes("UNABLE TO CONNECT", 0x0C))
    }

    @Test
    fun `returns null for question mark response`() {
        assertNull(ObdResponseParser.extractDataBytes("?", 0x0C))
    }

    @Test
    fun `une reponse a cheval sur deux octets n'est jamais prise pour 41 xx`() {
        // « 04 11 » contient « 4 1 1 » : l'ancienne recherche dans le texte collé y voyait « 41 10 »
        assertNull(ObdResponseParser.extractDataBytes("41 0D 04 11 0D", 0x10))
        assertNull(ObdResponseParser.extractDataBytes("410D04110D", 0x10))
        assertNull(ObdResponseParser.extractDataBytes("7E8 05 41 0D 04 11 0D", 0x10))
    }

    @Test
    fun `sans espaces, la reponse est decoupee en octets depuis le debut de la ligne`() {
        val b = ObdResponseParser.extractDataBytes("410C0FA0\r\r>", 0x0C)!!
        assertEquals(listOf(0x0F, 0xA0), b.map { it.toInt() and 0xFF })
        // En-tête CAN sur 3 chiffres sans espaces : il est sauté
        assertEquals(listOf(0x0F, 0xA0), ObdResponseParser.extractDataBytes("7E804410C0FA0", 0x0C)!!.map { it.toInt() and 0xFF })
    }

    @Test
    fun `les lignes de l'adaptateur et l'echo ne genent pas`() {
        val b = ObdResponseParser.extractDataBytes("SEARCHING...\r\nBUS INIT: ...OK\r\n41 0C 1A F8\r\n\r\n>", 0x0C)!!
        assertEquals(listOf(0x1A, 0xF8), b.map { it.toInt() and 0xFF })
        // L'écho de la commande (« 010C ») puis la réponse
        assertEquals(listOf(0x1A, 0xF8), ObdResponseParser.extractDataBytes("010C\r41 0C 1A F8", 0x0C)!!.map { it.toInt() and 0xFF })
        // Plusieurs trames numérotées (« 0: », « 1: ») : le numéro n'est pas un octet
        assertEquals(listOf(0xBE, 0x3F, 0xA8, 0x13), ObdResponseParser.extractDataBytes("0: 41 00 BE 3F\r1: A8 13", 0x00)!!.map { it.toInt() and 0xFF })
    }
}
