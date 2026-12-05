package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint

/** La frise « devant vous » : portée, prolongation, placement, étiquettes, tronçons, bandes. */
class FriseTest {
    private val t0 = 9_000_000L
    private fun frise(resteM: Int = 14_200, devant: List<PointDevant> = emptyList(), apres: Long = 0, kmh: Double? = 0.0, degrade: Boolean = false) =
        Frise.vue(Trames.guidee(1, resteM = resteM, devant = devant), t0, t0 + apres, kmh, Trames.UTC, degrade)!!

    @Test fun `no guidance, no frieze`() {
        assertNull(Frise.vue(Trames.battement(1), t0, t0, 50.0, Trames.UTC))
    }

    @Test fun `the reach is thirty kilometres, or what is left, five hundred metres at least`() {
        val loin = frise(resteM = 50_000)
        assertEquals(30_000.0, loin.porteeM, 0.0); assertFalse(loin.arriveeDansLaFrise)
        assertEquals("les 30 prochains km · arrivée 18:27 · 7 °C pluie", loin.enTete)
        assertEquals(SorteFrise.Suite, loin.points.last().sorte); assertEquals("›", loin.points.last().symbole); assertEquals(0.97, loin.points.last().x, 1e-9)
        val pres = frise(resteM = 14_230)
        assertEquals(14_230.0, pres.porteeM, 0.0); assertTrue(pres.arriveeDansLaFrise)
        assertEquals("14 km · 22 min · arrivée 18:27 · 7 °C pluie", pres.enTete)
        assertEquals("dest", pres.points.last().id); assertEquals("⚑", pres.points.last().symbole); assertEquals(0.97, pres.points.last().x, 1e-9)
        assertEquals(500.0, frise(resteM = 200).porteeM, 0.0)
        assertEquals(Frise.EN_TETE_DEGRADE, frise(degrade = true).enTete)
    }

    @Test fun `between two frames the distances go on at the car's speed, twelve seconds at most`() {
        val p = listOf(PointDevant(SortePoint.Peage, 5000, "péage"))
        assertEquals(5000.0, frise(devant = p, apres = 4000, kmh = 0.0).points.first().m, 1e-9)
        assertEquals(4900.0, frise(devant = p, apres = 4000, kmh = 90.0).points.first().m, 1e-9)
        val tard = frise(devant = p, apres = 20_000, kmh = 90.0)
        assertEquals(4700.0, tard.points.first().m, 1e-9); assertEquals(13_900.0, tard.resteM, 1e-9)
        assertEquals(5000.0, frise(devant = p, apres = 4000, kmh = null).points.first().m, 1e-9)
    }

    @Test fun `a point stands where its distance puts it`() {
        val f = frise(resteM = 10_000, devant = listOf(PointDevant(SortePoint.Peage, 5000, "péage")))
        assertEquals(0.025 + 0.5 * (0.97 - 0.025), f.points.first().x, 1e-9)
        assertEquals("€", f.points.first().symbole); assertEquals(TeinteFrise.Peage, f.points.first().teinte); assertEquals("", f.points.first().etiquette)
    }

    @Test fun `only prices and weather are written, and a price too close to the last gives way`() {
        val f = frise(resteM = 20_000, devant = listOf(
            PointDevant(SortePoint.Station, 5000, "Station Un", prix = 1.689), PointDevant(SortePoint.Station, 6000, "Station Deux", prix = 1.7),
            PointDevant(SortePoint.Station, 12_000, "Station Trois", prix = 1.75), PointDevant(SortePoint.Radar, 5500, "Radar fixe 80")))
        val (un, radar, deux, trois) = f.points
        assertEquals("1,689 €", un.etiquette); assertFalse(un.muette)
        assertEquals("", radar.etiquette); assertFalse(radar.muette)
        assertEquals("1,700 €", deux.etiquette); assertTrue(deux.muette)
        assertEquals("1,750 €", trois.etiquette); assertFalse(trois.muette)
        assertEquals("⛽", un.symbole); assertEquals("📷", radar.symbole)
    }

    @Test fun `a radar within a kilometre and a half beats, any point within four hundred metres too`() {
        val f = frise(devant = listOf(PointDevant(SortePoint.Radar, 1400, "Radar fixe 80"), PointDevant(SortePoint.Radar, 1600, "Radar feu"),
            PointDevant(SortePoint.Peage, 300, "péage"), PointDevant(SortePoint.Peage, 500, "péage")))
        assertEquals(listOf(true, false, true, false, false), f.points.map { it.bat })
        // Deux points du même nom : chacun le sien.
        assertEquals(listOf("p|péage", "p|péage'"), f.points.filter { it.sorte == SorteFrise.Peage }.map { it.id })
    }

    @Test fun `a point just passed fades, further behind it goes`() {
        val f = frise(devant = listOf(PointDevant(SortePoint.Peage, -100, "péage"), PointDevant(SortePoint.Peage, -200, "péage")))
        assertEquals(2, f.points.size)
        assertTrue(f.points.first().passe); assertEquals(0.025, f.points.first().x, 1e-9); assertEquals("", f.points.first().quand)
    }

