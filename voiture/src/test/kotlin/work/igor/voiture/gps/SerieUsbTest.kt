package work.igor.voiture.gps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce qui se décide sans USB : la puce, le diviseur de la CH34x, l'ordre des débits. */
class SerieUsbTest {
    @Test fun `the CH34x divisor matches Linux`() {
        assertEquals(0xB202, SerieUsb.ch34xDivisor(9600))
        assertEquals(0x6402, SerieUsb.ch34xDivisor(4800))
        assertNull(SerieUsb.ch34xDivisor(10))
    }

    @Test fun `the chip follows the vendor`() {
        assertEquals(PuceUsb.CP210X, SerieUsb.puce(0x10C4))
        assertEquals(PuceUsb.CH34X, SerieUsb.puce(0x1A86))
        assertEquals(PuceUsb.CDC, SerieUsb.puce(0x1546))
        assertEquals(PuceUsb.CDC, SerieUsb.puce(0x067B))
        assertEquals(PuceUsb.CDC, SerieUsb.puce(0x1234))
    }

    @Test fun `a receiver is a known vendor or a serial class`() {
        assertTrue(SerieUsb.ressembleASerie(0x1546, classeAppareil = 0, classesInterfaces = emptyList()))
        assertTrue(SerieUsb.ressembleASerie(0x1234, classeAppareil = 2, classesInterfaces = emptyList()))
        assertTrue(SerieUsb.ressembleASerie(0x1234, classeAppareil = 0, classesInterfaces = listOf(8, 10)))
        // Une clé USB, un clavier : jamais.
        assertFalse(SerieUsb.ressembleASerie(0x1234, classeAppareil = 0, classesInterfaces = listOf(8)))
        assertFalse(SerieUsb.ressembleASerie(0x1234, classeAppareil = 0, classesInterfaces = listOf(3)))
    }

    @Test fun `a WCH chip that speaks standard CDC is driven as such`() {
        assertEquals(PuceUsb.CDC, SerieUsb.puce(0x1A86, listOf(2, 10)))
        assertEquals(PuceUsb.CH34X, SerieUsb.puce(0x1A86, listOf(255)))
        assertEquals(PuceUsb.CP210X, SerieUsb.puce(0x10C4, listOf(255)))
    }

    @Test fun `a serial device that never speaks leaves its place to the next one`() {
        val la = listOf("modem", "gps")
        assertEquals("modem", SerieUsb.choix(la, { it }, emptySet()))
        assertEquals("gps", SerieUsb.choix(la, { it }, setOf("modem")))
        // Tous muets : on reprend du premier.
        assertEquals("modem", SerieUsb.choix(la, { it }, setOf("modem", "gps")))
        assertNull(SerieUsb.choix(emptyList<String>(), { it }, emptySet()))
    }

    @Test fun `baud rates are tried in obd2mqtt's order`() {
        val d = DebitsGps(dernier = null)
        assertEquals(4800, d.courant)
        assertEquals(listOf(9600, 38400, 115200, 19200, 57600, 4800), List(6) { d.suivant() })
    }

    @Test fun `the last working baud rate comes first, once`() {
        val d = DebitsGps(dernier = 38400)
        assertEquals(38400, d.courant)
        assertEquals(listOf(4800, 9600, 115200, 19200, 57600, 38400), List(6) { d.suivant() })
    }

    @Test fun `a remembered rate that is not one of ours is forgotten`() {
        assertEquals(4800, DebitsGps.lit("1234567").courant)
        assertEquals(4800, DebitsGps.lit("neuf mille").courant)
        assertEquals(4800, DebitsGps.lit(null).courant)
        assertEquals(9600, DebitsGps.lit("9600").courant)
    }
}
