package work.igor.telephone.position

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Fix
import work.igor.commun.RelayedFix
import work.igor.telephone.position.GpsRelay.Status
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.gps.DetailGps
import work.igor.voiture.gps.FournisseurFictif
import work.igor.voiture.gps.PosteGps
import work.igor.voiture.gps.RefusFictif

/**
 * Le relais GPS de l'autoradio : ce qu'il décidait quand il écrivait lui-même la position fictive, il le décide encore
 * maintenant qu'il la donne au poste GPS (plan 7, lot A4). Le fournisseur d'Android est un faux ; les heures sont
 * données : `site` (l'heure du site, celle des positions) et `ici` (l'horloge de l'appareil).
 */
class GpsRelayTest {
    private class Faux : FournisseurFictif {
        val gestes = mutableListOf<String>()
        var refusPose: RefusFictif? = null
        var aNous = true
        var dernier: Triple<PositionVoiture, DetailGps, Long>? = null
        override fun pose(): RefusFictif? { gestes += "pose"; return refusPose }
        override fun ecrit(p: PositionVoiture, detail: DetailGps, ageMs: Long): RefusFictif? {
            gestes += "ecrit ${p.source}"; dernier = Triple(p, detail, ageMs); return null
        }
        override fun retire() { gestes += "retire" }
        override fun aNous(): Boolean = aNous
    }

    private val faux = Faux()
    private val poste = PosteGps(faux)
    private val relais = RelayCore(poste)
    /** L'horloge de l'autoradio retarde d'une heure sur le site. */
    private val ecart = 3_600_000L
    private fun ici(site: Long) = site - ecart
    private fun fix(at: Long) = Fix(lat = 45.0, lon = 3.0, accuracy = 12.0, speed = 20.0, bearing = 90.0, altitude = 300.0, at = at)
    private fun recoit(at: Long, site: Long) = relais.take(RelayedFix("Téléphone d'essai", fix(at)), site, ici(site))
    private fun garde(site: Long) = relais.guard(site, ici(site))

    @Test fun `off until started, waiting once started`() {
        assertEquals(Status.Off, relais.status.value)
        recoit(100_000, 100_000)
        assertTrue(faux.gestes.isEmpty())
        relais.start(mockAppChosen = true)
        assertEquals(Status.Waiting, relais.status.value)
    }

    @Test fun `started without being the mock location application says so`() {
        relais.start(mockAppChosen = false)
        assertEquals(Status.NeedsMockApp, relais.status.value)
    }

    @Test fun `a fresh relayed position is given to Android, with its speed, bearing and age`() {
        relais.start(true)
        recoit(at = 100_000, site = 104_000)
        assertEquals(listOf("pose", "ecrit Telephone"), faux.gestes)
        assertEquals(Status.Relaying("Téléphone d'essai", 100_000), relais.status.value)
        val (p, detail, age) = faux.dernier!!
        assertEquals(45.0, p.lat, 1e-9)
        assertEquals(3.0, p.lon, 1e-9)
        assertEquals(12.0, detail.precision!!, 1e-9)
        assertEquals(20.0, detail.vitesse!!, 1e-9)
        assertEquals(90.0, detail.cap!!, 1e-9)
        assertEquals(300.0, detail.altitude!!, 1e-9)
        // Prise 4 s plus tôt sur le téléphone : Android la date ainsi.
        assertEquals(4_000, age)
    }

    @Test fun `a position older than 15 s is not taken`() {
        relais.start(true)
        recoit(at = 100_000, site = 116_000)
        assertTrue(faux.gestes.isEmpty())
        assertEquals(Status.Waiting, relais.status.value)
    }

    @Test fun `the car's own GPS keeps the hand`() {
        relais.start(true)
        relais.ownFix(mock = false, site = 100_000)
        recoit(at = 101_000, site = 102_000)
        assertTrue(faux.gestes.isEmpty())
        assertEquals(Status.CarGps, relais.status.value)
        // Dix secondes sans lui : le relais reprend.
        recoit(at = 111_000, site = 111_000)
        assertEquals(Status.Relaying("Téléphone d'essai", 111_000), relais.status.value)
    }

    @Test fun `what comes back from the relay itself is not the car's GPS`() {
        relais.start(true)
        recoit(at = 100_000, site = 100_000)
        relais.ownFix(mock = true, site = 100_500)
        recoit(at = 101_000, site = 101_000)
        assertEquals(listOf("pose", "ecrit Telephone", "ecrit Telephone"), faux.gestes)
        // Une vraie position pendant le relais (le récepteur de la voiture revient) : rendu au tour de garde.
        relais.ownFix(mock = false, site = 105_000)
        garde(110_000)
        assertEquals("retire", faux.gestes.last())
        assertEquals(Status.CarGps, relais.status.value)
    }

