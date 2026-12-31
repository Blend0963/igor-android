package work.igor.voiture.conduite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.Trajet

/** Les L/100 de l'instant, la moyenne du trajet, la moyenne depuis le plein. Valeurs inventées. */
class ConsommationTest {
    private val h = 3_600_000L

    private fun trajet(id: Long, debut: Long, fin: Long, km: Double, litres: Double, actif: Boolean = false, debitLh: Double? = null) = Trajet(
        id = id, active = actif, startMs = debut, endMs = fin, distanceKm = km, drivingSeconds = (fin - debut) / 1000.0, idleSeconds = 0.0,
        maxSpeedKmh = 110.0, maxRpm = 3000.0, maxCoolantC = 90.0, fuelLitres = litres, harshAccelerations = 0, harshBrakings = 0,
        overRevs = 0, coldOverRevs = 0, crankVoltage = null, zeroTo100Seconds = null, eightyTo120Seconds = null,
        fuelRateLh = debitLh, fuelL100 = null,
    )

    @Test fun `en roulant des L par 100 km`() {
        val c = Consommation()
        val i = c.instant(trajet(1, 0, h, 10.0, 0.6, true, debitLh = 5.0), 100.0)!!
        assertEquals(UniteConso.L100, i.unite)
        assertEquals(5.0, i.valeur, 1e-9)
        assertEquals("5,0", i.texte)
        assertEquals("L/100", i.unite.mot)
    }

    @Test fun `a l'arret des L par heure`() {
        val c = Consommation()
        val i = c.instant(trajet(1, 0, h, 10.0, 0.6, true, debitLh = 0.7), 0.0)!!
        assertEquals(UniteConso.Lh, i.unite)
        assertEquals(0.7, i.valeur, 1e-9)
        assertEquals("L/h", i.unite.mot)
    }

    @Test fun `sans debit rien`() {
        assertNull(Consommation().instant(trajet(1, 0, h, 10.0, 0.6, true), 80.0))
        assertNull(Consommation().instant(null, 80.0))
    }

    @Test fun `les L par 100 sont bornes au lever de pied`() {
        val i = Consommation().instant(trajet(1, 0, h, 10.0, 0.6, true, debitLh = 30.0), 6.0)!!
        assertEquals(Consommation.L100_MAX, i.valeur, 1e-9)
    }

    @Test fun `la correction des pleins s'applique partout`() {
        val c = Consommation(correction = 1.1)
        assertEquals(5.5, c.instant(trajet(1, 0, h, 10.0, 0.6, true, debitLh = 5.0), 100.0)!!.valeur, 1e-9)
        assertEquals(6.6, c.moyenneTrajet(trajet(1, 0, h, 10.0, 0.6))!!, 1e-9)
    }

    @Test fun `moyenne du trajet apres un kilometre seulement`() {
        val c = Consommation()
        assertNull(c.moyenneTrajet(trajet(1, 0, h, 0.5, 0.1)))
        assertEquals(6.0, c.moyenneTrajet(trajet(1, 0, h, 10.0, 0.6))!!, 1e-9)
    }

    @Test fun `depuis le plein les trajets d'apres seulement`() {
        val c = Consommation()
        c.trajetFini(trajet(1, 0, h, 50.0, 4.0))                 // avant le plein
        c.plein(PleinFait(2 * h))
        c.trajetFini(trajet(2, 3 * h, 4 * h, 60.0, 3.0))
        c.trajetFini(trajet(3, 5 * h, 6 * h, 40.0, 3.0))
        assertEquals(6.0, c.moyenneDepuisPlein(null)!!, 1e-9)
        // Le trajet en cours compte aussi.
        assertEquals(6.5, c.moyenneDepuisPlein(trajet(4, 7 * h, 8 * h, 100.0, 7.0, true))!!, 1e-9)
    }

    @Test fun `un plein appris en retard compte les trajets deja faits apres lui`() {
        val c = Consommation()
        c.trajetFini(trajet(1, 0, h, 50.0, 4.0))
        c.trajetFini(trajet(2, 3 * h, 4 * h, 60.0, 3.0))
        c.trajetFini(trajet(3, 5 * h, 6 * h, 40.0, 3.0))
        c.plein(PleinFait(2 * h))
        assertEquals(6.0, c.moyenneDepuisPlein(null)!!, 1e-9)
    }

    @Test fun `un trajet a cheval sur le plein compte pour sa part d'apres`() {
        val c = Consommation()
        c.plein(PleinFait(h))
        // Parti une heure avant le plein, fini une heure après : la moitié compte.
        c.trajetFini(trajet(1, 0, 2 * h, 100.0, 6.0))
        c.trajetFini(trajet(2, 3 * h, 4 * h, 50.0, 4.0))
        assertEquals(7.0, c.moyenneDepuisPlein(null)!!, 1e-9)
    }

