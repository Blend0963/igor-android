package work.igor.voiture.trajet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Mesure
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.Trajet
import work.igor.voiture.obd.FausseHorloge
import work.igor.voiture.obd.FausseMemoire

/** Le trajet de l'autoradio, comparé à ce que la voiture a vraiment roulé (retour du 2 janvier 2027). */
class SuiviTrajetGpsTest {
    private val horloge = FausseHorloge()
    private val memoire = FausseMemoire()
    private var allume = 0L
    private val suivi = SuiviTrajet(memoire, horloge) { allume }
    private val fermes = mutableListOf<Trajet>()
    private var lat = 45.0
    private var t = 1_000_000L

    /** [s] secondes à [kmh] : le GPS, l'adaptateur, ou les deux. */
    private fun roule(s: Int, kmh: Double, obd: Boolean = true, gps: Boolean = true, regime: Double = 1800.0, source: SourceGps = SourceGps.Usb) {
        repeat(s) {
            t += 1000; allume += 1000; horloge.a = t
            lat += kmh / 3600 / 111.19493
            if (gps) suivi.position(PositionVoiture(source, lat, 4.0, t, 9, kmh / 3.6))
            if (obd) for ((p, v) in listOf(0x0C to regime, 0x0D to kmh, 0x10 to 20.0)) suivi.recoit(Mesure(p, v, t))?.let { fermes += it }
            if (it % 10 == 0) suivi.tic()?.let { f -> fermes += f }
        }
    }

    @Test fun `une coupure de l adaptateur ne perd ni les kilometres ni la moyenne`() {
        roule(600, 90.0)
        val moyenne = suivi.enCours!!.litresPer100Km!!
        roule(120, 90.0, obd = false)
        // Pendant la coupure, le compteur avance encore.
        assertEquals(18.0, suivi.enCours!!.distanceKm, 0.1)
        roule(600, 90.0)
        val e = suivi.enCours!!
        assertEquals(33.0, e.distanceKm, 0.1); assertEquals(1320.0, e.drivingSeconds, 5.0); assertEquals(moyenne, e.litresPer100Km!!, moyenne * 0.02)
    }
    @Test fun `dix minutes sans adaptateur en roulant ne coupent pas le trajet`() {
        roule(300, 90.0); roule(600, 90.0, obd = false); roule(300, 90.0)
        assertEquals(emptyList<Trajet>(), fermes); assertEquals(30.0, suivi.enCours!!.distanceKm, 0.15)
    }
    @Test fun `l adaptateur ne revient pas et la voiture s arrete`() {
        roule(300, 90.0); roule(300, 90.0, obd = false); roule(300, 0.0, obd = false)
        assertEquals(15.0, fermes.single().distanceKm, 0.1); assertEquals(600_000.0, (fermes[0].endMs - fermes[0].startMs).toDouble(), 2_000.0)
    }
    @Test fun `ce qui a roule avant l adaptateur compte`() {
        roule(120, 60.0, obd = false); roule(300, 60.0)
        val e = suivi.enCours!!
        assertEquals(7.0, e.distanceKm, 0.05); assertEquals(420_000.0, (e.endMs - e.startMs).toDouble(), 2_000.0)
    }
    @Test fun `un trajet fini ne deborde pas sur le suivant`() {
        roule(300, 60.0); roule(200, 0.0, regime = 0.0); assertEquals(5.0, fermes.single().distanceKm, 0.05)
        roule(3600, 0.0, obd = false); roule(60, 60.0)
        assertEquals(1.0, suivi.enCours!!.distanceKm, 0.05)
    }
    @Test fun `le telephone emporte a pied ne compte pas`() {
        roule(300, 60.0); roule(300, 40.0, obd = false, source = SourceGps.Telephone)
        assertEquals(5.0, fermes.single().distanceKm, 0.05)
    }
    @Test fun `sans GPS un trou court se comble par la vitesse et un long se tait`() {
        roule(300, 60.0, gps = false); roule(30, 60.0, obd = false, gps = false); roule(300, 60.0, gps = false)
        assertEquals(10.5, suivi.enCours!!.distanceKm, 0.05)
        roule(120, 60.0, obd = false, gps = false); roule(60, 60.0, gps = false)
        assertEquals(11.5, suivi.enCours!!.distanceKm, 0.05)
    }
    @Test fun `le GPS qui tremble a l arret n ajoute rien`() {
        roule(300, 60.0)
        repeat(100) { i -> t += 1000; allume += 1000; horloge.a = t; suivi.position(PositionVoiture(SourceGps.Usb, lat + (i % 2) * 0.00003, 4.0, t, 9, 0.3)) }
        roule(5, 0.0)
        assertEquals(5.0, suivi.enCours!!.distanceKm, 0.05)
    }
    @Test fun `l heure corrigee en route ne coupe pas le trajet`() {
        roule(300, 60.0)
        val id = suivi.enCours!!.id
        t += 86_400_000L
        roule(300, 60.0)
        val e = suivi.enCours!!
        assertEquals(emptyList<Trajet>(), fermes); assertEquals(id, e.id)
        assertEquals(10.0, e.distanceKm, 0.1); assertEquals(600_000.0, (e.endMs - e.startMs).toDouble(), 3_000.0)
        assertEquals(id, GardeTrajet.decode(GardeTrajet.encode(e))!!.id)
    }
    @Test fun `oublier ne garde aucun kilometre du GPS`() {
        roule(120, 60.0, obd = false); suivi.oublie(); roule(30, 60.0)
        assertEquals(0.5, suivi.enCours!!.distanceKm, 0.05)
    }
}
