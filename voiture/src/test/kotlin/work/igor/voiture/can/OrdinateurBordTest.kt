package work.igor.voiture.can

import org.junit.Assert.*
import org.junit.Test
import work.igor.voiture.Memoire

class MemoireEssai : Memoire { val m = HashMap<String, String>(); override fun lit(cle: String) = m[cle]; override fun ecrit(cle: String, valeur: String?) { if (valeur == null) m.remove(cle) else m[cle] = valeur } }

class OrdinateurBordTest {
    /** Ce que le test du 2 janvier a lu, à l'arrêt. */
    private val vus = "Trip1|Instant fuel|—L/100km|Mileage|480.0 km|Set Mileage|6553.0 km|Trip2|Average fuel|8.3L/100km|Average speed|52.0 km/h|Total distance|3811.0 km|Clair|Trip3|Average fuel|8.3L/100km|Average speed|52.0 km/h|Total distance|3811.0 km|Clair".split('|')

    @Test fun `la fenetre lue a l arret`() {
        val v = LectureBord.lit(vus, 5)!!
        assertEquals(ValeursBord(5, null, 480.0, TrajetBord(8.3, 52.0, 3811.0), TrajetBord(8.3, 52.0, 3811.0)), v)
        assertEquals(6.4, LectureBord.lit(vus.map { it.replace("—L", "6.4L") }, 5)!!.instantL100!!, 0.0)
    }
    @Test fun `aucune valeur et autre fenetre`() {
        assertNull(LectureBord.lit(vus.map { it.replace("480.0", "6553.5") }, 5)!!.autonomieKm)
        assertNull(LectureBord.lit(listOf("Musique", "120 km"), 5))
        assertNull(LectureBord.lit(emptyList(), 5))
    }
    @Test fun `une fenetre en francais et un compteur`() {
        val v = LectureBord.lit(listOf("Trajet 1", "Conso. instantanée", "5,1 L/100 km", "Autonomie", "300 km", "Kilométrage total", "187432 km", "Trajet 2", "Conso. moyenne", "6,2 L/100 km", "Distance", "12 km"), 1)!!
        assertEquals(5.1, v.instantL100!!, 0.0); assertEquals(187432.0, v.compteurKm!!, 0.0); assertEquals(6.2, v.trajet2!!.moyenneL100!!, 0.0); assertNull(v.trajet3)
    }
    @Test fun `l instant ne vaut que quatre secondes`() {
        val b = BordLu(); b.recoit(ValeursBord(1_000, 6.0))
        assertNotNull(b.direct(5_000)); assertNull(b.direct(5_001)); assertNotNull(b.recent(60_000)); assertNull(b.recent(700_000))
    }

    private fun EtalonBord.roule(s: Int, de: Long = 0, trajet: Long = 7) { for (i in 0..s) suit(de + i * 1000L, trajet, 100.0, 6.0, 3.0) }

    @Test fun `le calcul moitie trop bas se corrige`() {
        val m = MemoireEssai(); val e = EtalonBord(m)
        e.roule(30); assertNull(e.facteur)
        e.roule(300, 100_000); assertEquals(2.0, e.facteur!!, 1e-6)
        assertEquals(2.0, EtalonBord(m).facteur!!, 0.01)
    }
    @Test fun `les litres lus remplacent les calcules`() {
        val e = EtalonBord(); e.roule(600)
        // 600 s à 6 L/h réels : 1 L ; le calcul en voyait 0,5, et 0,5 de plus avant la lecture.
        assertEquals(1.0 + 0.5 * 2, e.litres(7, 999, 1.0, 2.0), 1e-6)
        assertEquals(0.5, e.part(7, 999, 1.0), 1e-6)
        assertEquals(3.0, e.litres(5_000, 9_000, 1.5, 2.0), 1e-6)
    }
    @Test fun `un trou ou l arret ne comptent pas`() {
        val e = EtalonBord()
        e.suit(0, 1, 100.0, 6.0, 3.0); e.suit(60_000, 1, 100.0, 6.0, 3.0); e.suit(61_000, 1, 2.0, 6.0, 3.0); e.suit(62_000, 1, 100.0, null, 3.0)
        assertEquals(0.0, e.part(1, 1, 1.0), 0.0)
    }

    private fun t(d2: Double?, d3: Double?) = ValeursBord(0, trajet2 = d2?.let { TrajetBord(null, null, it) }, trajet3 = d3?.let { TrajetBord(null, null, it) })

