package work.igor.voiture.trajet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import work.igor.voiture.obd.FausseHorloge
import work.igor.voiture.obd.FausseMemoire
import work.igor.voiture.obd.PidRegistry

/** Le suivi des trajets (essais d'obd2mqtt portés, `TripTrackerTest`) et la reprise après l'arrêt de l'application. */
class SuiviTrajetTest {
    private val memoire = FausseMemoire()
    private val horloge = FausseHorloge()
    private val suivi = SuiviTrajet(memoire, horloge)
    private val fermes = mutableListOf<Trajet>()

    private fun donne(s: SuiviTrajet, pid: Int, valeur: Double, t: Long) {
        horloge.a = t
        s.recoit(Mesure(pid, valeur, t))?.let { fermes += it }
    }

    /** Une lecture du régime, de la vitesse et du débit d'air toutes les 500 ms ; une vitesse par pas. */
    private fun roule(de: Long, vitesses: List<Double>, regime: Double = 1800.0, debit: Double = 20.0, s: SuiviTrajet = suivi): Long {
        var t = de
        for (v in vitesses) {
            donne(s, 0x0C, if (v > 0 || regime < SuiviTrajet.REGIME_TOURNANT) regime else 800.0, t)
            donne(s, 0x0D, v, t)
            donne(s, 0x10, debit, t)
            t += 500
        }
        return t
    }

    /** Le trajet à montrer : celui en cours, sinon le dernier fini. */
    private fun vu(s: SuiviTrajet = suivi) = s.enCours ?: s.dernier

    @Test fun `distance is integrated from the speed`() {
        roule(0, List(7201) { 72.0 })  // 72 km/h pendant une heure

        val trajet = vu()!!
        assertTrue(trajet.active)
        assertEquals(72.0, trajet.distanceKm, 0.1)
        assertEquals(72.0, trajet.maxSpeedKmh, 0.0)
        assertEquals(3_600_000, trajet.endMs)
    }

    @Test fun `average speed leaves out the time spent stopped`() {
        val t = roule(0, List(1201) { 60.0 })
        roule(t, List(1200) { 0.0 })

        assertEquals(10.0, vu()!!.distanceKm, 0.1)
        assertEquals(60.0, vu()!!.averageSpeedKmh, 1.0)
    }

    @Test fun `trip ends once the engine has been stopped longer than the pause, and is handed over once`() {
        val t = roule(0, List(600) { 50.0 })
        roule(t, List(370) { 0.0 }, regime = 0.0)  // moteur arrêté 3 min 5 s

        val trajet = vu()!!
        assertFalse(trajet.active)
        assertEquals(300_000, trajet.endMs)
        assertEquals(trajet, suivi.dernier)
        assertNull(suivi.enCours)
        assertEquals(listOf(trajet), fermes)
    }

    @Test fun `a short stop is a pause, the trip goes on`() {
        var t = roule(0, List(600) { 50.0 })
        t = roule(t, List(240) { 0.0 }, regime = 0.0)
        assertTrue(suivi.enCours!!.paused)
        t = roule(t, List(600) { 50.0 })

        val trajet = suivi.enCours!!
        assertTrue(trajet.active)
        assertFalse(trajet.paused)
        assertEquals(0L, trajet.id)
        assertEquals(8.3, trajet.distanceKm, 0.1)
        assertEquals(10.0, trajet.engineSeconds / 60, 0.2)
        assertTrue(fermes.isEmpty())
    }

    @Test fun `no data for a couple of minutes (car unit restarting) keeps the trip`() {
        roule(0, List(600) { 50.0 })
        roule(300_000 + 2 * 60_000L, List(600) { 50.0 })

        val trajet = suivi.enCours!!
        assertEquals(0L, trajet.id)
        assertEquals(8.3, trajet.distanceKm, 0.1)
    }