    @Test fun `le meme trajet recu deux fois ne compte qu'une fois`() {
        val c = Consommation()
        c.plein(PleinFait(0))
        c.trajetFini(trajet(1, h, 2 * h, 60.0, 3.0))
        c.trajetFini(trajet(1, h, 2 * h, 60.0, 3.0))
        // Et le trajet en cours déjà fini n'est pas compté en double.
        assertEquals(5.0, c.moyenneDepuisPlein(trajet(1, h, 2 * h, 60.0, 3.0, true))!!, 1e-9)
    }

    @Test fun `le trajet corrige, litres, debit et moyenne`() {
        val c = Consommation(correction = 0.75)
        val t = c.corrige(trajet(1, 0, 1000, 10.0, 0.8, actif = true, debitLh = 4.0))!!
        assertEquals(0.6, t.fuelLitres, 1e-9)
        assertEquals(3.0, t.fuelRateLh!!, 1e-9)
        assertEquals(6.0, t.litresPer100Km!!, 1e-9)
        // Hors bornes : aucune correction
        for (k in listOf(0.0, 0.29, 3.1, Double.NaN)) { c.correction = k; assertEquals(1.0, c.facteur, 0.0) }
    }

    @Test fun `un plein du carnet plus recent que le dernier connu, au jour pres`() {
        val z = java.time.ZoneId.of("Europe/Paris")
        fun a(jour: Int, h: Int) = java.time.LocalDateTime.of(2026, 12, jour, h, 0).atZone(z).toInstant().toEpochMilli()
        val c = Consommation()
        c.pleinsDuCarnet(listOf("2026-12-20", null, "abc", "2026-12-28", "2027-05-01"), a(29, 9), z)
        assertEquals(PleinFait(a(28, 12)), c.dernierPlein)
        // Noté ici le 30 à 8 h : le carnet, qui le donne au jour près, ne le déplace pas
        c.plein(PleinFait(a(30, 8), 84_000.0))
        c.pleinsDuCarnet(listOf("2026-12-30"), a(30, 18), z)
        c.pleinsDuCarnet(listOf("2026-12-28"), a(30, 18), z)
        c.pleinsDuCarnet(emptyList(), a(30, 18), z)
        assertEquals(PleinFait(a(30, 8), 84_000.0), c.dernierPlein)
        // Appris le matin même : jamais dans l'avenir
        c.pleinsDuCarnet(listOf("2026-12-31"), a(31, 9), z)
        assertEquals(PleinFait(a(31, 9)), c.dernierPlein)
    }

    @Test fun `trop tot apres le plein rien`() {
        val c = Consommation()
        c.plein(PleinFait(0))
        c.trajetFini(trajet(1, h, 2 * h, 5.0, 0.4))
        assertNull(c.moyenneDepuisPlein(null))
        assertNull(Consommation().moyenneDepuisPlein(null))
    }

    @Test fun `avec le compteur la distance vient du compteur`() {
        val c = Consommation()
        c.plein(PleinFait(0, compteurKm = 10_000.0))
        c.trajetFini(trajet(1, h, 2 * h, 95.0, 6.0))
        assertEquals(6.0, c.moyenneDepuisPlein(null, compteurKm = 10_100.0)!!, 1e-9)
        // Un compteur qui recule ou trop court : la distance intégrée.
        assertEquals(6.0 / 95 * 100, c.moyenneDepuisPlein(null, compteurKm = 9_000.0)!!, 1e-9)
    }

    @Test fun `le souvenir se garde et se relit`() {
        val m = MemoireEssai()
        val c = Consommation(m)
        c.plein(PleinFait(h, 1234.5))
        c.trajetFini(trajet(2, 3 * h, 4 * h, 60.0, 3.0))
        val relu = Consommation(m)
        assertEquals(PleinFait(h, 1234.5), relu.dernierPlein)
        assertEquals(5.0, relu.moyenneDepuisPlein(null)!!, 1e-9)
    }

    @Test fun `un souvenir illisible est ignore`() {
        val m = MemoireEssai()
        m.ecrit(Consommation.CLE, "plein=x\ntrajet=1,2")
        val c = Consommation(m)
        assertNull(c.dernierPlein)
        assertNull(c.moyenneDepuisPlein(null))
    }

    @Test fun `la moyenne se dit a la francaise`() {
        assertEquals("5,9", Consommation.texte(5.94))
        assertEquals("—", Consommation.texte(null))
    }
}