    @Test fun `four satellites used are a sign of the car's GPS`() {
        relais.start(true)
        relais.satellites(used = 3, site = 100_000)
        recoit(at = 100_000, site = 100_000)
        assertEquals(1, faux.gestes.count { it == "pose" })
        relais.satellites(used = 4, site = 101_000)
        garde(102_000)
        assertEquals(Status.CarGps, relais.status.value)
        assertFalse(poste.tient)
    }

    @Test fun `let go after 30 s without a relayed position`() {
        relais.start(true)
        recoit(at = 100_000, site = 100_000)
        garde(110_000)
        garde(120_000)
        garde(130_000)
        assertTrue(poste.tient)
        garde(140_000)
        assertFalse(poste.tient)
        assertEquals(listOf("pose", "ecrit Telephone", "retire"), faux.gestes)
        assertEquals(Status.Waiting, relais.status.value)
    }

    @Test fun `the car's GPS gone, the status goes back to waiting`() {
        relais.start(true)
        relais.ownFix(mock = false, site = 100_000)
        garde(105_000)
        assertEquals(Status.CarGps, relais.status.value)
        garde(115_000)
        assertEquals(Status.Waiting, relais.status.value)
    }

    @Test fun `Android refuses - not the mock location application`() {
        relais.start(true)
        faux.refusPose = RefusFictif.PasChoisie
        recoit(at = 100_000, site = 100_000)
        assertEquals(Status.NeedsMockApp, relais.status.value)
        faux.refusPose = RefusFictif.Refusee("Position fictive refusée par Android : essai")
        recoit(at = 101_000, site = 101_000)
        assertEquals(Status.Refused("Position fictive refusée par Android : essai"), relais.status.value)
        // Une fois Igor choisi, la position suivante passe.
        faux.refusPose = null
        recoit(at = 102_000, site = 102_000)
        assertEquals(Status.Relaying("Téléphone d'essai", 102_000), relais.status.value)
    }

    @Test fun `the provider taken by another application is put back at the guard`() {
        relais.start(true)
        recoit(at = 100_000, site = 100_000)
        faux.aNous = false
        garde(110_000)
        assertEquals(listOf("pose", "ecrit Telephone", "pose", "ecrit Telephone"), faux.gestes)
    }

    @Test fun `stopping gives the GPS back and forgets`() {
        relais.start(true)
        recoit(at = 100_000, site = 100_000)
        relais.stop(ici(101_000))
        assertEquals("retire", faux.gestes.last())
        assertEquals(Status.Off, relais.status.value)
        recoit(at = 102_000, site = 102_000)
        assertEquals(3, faux.gestes.size)
    }

    @Test fun `the USB GPS has priority - the relay does not write over it`() {
        relais.start(true)
        poste.usb(PositionVoiture(SourceGps.Usb, 45.2, 3.2, ici(100_000), 9), DetailGps.AUCUN, ici(100_000))
        recoit(at = 100_500, site = 100_500)
        assertEquals(listOf("pose", "ecrit Usb"), faux.gestes)
        assertEquals(Status.CarGps, relais.status.value)
        // Le GPS USB se tait plus de 5 s : la position suivante du téléphone est prise, sans reposer le fournisseur.
        recoit(at = 107_000, site = 107_000)
        assertEquals(listOf("pose", "ecrit Usb", "ecrit Telephone"), faux.gestes)
        assertEquals(Status.Relaying("Téléphone d'essai", 107_000), relais.status.value)
        // Il revient : il reprend la main, et le relais le dit au tour de garde.
        poste.usb(PositionVoiture(SourceGps.Usb, 45.2, 3.2, ici(108_000), 9), DetailGps.AUCUN, ici(108_000))
        garde(109_000)
        assertEquals(Status.CarGps, relais.status.value)
        assertEquals(SourceGps.Usb, poste.source)
    }

    @Test fun `stopping the relay leaves the USB GPS in place`() {
        relais.start(true)
        poste.usb(PositionVoiture(SourceGps.Usb, 45.2, 3.2, ici(100_000), 9), DetailGps.AUCUN, ici(100_000))
        recoit(at = 100_500, site = 100_500)
        relais.stop(ici(101_000))
        assertTrue(poste.tient)
        assertEquals(SourceGps.Usb, poste.source)
    }
}