    @Test fun `without readings, the tick ends the trip where the data stopped`() {
        val t = roule(0, List(600) { 50.0 })
        horloge.a = t + 60_000
        assertNull(suivi.tic())
        assertNotNull(suivi.enCours)
        horloge.a = t + 4 * 60_000L
        val ferme = suivi.tic()!!

        assertFalse(ferme.active)
        assertEquals(t - 500, ferme.endMs)
        assertEquals(ferme, suivi.dernier)
        assertNull(suivi.tic())
        assertNull(memoire.lit(SuiviTrajet.CLE))
    }

    @Test fun `a trip saved before the app was killed is resumed within the pause`() {
        val t = roule(0, List(600) { 50.0 })
        assertNotNull(memoire.lit(SuiviTrajet.CLE))

        horloge.a = t + 2 * 60_000L
        val relance = SuiviTrajet(memoire, horloge)
        assertTrue(relance.enCours!!.paused)
        assertEquals(0L, relance.enCours!!.id)
        // Il repart : même trajet, la distance continue.
        val avant = relance.enCours!!.distanceKm
        roule(horloge.a, List(600) { 50.0 }, s = relance)
        assertEquals(0L, relance.enCours!!.id)
        assertFalse(relance.enCours!!.paused)
        assertEquals(avant + 4.16, relance.enCours!!.distanceKm, 0.1)
        assertTrue(fermes.isEmpty())
    }

    @Test fun `a saved trip found too late is closed and handed over, never lost`() {
        val t = roule(0, List(600) { 50.0 })
        horloge.a = t + 4 * 60_000L
        val relance = SuiviTrajet(memoire, horloge)

        assertNull(relance.enCours)
        val ferme = relance.tic()!!
        assertFalse(ferme.active)
        assertEquals(0L, ferme.id)
        assertEquals(4.1, ferme.distanceKm, 0.1)
        assertEquals(ferme, relance.dernier)
        assertNull(relance.tic())
        assertNull(memoire.lit(SuiviTrajet.CLE))
        // Le départ suivant est un nouveau trajet.
        roule(horloge.a, List(10) { 30.0 }, s = relance)
        assertEquals(horloge.a - 4_500, relance.enCours!!.id)
    }

    @Test fun `a clock that went backwards does not resume a saved trip`() {
        val t = roule(1_000_000, List(600) { 50.0 })
        horloge.a = t - 500_000
        assertNull(SuiviTrajet(memoire, horloge).enCours)
    }

    @Test fun `a longer stop ends the trip, the next start is a new one`() {
        var t = roule(0, List(600) { 50.0 })
        t = roule(t, List(480) { 0.0 }, regime = 0.0)
        roule(t, List(10) { 30.0 })

        assertEquals(0L, suivi.dernier!!.id)
        assertTrue(suivi.enCours!!.id > 0)
        assertEquals(1, fermes.size)
    }

    @Test fun `a few seconds of idling is not a trip`() {
        val t = roule(0, List(20) { 0.0 }, regime = 800.0)
        roule(t, List(370) { 0.0 }, regime = 0.0)
        assertNull(suivi.dernier)
        assertTrue(fermes.isEmpty())
    }

    @Test fun `stopping by hand closes the running trip at the last reading`() {
        val t = roule(0, List(600) { 50.0 })
        val ferme = suivi.termine()!!
        assertEquals(t - 500, ferme.endMs)
        assertNull(suivi.enCours)
        assertNull(memoire.lit(SuiviTrajet.CLE))
        assertNull(suivi.termine())
    }

    @Test fun `the trip store keeps every total`() {
        val t = roule(0, (1..12).map { it * 10.0 } + List(600) { 90.0 })
        val trajet = suivi.enCours!!
        val relu = GardeTrajet.decode(GardeTrajet.encode(trajet))!!

        // Les meilleurs temps ne sont pas dans la garde du trajet : ils ont leurs propres clés
        assertEquals(trajet.copy(fuelRateLh = null, fuelL100 = null, paused = false, best0to100Seconds = null, best80to120Seconds = null), relu)
        assertNull(GardeTrajet.decode("abîmé"))
        assertTrue(t > 0)
    }