    @Test fun `les trajets faits sans Igor se rattrapent une fois`() {
        val m = MemoireEssai(); val r = RattrapageKm(m)
        assertNull(r.recoit(t(3811.0, 3811.0), 100.0))
        assertNull(r.recoit(t(3831.0, 3831.0), 120.0))
        assertEquals(50.0, RattrapageKm(m).recoit(t(3881.0, 3881.0), 120.0)!!, 1e-6)
        assertNull(RattrapageKm(m).recoit(t(3881.0, 3881.0), 120.0))
    }
    @Test fun `un trajet remis a zero laisse parler l autre`() {
        val r = RattrapageKm(); r.recoit(t(300.0, 3000.0), 0.0)
        assertEquals(40.0, r.recoit(t(5.0, 3040.0), 0.0)!!, 1e-6)
        val s = RattrapageKm(); s.recoit(t(300.0, 3000.0), 0.0)
        assertNull(s.recoit(t(0.0, 0.0), 0.0)); assertEquals(10.0, s.recoit(t(10.0, 10.0), 0.0)!!, 1e-6)
    }
    @Test fun `un remis a zero qui repasse devant ne compte pas a la baisse`() {
        val r = RattrapageKm(); r.recoit(t(10.0, null), 0.0)
        assertNull(r.recoit(t(12.0, null), 50.0))
    }
    @Test fun `la maison recoit le kilometrage sans le trajet en cours`() {
        assertEquals(1_950, RattrapageKm.pourLaMaison(2_000.0, 50.0, true, true, null, 0))
        assertNull(RattrapageKm.pourLaMaison(2_000.0, 50.0, false, true, null, 0))
        assertNull(RattrapageKm.pourLaMaison(2_000.0, 50.0, true, true, 1_000, 60_000))
        assertNull(RattrapageKm.pourLaMaison(null, 0.0, true, true, null, 0))
    }
}

class ConsoDuBordTest {
    private val t = work.igor.voiture.Trajet(7, true, 7, 600_007, 100.0, 600.0, 0.0, 100.0, 2000.0, null, 1.0, 0, 0, 0, 0, null, null, null, fuelRateLh = 3.0, fuelL100 = 3.0)

    @Test fun `la valeur de la voiture passe avant le calcul`() {
        val c = work.igor.voiture.conduite.Consommation()
        assertEquals("≈ 3,0", c.instant(t, 100.0)!!.mot)
        c.bord(0, 6.0, t, 100.0)
        assertEquals("6,0", c.instant(t, 100.0)!!.mot)
        // À l'arrêt, la voiture ne donne rien : le calcul, et il le dit.
        assertEquals("≈ 3,0", c.instant(t, 0.0)!!.mot)
        c.bord(1_000, null, t, 100.0); assertEquals("≈ 3,0", c.instant(t, 100.0)!!.mot)
    }
    @Test fun `le calcul etalonne remplace celui des pleins`() {
        val c = work.igor.voiture.conduite.Consommation().also { it.correction = 1.3 }
        for (i in 0..600) c.bord(i * 1000L, 6.0, t, 100.0)
        c.bord(601_000, null, t, 100.0)
        assertEquals(6.0, c.instant(t, 100.0)!!.valeur, 1e-6)
        // Un litre calculé : la moitié lue (1 L vrai), le reste étalonné (1 L).
        assertEquals(2.0, c.corrige(t)!!.fuelLitres, 1e-6); assertFalse(c.reelle(t))
        assertEquals(2.0, c.moyenneTrajet(t)!!, 1e-6); assertTrue(c.reelle(t.copy(fuelLitres = 0.5)))
    }
}

class KmDeLaVoitureTest {
    private fun km() = work.igor.voiture.trajet.KmVivant(MemoireEssai()) { work.igor.voiture.trajet.SortRecalage.EnAttente }
    @Test fun `les kilometres manques s ajoutent et la maison en retard ne les retire pas`() {
        val k = km(); assertFalse(k.rattrape(50.0))
        k.carnet(1_000.0, 1); assertTrue(k.rattrape(50.0)); assertEquals(1_050.0, k.vu().km!!, 0.0); assertTrue(k.vu().voiture)
        k.carnet(1_000.0, 2); assertEquals(1_050.0, k.vu().km!!, 0.0)
        // La maison reçoit le recalage sans le trajet en cours : rien ne recule ici.
        k.carnet(1_040.0, 3); assertEquals(1_050.0, k.vu().km!!, 0.0)
    }
    @Test fun `le compteur lu fait foi sauf absurde ou recalage en route`() {
        val k = km(); k.carnet(1_000.0, 1)
        assertTrue(k.lu(4_200.0)); assertEquals(4_200.0, k.vu().km!!, 0.0)
        assertFalse(k.lu(900_000.0)); k.recale(4_300, "a"); assertFalse(k.lu(4_200.0)); assertFalse(k.rattrape(9.0)); assertEquals(4_300.0, k.vu().km!!, 0.0)
    }
}
