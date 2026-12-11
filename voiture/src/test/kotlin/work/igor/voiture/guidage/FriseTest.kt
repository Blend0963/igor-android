package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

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
    private fun r(m: Int) = PointDevant(SortePoint.Radar, m, "Radar $m")
    private fun s(m: Int, nom: String, prix: Double) = PointDevant(SortePoint.Station, m, nom, prix = prix, lat = 48.8, lon = 2.3)

    /** La part de la surface du disque (x1, y1, r1) sous le disque (x2, y2, r2), comptée sur une grille. */
    private fun recouvrement(x1: Double, y1: Double, r1: Double, x2: Double, y2: Double, r2: Double): Double {
        var dedans = 0; var sous = 0; val n = 80
        for (i in 0 until n) for (j in 0 until n) {
            val x = x1 - r1 + 2 * r1 * (i + 0.5) / n; val y = y1 - r1 + 2 * r1 * (j + 0.5) / n
            if ((x - x1) * (x - x1) + (y - y1) * (y - y1) > r1 * r1) continue
            dedans++
            if ((x - x2) * (x - x2) + (y - y2) * (y - y2) <= r2 * r2) sous++
        }
        return sous.toDouble() / dedans
    }

    @Test fun `no guidance, no frieze`() {
        assertNull(Frise.vue(Trames.battement(1), t0, t0, 50.0, Trames.UTC))
    }

    @Test fun `the reach is thirty kilometres, or what is left, five hundred metres at least`() {
        val loin = frise(resteM = 50_000)
        assertEquals(30_000.0, loin.porteeM, 0.0); assertFalse(loin.arriveeDansLaFrise)
        assertEquals("les 30 prochains km · arrivée 18:27 · 7 °C pluie", loin.enTete)
        assertEquals(SorteFrise.Suite, loin.points.last().sorte); assertEquals(IconeFrise.Suite, loin.points.last().icone); assertEquals(0.97, loin.points.last().x, 1e-9)
        val pres = frise(resteM = 14_230)
        assertEquals(14_230.0, pres.porteeM, 0.0); assertTrue(pres.arriveeDansLaFrise)
        assertEquals("14 km · 22 min · arrivée 18:27 · 7 °C pluie", pres.enTete)
        assertEquals("dest", pres.points.last().id); assertEquals(IconeFrise.Arrivee, pres.points.last().icone); assertEquals(0.97, pres.points.last().x, 1e-9)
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
        assertEquals(IconeFrise.Peage, f.points.first().icone); assertEquals(TeinteFrise.Peage, f.points.first().teinte); assertEquals("", f.points.first().etiquette)
    }

    @Test fun `only prices are written under the road, a price that would touch another gives way`() {
        val f = frise(resteM = 20_000, devant = listOf(
            PointDevant(SortePoint.Station, 5000, "Station Un", prix = 1.689), PointDevant(SortePoint.Station, 6100, "Station Deux", prix = 1.7),
            PointDevant(SortePoint.Station, 12_000, "Station Trois", prix = 1.75), PointDevant(SortePoint.Radar, 8500, "Radar fixe 80")))
        assertEquals("1,689 €", f.points.first { it.id == "f|Station Un" }.etiquette)
        assertEquals(IconeFrise.Station, f.points.first().icone); assertEquals(IconeFrise.Radar, f.points.first { it.sorte == SorteFrise.Radar }.icone)
        // 1,1 km sur 20 = 37 dp : deux groupes, mais leurs prix (47 dp chacun) se toucheraient ; le plus proche parle.
        assertEquals(listOf("f|Station Un", "f|Station Trois"), f.etiquettes.map { it.id })
        assertTrue(f.etiquettes.all { it.sorte == SorteEtiquette.Prix && it.teinte == TeinteFrise.Station })
    }

    @Test fun `no symbol is a character any more, every kind has its own drawn icon`() {
        assertEquals(13, IconeFrise.LEGENDE.size)
        assertEquals(IconeFrise.LEGENDE.size, IconeFrise.LEGENDE.map { it.nom }.toSet().size)
        assertTrue(MeteoRoute.entries.all { it.icone.meteo }); assertFalse(IconeFrise.Radar.meteo)
        // Une teinte par sens, prise dans la palette : la neige n'est plus un émoji bleu sur blanc, le verglas est cyan.
        assertEquals(TeinteFrise.Verglas, MeteoRoute.Verglas.teinte); assertEquals("#59d0e0", TeinteFrise.Verglas.hex)
        assertEquals("#9a948a", TeinteFrise.Brouillard.hex); assertEquals("#6b665e", TeinteFrise.Suite.hex)
    }

    @Test fun `close points become one group at the nearest, radar first, with its count and the second kind`() {
        // Cas 2 du croquis : 5 radars et 3 stations entre 3 et 4,5 km, sur 45 km (portée 30 km : 1,5 km = 35 dp).
        val f = frise(resteM = 45_000, devant = listOf(r(3000), s(3200, "A", 1.689), r(3300), r(3600), s(3800, "B", 1.702), r(3900), s(4100, "C", 1.715), r(4400)))
        val g = f.groupes.first()
        assertEquals(8, g.points.size); assertEquals(IconeFrise.Radar, g.principal); assertEquals(5, g.compte)
        assertEquals(IconeFrise.Station, g.second); assertEquals(3, g.compteSecond)
        assertEquals(f.points.first { it.m == 3000.0 }.x, g.x, 1e-12); assertEquals("g|c|Radar 3000", g.id)
        assertEquals("5 radars, 3 stations", g.libelle)
        // Un groupe ne parle pas sous la route (son détail est au toucher) ; la suite reste seule.
        assertTrue(f.etiquettes.isEmpty()); assertEquals(listOf(SorteFrise.Suite), f.groupes.drop(1).flatMap { it.points }.map { it.sorte })
        assertEquals(g.x, f.place(g.id)!!, 1e-12)
    }

    @Test fun `a group never puts a radar further than it is, a lone point keeps its id`() {
        val f = frise(resteM = 30_000, devant = listOf(PointDevant(SortePoint.Peage, 12_000, "péage"), s(12_400, "Péage", 1.749), r(12_700)))
        val g = f.groupes.first()
        assertEquals(IconeFrise.Radar, g.principal); assertEquals(1, g.compte); assertEquals(IconeFrise.Peage, g.second)
        assertEquals(f.points.first { it.sorte == SorteFrise.Peage }.x, g.x, 1e-12)
        val seul = frise(devant = listOf(PointDevant(SortePoint.Peage, 5000, "péage"))).groupes.first()
        assertTrue(seul.seul); assertEquals("p|péage", seul.id)
    }

    @Test fun `groups never cover each other, the small second disc barely`() {
        val pts = (0 until 60).map { r(1000 + it * 470) } + (0 until 20).map { s(1200 + it * 1300, "S$it", 1.7) }
        val f = frise(resteM = 45_000, devant = pts)
        val w = Frise.PISTE_DP
        for ((a, b) in f.groupes.zipWithNext()) {
            val ecart = (b.x - a.x) * w
            assertTrue("deux pastilles à $ecart dp", ecart >= Frise.GROUPE_DP - 1e-6)
            // La petite pastille de la deuxième sorte (derrière, à droite) : moins de 30 % de sa surface sous la suivante.
            if (a.second != null) assertTrue(recouvrement(Frise.SECOND_DX_DP, Frise.SECOND_DY_DP, Frise.RAYON_SECOND_DP, ecart, 0.0, Frise.RAYON_DP) < 0.30)
        }
    }

    @Test fun `the weather has its own row, with its icon, its name and its length, and gives way to nothing`() {
        val f = frise(resteM = 45_000, devant = listOf(PointDevant(SortePoint.Meteo, 12_000, "Forte pluie", long = 8000, sorte = "rain"),
            PointDevant(SortePoint.Peage, 12_000, "péage"), s(12_400, "Station du Péage", 1.749)))
        val b = f.bandes.single()
        assertEquals("pluie · 8 km", b.libelle); assertEquals("w|Forte pluie", b.pointId)
        // Elle n'est plus sur la route : le péage et la station forment le seul groupe, la pluie ne le cache plus.
        assertTrue(f.groupes.none { g -> g.points.any { it.sorte == SorteFrise.Meteo } })
        assertEquals(IconeFrise.Peage, f.groupes.first().principal)
        val e = f.etiquettes.first()
        assertEquals(SorteEtiquette.Meteo, e.sorte); assertEquals("pluie · 8 km", e.texte); assertEquals(IconeFrise.Pluie, e.icone)
        // Le prix de la station est dans un groupe : il se tait.
        assertEquals(1, f.etiquettes.size)
    }

    @Test fun `inside a weather zone its label stays, and still opens its card`() {
        val f = frise(resteM = 30_000, devant = listOf(PointDevant(SortePoint.Meteo, -2000, "Brouillard", long = 9000, sorte = "fog")))
        val b = f.bandes.single()
        assertEquals("brouillard · 7 km", b.libelle); assertEquals(0.025, b.de, 1e-9)
        val p = f.points.first { it.id == b.pointId }
        assertFalse(p.passe); assertEquals(0.025, p.x, 1e-9)
        assertEquals(b.pointId, f.etiquettes.single().id)
    }

    @Test fun `labels stay inside the track`() {
        val f = frise(resteM = 30_000, devant = listOf(PointDevant(SortePoint.Meteo, 29_000, "Neige", long = 5000, sorte = "snow"), s(29_800, "Bout", 1.8)))
        assertTrue(f.etiquettes.all { it.de >= 0 && it.de + it.largeur <= 1 + 1e-9 })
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
        assertEquals(0.025 + 0.3 * l, pluie.de, 1e-9); assertEquals(0.4 * l, pluie.largeur, 1e-9); assertEquals("pluie · 12 km", pluie.libelle)
        // 9 km au rythme du trajet (14,2 km en 22 min… ici 30 km en 1320 s) : 396 s.
        assertEquals("forte pluie pendant 12 km · vers " + Mots.heure(t0 + 396_000, Trames.UTC), pluie.resume)
        val brouillard = f.bandes.first { it.meteo == MeteoRoute.Brouillard }
        assertEquals(0.025, brouillard.de, 1e-9); assertEquals(3000.0, brouillard.longueurM, 1e-9); assertEquals("brouillard pendant 3 km", brouillard.resume)
        val point = f.points.first { it.id == "w|Forte pluie" }
        assertEquals(IconeFrise.Pluie, point.icone); assertEquals("forte pluie", point.etiquette); assertEquals(TeinteFrise.Pluie, point.teinte)
        assertEquals(MeteoRoute.Verglas, MeteoRoute.de("ice")); assertEquals(MeteoRoute.Pluie, MeteoRoute.de(null))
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
