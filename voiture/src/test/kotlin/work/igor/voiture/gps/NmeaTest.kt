package work.igor.voiture.gps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Les phrases NMEA du récepteur GPS : l'essai d'obd2mqtt (`NmeaTest`), porté tel quel. */
class NmeaTest {
    private fun avecSomme(corps: String): String {
        var somme = 0
        for (c in corps) somme = somme xor c.code
        return "$" + corps + "*" + "%02X".format(somme)
    }

    @Test fun `a sentence with a wrong checksum is dropped`() {
        assertNotNull(Nmea.fields("\$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A"))
        assertNull(Nmea.fields("\$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6B"))
        assertNull(Nmea.fields("garbage"))
    }

    @Test fun `coordinates are read in degrees`() {
        assertEquals(48.1173, Nmea.coordinate("4807.038", "N")!!, 1e-4)
        assertEquals(-11.516667, Nmea.coordinate("01131.000", "W")!!, 1e-5)
        assertNull(Nmea.coordinate("", "N"))
        assertNull(Nmea.coordinate("4807.038", "X"))
    }

    @Test fun `a fix comes from GGA and RMC`() {
        val acc = NmeaAccumulator()
        assertNull(acc.feed(avecSomme("GNGGA,092750.000,4851.000,N,00221.000,E,1,9,0.9,48.5,M,47.0,M,,")))
        val point = acc.feed(avecSomme("GNRMC,092750.000,A,4851.000,N,00221.000,E,27.0,90.5,061126,,,A"))!!
        assertEquals(48.85, point.latitude, 1e-6)
        assertEquals(2.35, point.longitude, 1e-6)
        assertEquals(13.89, point.vitesse!!, 0.01)
        assertEquals(90.5, point.cap!!, 1e-6)
        assertEquals(48.5, point.altitude!!, 1e-6)
        assertEquals(9, point.satellites)
        assertEquals(4.5, point.precision, 0.01)
        assertEquals(1793957270000L, point.heure)  // le 6 novembre 2026 à 09:27:50 UTC
        assertEquals(2, acc.sentences)
    }

    @Test fun `no fix while the receiver searches`() {
        val acc = NmeaAccumulator()
        assertNull(acc.feed(avecSomme("GPRMC,092750.000,V,,,,,,,061126,,,N")))
        assertEquals(1, acc.sentences)
    }

    @Test fun `satellites in view are counted while searching`() {
        val acc = NmeaAccumulator()
        assertNull(acc.inView)
        acc.feed(avecSomme("GPGSV,2,1,07,02,45,120,30,05,30,060,25,13,10,300,,15,70,200,35"))
        acc.feed(avecSomme("GPGSV,2,2,07,18,12,040,,24,55,250,28,29,20,330,"))
        acc.feed(avecSomme("GLGSV,1,1,03,65,40,100,22,66,15,180,,72,60,270,30"))
        acc.feed(avecSomme("GNGGA,092750.000,,,,,0,00,99.9,,M,,M,,"))
        assertEquals(10, acc.inView)
        assertEquals(0, acc.used)
        assertNull(acc.feed(avecSomme("GNRMC,092750.000,V,,,,,,,061126,,,N")))
    }

    @Test fun `standing still has no bearing`() {
        val point = NmeaAccumulator().feed(avecSomme("GPRMC,092750,A,4851.000,N,00221.000,E,0.3,211.0,061126,,"))!!
        assertNull(point.cap)
    }

    @Test fun `the precision stays within bounds, and has a value without HDOP`() {
        val sans = NmeaAccumulator().feed(avecSomme("GPRMC,092750,A,4851.000,N,00221.000,E,0.3,211.0,061126,,"))!!
        assertEquals(10.0, sans.precision, 1e-9)
        assertEquals(200.0, sans.copy(hdop = 99.9).precision, 1e-9)
        assertEquals(2.0, sans.copy(hdop = 0.1).precision, 1e-9)
    }

    @Test fun `lines are put back together across packets`() {
        val lignes = mutableListOf<String>()
        val coupe = LineSplitter { lignes.add(it) }
        val a = "\$GPGGA,1*00\r\n\$GPR".toByteArray()
        val b = "MC,2*00\r\n".toByteArray()
        coupe.feed(a, a.size)
        coupe.feed(b, b.size)
        assertEquals(listOf("\$GPGGA,1*00", "\$GPRMC,2*00"), lignes)
    }

    @Test fun `noise without an end of line is dropped`() {
        val lignes = mutableListOf<String>()
        val coupe = LineSplitter { lignes.add(it) }
        val bruit = ByteArray(450) { 'x'.code.toByte() }
        coupe.feed(bruit, bruit.size)
        val fin = "\n\$GPGGA,1*00\n".toByteArray()
        coupe.feed(fin, fin.size)
        assertEquals("\$GPGGA,1*00", lignes.last())
        assertEquals(true, lignes.all { it.length <= 200 })
    }

    @Test fun `la table des satellites est bornee`() {
        // Un préfixe qui n'est pas fait de deux majuscules n'entre pas
        val bruit = NmeaAccumulator()
        for (p in listOf("gp", "G1", "GPX", "P", "")) bruit.feed(avecSomme("${p}GSV,1,1,05"))
        assertNull(bruit.inView)
        // Huit constellations au plus : un récepteur déréglé (ou faux) ne remplit pas la mémoire
        val acc = NmeaAccumulator()
        for (a in 'A'..'Z') acc.feed(avecSomme("${a}ZGSV,1,1,01"))
        assertEquals(8, acc.inView)
        // Une constellation déjà connue est toujours mise à jour
        acc.feed(avecSomme("AZGSV,1,1,04"))
        assertEquals(11, acc.inView)
    }
}
