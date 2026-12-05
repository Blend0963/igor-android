package work.igor.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les contrats entre les lots de la voiture (Contrats.kt) : ce qui s'y calcule, et l'état de départ. */
class ContratsTest {
    private val trajet = Trajet(
        id = 1_765_000_000_000, active = false, startMs = 1_765_000_000_000, endMs = 1_765_000_000_000 + 3_600_000,
        distanceKm = 60.0, drivingSeconds = 2_700.0, idleSeconds = 300.0, maxSpeedKmh = 112.0, maxRpm = 3_100.0, maxCoolantC = 91.0,
        fuelLitres = 3.6, harshAccelerations = 1, harshBrakings = 1, overRevs = 0, coldOverRevs = 0, crankVoltage = 10.4,
        zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null,
    )

    @Test fun `a trip keeps the sums of obd2mqtt's Trip`() {
        assertEquals(3_600.0, trajet.durationSeconds, 1e-9)
        assertEquals(3_000.0, trajet.engineSeconds, 1e-9)
        // Sur le temps passé à rouler : 60 km en 45 min.
        assertEquals(80.0, trajet.averageSpeedKmh, 1e-9)
        assertEquals(6.0, trajet.litresPer100Km!!, 1e-9)
        assertEquals(10.0, trajet.idlePercent, 1e-9)
        // (1 × 6 + 1 × 8) / 6 dizaines de kilomètres = 2,33 points perdus ; le ralenti sous 20 % ne coûte rien.
        assertEquals(97, trajet.ecoScore)
        assertEquals(false, trajet.paused)
    }

    @Test fun `a trip too short has no consumption, one without driving no average`() {
        val court = trajet.copy(distanceKm = 0.4, drivingSeconds = 0.0, idleSeconds = 0.0)
        assertNull(court.litresPer100Km)
        assertEquals(0.0, court.averageSpeedKmh, 0.0)
        assertEquals(0.0, court.idlePercent, 0.0)
        // Un freinage brusque sur un petit trajet ne l'enfonce pas : compté comme sur 10 km.
        assertEquals(86, court.ecoScore)
    }

    @Test fun `the starting state, stopped, nothing read, nothing waiting`() {
        val e = EtatVoiture.ARRET
        assertEquals(EtatLiaison.Arret, e.liaison)
        assertNull(e.effacement)
        assertTrue(e.mesures.isEmpty())
        assertNull(e.defauts); assertNull(e.trajet); assertNull(e.dernierTrajet); assertNull(e.position); assertNull(e.message)
        assertEquals(EtatFile(enAttente = 0, refuses = 0, dernierEnvoi = null, horsLigne = false), e.file)
    }

    @Test fun `the closed lists the parts share`() {
        assertEquals(listOf("Arret", "Recherche", "Connexion", "Scan", "Lecture", "AttenteMoteur", "Coupee"), EtatLiaison.entries.map { it.name })
        assertEquals(listOf("Usb", "Telephone", "Autoradio", "Aucune"), SourceGps.entries.map { it.name })
        assertEquals(listOf("Effacer", "Relire"), OrdreObd.entries.map { it.name })
    }
}