    @Test fun `the running trip is saved every ten seconds, not at every reading`() {
        roule(0, List(15) { 50.0 })  // 7,5 s
        val premier = memoire.lit(SuiviTrajet.CLE)
        assertNotNull(premier)
        roule(7_500, List(4) { 50.0 })  // jusqu'à 9,5 s
        assertEquals(premier, memoire.lit(SuiviTrajet.CLE))
        roule(9_500, List(2) { 50.0 })
        assertTrue(premier != memoire.lit(SuiviTrajet.CLE))
    }

    @Test fun `zero to hundred is timed from standstill`() {
        var t = roule(0, List(4) { 0.0 })
        t = roule(t, (1..12).map { it * 10.0 })

        val trajet = suivi.enCours!!
        assertEquals(4.85, trajet.zeroTo100Seconds!!, 0.05)
        assertEquals(2.0, trajet.eightyTo120Seconds!!, 0.05)
        assertTrue(trajet.harshAccelerations >= 1)
        assertTrue(t > 0)
    }

    @Test fun `harsh braking and over-revs are counted once each`() {
        var t = roule(0, List(20) { 90.0 })
        t = roule(t, listOf(80.0, 70.0, 60.0, 50.0, 40.0, 30.0))  // −20 km/h par seconde : 5,6 m/s²
        t = roule(t, List(10) { 30.0 }, regime = 4_100.0)
        roule(t, List(10) { 30.0 })

        val trajet = suivi.enCours!!
        assertEquals(1, trajet.harshBrakings)
        assertEquals(1, trajet.overRevs)
        assertEquals(4_100.0, trajet.maxRpm, 0.0)
    }

    @Test fun `brisk accelerations, firm brakings, high revs and speed above 130 are counted in seconds`() {
        var t = roule(0, (0..47).map { it * 3.0 })                       // +6 km/h par seconde : 1,7 m/s², vif sans être brusque
        t = roule(t, List(20) { 140.0 }, regime = 3_000.0)                // 10 s à 140 km/h et 3 000 tr/min
        roule(t, (1..6).map { 140.0 - it * 10.0 })                       // −20 km/h par seconde : 5,6 m/s²

        val trajet = suivi.enCours!!
        assertEquals(0, trajet.harshAccelerations)
        assertTrue("${trajet.sharpAccelSeconds}", trajet.sharpAccelSeconds in 20.0..24.0)
        assertTrue("${trajet.highRpmSeconds}", trajet.highRpmSeconds in 9.5..10.5)
        assertTrue("${trajet.fastSeconds}", trajet.fastSeconds in 10.0..13.5)
        assertTrue("${trajet.firmBrakeSeconds}", trajet.firmBrakeSeconds in 1.0..3.0)
        assertTrue(trajet.ecoScore < 80)
    }

    @Test fun `smooth driving keeps a high score`() {
        var t = roule(0, (0..30).map { it * 1.5 })                       // +3 km/h par seconde : 0,8 m/s²
        t = roule(t, List(1200) { 45.0 })
        roule(t, (1..15).map { 45.0 - it * 3.0 })

        val trajet = suivi.enCours!!
        assertEquals(0.0, trajet.sharpAccelSeconds, 0.0)
        assertEquals(0.0, trajet.firmBrakeSeconds, 0.0)
        assertEquals(100, trajet.ecoScore)
    }

    @Test fun `revving a cold engine is counted apart`() {
        donne(suivi, 0x05, 35.0, 0)
        val t = roule(0, List(10) { 40.0 }, regime = 2_800.0)
        assertEquals(1, suivi.enCours!!.coldOverRevs)
        assertEquals(0, suivi.enCours!!.overRevs)
        donne(suivi, 0x05, 36.0, t)
        assertEquals(36.0, suivi.enCours!!.maxCoolantC!!, 0.0)
    }

    @Test fun `cranking dip is the lowest voltage just before the engine starts`() {
        donne(suivi, PidRegistry.ADAPTER_VOLTAGE, 12.5, 0)
        donne(suivi, 0x0C, 0.0, 0)
        donne(suivi, PidRegistry.ADAPTER_VOLTAGE, 10.1, 1_000)
        donne(suivi, PidRegistry.ADAPTER_VOLTAGE, 11.6, 1_500)
        roule(2_000, List(10) { 0.0 }, regime = 850.0)

        assertEquals(10.1, suivi.enCours!!.crankVoltage!!, 0.0)
    }

