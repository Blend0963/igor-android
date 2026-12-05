package work.igor.voiture.android.gps

import android.app.PendingIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Les appels d'API gardés par version, essayés sur les deux niveaux : un autoradio qui affiche « Android 13 » tourne
 * souvent sur Android 10 ou 11 (API 29 ou 30), où les appels des API 31 et 33 n'existent pas.
 */
class GardesGpsTest {
    @Test fun `the USB permission intent is mutable from Android 12 only`() {
        assertEquals(0, GardesGps.drapeauxAcces(29))
        assertEquals(0, GardesGps.drapeauxAcces(30))
        assertEquals(PendingIntent.FLAG_MUTABLE, GardesGps.drapeauxAcces(31))
        assertEquals(PendingIntent.FLAG_MUTABLE, GardesGps.drapeauxAcces(33))
    }

    @Test fun `the receiver says exported from Android 13 only`() {
        assertFalse(GardesGps.ecouteDeclaree(30))
        assertFalse(GardesGps.ecouteDeclaree(32))
        assertTrue(GardesGps.ecouteDeclaree(33))
    }

    @Test fun `the permission action is Igor's own`() {
        assertTrue(GpsUsb.ACTION_ACCES.startsWith("work.igor."))
    }

    @Test fun `la reponse a la demande d'acces n'est crue que si elle vise ce paquet`() {
        assertTrue(GardesGps.accesPourNous("paquet.essai", "paquet.essai"))
        assertFalse(GardesGps.accesPourNous(null, "paquet.essai"))
        assertFalse(GardesGps.accesPourNous("autre.paquet", "paquet.essai"))
    }
}
