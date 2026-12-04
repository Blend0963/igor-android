package work.igor.voiture.gps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps

/** L'arbitre (conception § 3.7) : GPS USB de moins de 5 s, sinon relais du téléphone, sinon on rend la main. */
class ArbitreGpsTest {
    private fun usb(a: Long) = PositionVoiture(SourceGps.Usb, 45.0, 3.0, a, 9)
    private fun tel(a: Long) = PositionVoiture(SourceGps.Telephone, 45.1, 3.1, a, null)

    @Test fun `nothing known gives the hand back`() {
        assertNull(ArbitreGps().choisit(1_000))
    }

    @Test fun `a fresh USB position wins over the phone`() {
        val a = ArbitreGps()
        a.relais(tel(10_000))
        a.usb(usb(9_000))
        assertEquals(SourceGps.Usb, a.choisit(10_500)!!.source)
        // 5 s : plus fraîche.
        assertEquals(SourceGps.Usb, a.choisit(13_999)!!.source)
        assertEquals(SourceGps.Telephone, a.choisit(14_000)!!.source)
    }

    @Test fun `the phone is taken without USB, for 30 s`() {
        val a = ArbitreGps()
        a.relais(tel(10_000))
        assertEquals(tel(10_000), a.choisit(10_000))
        assertEquals(tel(10_000), a.choisit(40_000))
        assertNull(a.choisit(40_001))
    }

    @Test fun `no going back - a phone position older than the last USB one is not taken again`() {
        val a = ArbitreGps()
        a.relais(tel(10_000))
        a.usb(usb(12_000))
        // Le GPS USB se tait : la position du téléphone, plus ancienne que la sienne, ferait reculer la voiture.
        assertNull(a.choisit(17_500))
        // Une nouvelle position du téléphone : elle est prise.
        a.relais(tel(18_000))
        assertEquals(SourceGps.Telephone, a.choisit(18_000)!!.source)
        // Le GPS USB revient : il reprend la main, et la garde.
        a.usb(usb(19_000))
        assertEquals(SourceGps.Usb, a.choisit(19_000)!!.source)
    }

    @Test fun `once the hand is given back, an old position does not come back`() {
        val a = ArbitreGps()
        a.usb(usb(10_000))
        assertNull(a.choisit(15_000))
        assertNull(a.choisit(15_001))
        assertNull(a.choisit(1_000_000))
    }

    @Test fun `the source is the one of the entry, whatever the caller wrote`() {
        val a = ArbitreGps()
        a.usb(tel(10_000))
        assertEquals(SourceGps.Usb, a.choisit(10_000)!!.source)
        val b = ArbitreGps()
        b.relais(usb(10_000))
        assertEquals(SourceGps.Telephone, b.choisit(10_000)!!.source)
    }

    @Test fun `a forgotten source is no longer chosen`() {
        val a = ArbitreGps()
        a.usb(usb(10_000))
        a.relais(tel(10_500))
        a.oublieUsb()
        assertEquals(SourceGps.Telephone, a.choisit(11_000)!!.source)
        a.oublieRelais()
        assertNull(a.choisit(11_000))
    }

    @Test fun `a position from the future is not fresh - the clock moved`() {
        val a = ArbitreGps()
        a.usb(usb(3_600_000))
        a.relais(tel(20_000))
        // L'horloge de l'autoradio a reculé d'une heure : la position USB « future » ne bloque pas le relais.
        assertEquals(SourceGps.Telephone, a.choisit(21_000)!!.source)
        // Une petite avance (moins de 5 s) est pardonnée.
        a.usb(usb(23_000))
        assertEquals(SourceGps.Usb, a.choisit(21_000)!!.source)
    }

    @Test fun `the details follow the chosen position`() {
        val a = ArbitreGps()
        a.usb(usb(10_000), DetailGps(precision = 4.5, vitesse = 13.9, cap = 90.0, altitude = 48.5))
        assertEquals(13.9, a.choix(10_000)!!.detail.vitesse!!, 1e-9)
        a.relais(tel(20_000))
        assertEquals(DetailGps.AUCUN, a.choix(20_000)!!.detail)
    }
}