    @Test fun `idle fuel rate is plausible for a diesel`() {
        roule(0, List(20) { 0.0 }, regime = 800.0, debit = 11.0)

        val debit = suivi.enCours!!.fuelRateLh!!
        assertTrue("ralenti $debit L/h", debit in 0.4..1.0)
    }

    @Test fun `pied leve, moteur entraine, l'injection est coupee`() {
        val t = roule(0, List(200) { 72.0 }, debit = 20.0)
        val avant = suivi.enCours!!.fuelLitres
        assertTrue(avant > 0)
        // La charge lue tombe à 0 : plus un millilitre, et l'instantané montre 0
        var a = t
        repeat(120) {
            donne(suivi, 0x04, 0.4, a); donne(suivi, 0x0C, 1900.0, a); donne(suivi, 0x0D, 70.0, a); donne(suivi, 0x10, 20.0, a)
            a += 500
        }
        assertEquals(0.0, suivi.enCours!!.fuelRateLh!!, 0.0)
        assertEquals(0.0, suivi.enCours!!.fuelL100!!, 0.0)
        val coupe = suivi.enCours!!.fuelLitres
        assertEquals(avant, coupe, 0.003)
        // Il remet du gaz : le carburant revient
        repeat(10) { donne(suivi, 0x04, 40.0, a); donne(suivi, 0x10, 20.0, a); a += 500 }
        assertTrue(suivi.enCours!!.fuelLitres > coupe)
    }

    @Test fun `l'injection n'est pas coupee au ralenti, a basse vitesse, sans charge lue ou sur une charge ancienne`() {
        fun debit(charge: Double?, regime: Double, vitesse: Double, chargeA: Long = 0): Double {
            val s = SuiviTrajet(FausseMemoire(), horloge)
            horloge.a = 0
            for (i in 0..8) {
                val a = i * 500L + chargeA
                if (charge != null && (chargeA == 0L || i == 0)) s.recoit(Mesure(0x04, charge, i * 500L))
                s.recoit(Mesure(0x0C, regime, a)); s.recoit(Mesure(0x0D, vitesse, a)); s.recoit(Mesure(0x10, 12.0, a))
            }
            return s.enCours!!.fuelRateLh!!
        }
        assertEquals(0.0, debit(1.0, 1900.0, 70.0), 0.0)
        assertTrue(debit(1.0, 850.0, 70.0) > 0)
        assertTrue(debit(1.0, 1900.0, 10.0) > 0)
        assertTrue(debit(5.0, 1900.0, 70.0) > 0)
        assertTrue(debit(null, 1900.0, 70.0) > 0)
        assertTrue(debit(1.0, 1900.0, 70.0, chargeA = 20_000) > 0)
    }

    @Test fun `the lambda sensor gives the fuel when it is not saturated`() {
        donne(suivi, 0x24, 1.5, 0)
        roule(0, List(7201) { 72.0 }, debit = 21.75)  // 21,75 g/s d'air à λ 1,5 : 1 g/s de gazole
        assertEquals(3600 / 832.0, suivi.enCours!!.fuelLitres, 0.01)
        assertEquals(3600 / 832.0 / 72 * 100, suivi.enCours!!.fuelL100!!, 0.01)
    }

    @Test fun `oublie, ni trajet en cours, ni trajet garde, ni dernier trajet`() {
        // Un trajet fini, puis un autre en cours
        val t = roule(0, List(600) { 50.0 })
        val arret = roule(t, List(2 * (SuiviTrajet.PAUSE_MS / 1000).toInt() + 2) { 0.0 }, regime = 0.0)
        assertNotNull(suivi.dernier)
        roule(arret, List(600) { 50.0 })
        assertNotNull(suivi.enCours)
        assertNotNull(memoire.lit(SuiviTrajet.CLE))

        suivi.oublie()
        assertNull(suivi.enCours)
        assertNull(suivi.dernier)
        assertNull(memoire.lit(SuiviTrajet.CLE))
        assertNull(suivi.tic())
        assertNull(suivi.termine())
        // Une application relancée ne retrouve rien
        assertNull(SuiviTrajet(memoire, horloge).let { it.enCours ?: it.dernier })
    }