    @Test fun `the road turns orange where it slows and red where it jams, over its real length`() {
        val f = frise(resteM = 20_000, devant = listOf(PointDevant(SortePoint.Bouchon, 5000, "+6 min", long = 2000, niveau = 2),
            PointDevant(SortePoint.Bouchon, 10_000, "ralenti", long = 1000, niveau = 1), PointDevant(SortePoint.Bouchon, -500, "bouchon", long = 800, niveau = 2),
            PointDevant(SortePoint.Bouchon, -900, "bouchon", long = 800, niveau = 2)))
        assertEquals(3, f.troncons.size)
        val rouge = f.troncons.first { it.de > 0.2 && it.niveau == 2 }
        val l = 0.97 - 0.025
        assertEquals(0.025 + 0.25 * l, rouge.de, 1e-9); assertEquals(0.025 + 0.35 * l, rouge.a, 1e-9); assertEquals(TeinteFrise.Bouchon, rouge.teinte)
        assertEquals(0.02 * l, rouge.fondu, 1e-9)
        assertEquals(TeinteFrise.TronconRalenti, f.troncons.first { it.niveau == 1 }.teinte)
        // Commencé derrière, pas encore fini : gardé depuis « vous ».
        assertEquals(0.025, f.troncons.first { it.a < 0.1 }.de, 1e-9)
        assertEquals(listOf(TeinteFrise.Bouchon, TeinteFrise.Ralenti), f.points.filter { it.sorte == SorteFrise.Bouchon }.map { it.teinte })
    }

    @Test fun `a short jam still shows, a sixtieth of the reach`() {
        val f = frise(resteM = 30_000, devant = listOf(PointDevant(SortePoint.Bouchon, 3000, "ralenti", long = 50, niveau = 1)))
        assertEquals((1.0 / 60) * (0.97 - 0.025), f.troncons.single().a - f.troncons.single().de, 1e-9)
    }

    @Test fun `the weather on the way is a band with its length and its time`() {
        val f = frise(resteM = 30_000, devant = listOf(PointDevant(SortePoint.Meteo, 9000, "Forte pluie", long = 12_000, sorte = "rain"),
            PointDevant(SortePoint.Meteo, -2000, "Brouillard", long = 5000, sorte = "fog")))
        val pluie = f.bandes.first { it.meteo == MeteoRoute.Pluie }
        val l = 0.97 - 0.025
        assertEquals(0.025 + 0.3 * l, pluie.de, 1e-9); assertEquals(0.4 * l, pluie.largeur, 1e-9); assertEquals(MotifBande.Pointille, pluie.meteo.motif)
        // 9 km au rythme du trajet (14,2 km en 22 min… ici 30 km en 1320 s) : 396 s.
        assertEquals("forte pluie pendant 12 km · vers " + Mots.heure(t0 + 396_000, Trames.UTC), pluie.resume)
        val brouillard = f.bandes.first { it.meteo == MeteoRoute.Brouillard }
        assertEquals(0.025, brouillard.de, 1e-9); assertEquals(3000.0, brouillard.longueurM, 1e-9); assertEquals("brouillard pendant 3 km", brouillard.resume)
        val point = f.points.first { it.sorte == SorteFrise.Meteo }
        assertEquals("☂", point.symbole); assertEquals("forte pluie", point.etiquette); assertEquals(TeinteFrise.Pluie, point.teinte)
        assertEquals(MeteoRoute.Verglas, MeteoRoute.de("ice")); assertEquals(MotifBande.Alterne, MeteoRoute.Verglas.motif); assertEquals(MeteoRoute.Pluie, MeteoRoute.de(null))
    }

    @Test fun `when a point comes, in minutes then as a time`() {
        val tr = Trames.guidee(1, resteM = 13_200)   // 1320 s : 10 m/s
        assertEquals("dans 1 min", Frise.quand(300.0, tr, 0.0, t0, Trames.UTC))
        assertEquals("vers " + Mots.heure(t0 + 600_000, Trames.UTC), Frise.quand(6000.0, tr, 0.0, t0, Trames.UTC))
        // Sans temps restant : à la vitesse, 8 m/s au moins.
        val sans = tr.copy(reste = null)
        assertEquals(100.0, Frise.secondesJusqua(800.0, sans, 0.0), 1e-9); assertEquals(40.0, Frise.secondesJusqua(800.0, sans, 72.0), 1e-9)
    }

    @Test fun `stops on the way are points, the dashes run with the car`() {
        val f = frise(devant = listOf(PointDevant(SortePoint.Etape, 6000, "Station")), kmh = 90.0)
        assertEquals(SorteFrise.Etape, f.points.first().sorte); assertEquals("e|Station", f.points.first().id)
        assertTrue(f.tirets.defilent); assertEquals(44 / (20 + 81.0), f.tirets.periodeS, 1e-9)
        assertFalse(frise(kmh = 2.0).tirets.defilent)
    }
}