    // ── 0-100 et 80-120 : un passage de vitesse ne rompt pas l'élan ; le meilleur temps est gardé ────────────────

    /** Départ arrêté, 0 → 50 km/h, [creux] (le passage de vitesse), puis 60 → 120 km/h ; une mesure par 500 ms. */
    private fun departAvecPassage(de: Long, creux: List<Double>, s: SuiviTrajet = suivi): Long {
        var t = roule(de, List(4) { 0.0 }, s = s)
        t = roule(t, (1..5).map { it * 10.0 }, s = s)
        t = roule(t, creux, s = s)
        return roule(t, (6..12).map { it * 10.0 }, s = s)
    }

    @Test fun `un passage de vitesse (baisse de 4 km par heure pendant 1 s) ne rompt pas le 0-100`() {
        departAvecPassage(0, listOf(46.0, 46.0))
        // 3 km/h à 1,65 s, 100 km/h à 7,5 s : le passage de vitesse est compté dans le temps
        assertEquals(5.85, suivi.enCours!!.zeroTo100Seconds!!, 0.05)
    }

    @Test fun `une baisse de plus de 8 km par heure rompt le 0-100`() {
        departAvecPassage(0, listOf(41.0))
        assertNull(suivi.enCours!!.zeroTo100Seconds)
    }

    @Test fun `une baisse qui dure plus de 1,5 s rompt le 0-100`() {
        departAvecPassage(0, List(5) { 46.0 })
        assertNull(suivi.enCours!!.zeroTo100Seconds)
    }

    @Test fun `un passage de vitesse entre 80 et 120 ne rompt pas le 80-120`() {
        var t = roule(0, List(4) { 70.0 })
        t = roule(t, listOf(80.0, 90.0, 85.0, 84.0, 100.0, 110.0, 120.0))
        assertEquals(3.0, suivi.enCours!!.eightyTo120Seconds!!, 0.05)
        // Une vraie baisse (pied levé) rompt le chrono
        val autre = SuiviTrajet(FausseMemoire(), horloge)
        t = roule(t, List(4) { 70.0 }, s = autre)
        roule(t, listOf(80.0, 90.0, 75.0, 100.0, 110.0, 120.0), s = autre)
        // Le chrono repart du nouveau passage à 80 km/h (entre 75 et 100), pas du premier
        assertEquals(1.4, autre.enCours!!.eightyTo120Seconds!!, 0.05)
    }

    @Test fun `le meilleur 0-100 et le meilleur 80-120 sont gardes d'un trajet a l'autre`() {
        // Premier trajet : 0-100 en 4,85 s
        var t = roule(0, List(4) { 0.0 })
        t = roule(t, (1..12).map { it * 10.0 })
        assertEquals(4.85, suivi.enCours!!.best0to100Seconds!!, 0.05)
        t = roule(t, List(300) { 120.0 })
        t = roule(t, List(400) { 0.0 }, regime = 0.0)
        assertNull(suivi.enCours)
        // Le dernier trajet le montre aussi
        assertEquals(4.85, suivi.dernier!!.best0to100Seconds!!, 0.05)

        // L'application relancée : le second trajet est plus lent, le meilleur reste celui du premier
        val relance = SuiviTrajet(memoire, horloge)
        t = roule(t, List(4) { 0.0 }, s = relance)
        roule(t, (1..24).map { it * 5.0 }, s = relance)
        val second = relance.enCours!!
        assertEquals(9.7, second.zeroTo100Seconds!!, 0.05)
        assertEquals(4.85, second.best0to100Seconds!!, 0.05)
        assertEquals(2.0, second.best80to120Seconds!!, 0.05)
        assertEquals(4.0, second.eightyTo120Seconds!!, 0.05)
    }
}
