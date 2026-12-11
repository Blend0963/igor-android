package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.PointJour

/** Les calculs d'affichage d'une séance et les alertes : zones, coloration, réduction, alertes. */
class ZonesTest {
    @Test fun `les zones suivent les pourcentages du maximum`() {
        val z = Zones(200)
        assertEquals(1, z.zone(119))
        assertEquals(2, z.zone(120))
        assertEquals(3, z.zone(140))
        assertEquals(4, z.zone(160))
        assertEquals(5, z.zone(180))
        assertEquals(5, z.zone(250))
        assertEquals(1, z.zone(0))
    }

    @Test fun `le maximum vient du reglage, sinon des 90 derniers jours, sinon 190`() {
        assertEquals(185, Zones.de(185, 201).max)
        assertEquals(201, Zones.de(null, 201).max)
        assertEquals(190, Zones.de(null, null).max)
        assertEquals(190, Zones.de(10, null).max)
    }
}

class ColorationTest {
    @Test fun `pente nulle sur le plat`() {
        val p = pentes(Fabrique.flux(600))
        assertTrue(p.isNotEmpty())
        assertTrue(p.all { it == 0.0 })
    }

    @Test fun `la pente d'une montee reguliere de 5 pour cent`() {
        val f = Fabrique.flux(600, vitesse = 3.0, alt = { 300.0 + it * 3.0 * 0.05 })
        val p = pentes(f)
        assertEquals(0.05, p[300]!!, 0.003)
    }

    @Test fun `au plus 256 arrets, fractions croissantes de 0 a 1`() {
        for (mode in ModeCouleur.entries) {
            val f = Fabrique.flux(3_600, alt = { 300.0 + (it % 400) * 0.2 }, bpm = { 100 + it % 90 }, cadence = { 150 + it % 30 })
            val a = couleurs(f, mode, Zones(190))
            assertTrue("$mode : ${a.size}", a.size in 2..256)
            assertEquals(0.0, a.first().fraction, 0.0)
            assertEquals(1.0, a.last().fraction, 0.0)
            assertTrue(mode.name, a.zipWithNext().all { (x, y) -> y.fraction > x.fraction })
        }
    }

    @Test fun `seance sans position rend une liste vide`() {
        assertEquals(emptyList<Arret>(), couleurs(Fabrique.flux(600, positions = false), ModeCouleur.Effort, Zones(190)))
    }

    @Test fun `sans pouls, l'effort n'a pas de couleur`() {
        assertEquals(emptyList<Arret>(), couleurs(Fabrique.flux(600, bpm = { null }), ModeCouleur.Effort, Zones(190)))
    }

    @Test fun `l'effort va du froid au chaud`() {
        val f = Fabrique.flux(1_200, bpm = { if (it < 600) 90 else 185 })
        val a = couleurs(f, ModeCouleur.Effort, Zones(200))
        assertEquals(Coloration.FROID, a.first().couleur)
        assertEquals(Coloration.BRULANT, a.last().couleur)
    }

    @Test fun `la montee est chaude, la descente froide`() {
        val f = Fabrique.flux(1_200, alt = { if (it < 600) 300.0 + it * 0.3 else 480.0 - (it - 600) * 0.3 })
        val a = couleurs(f, ModeCouleur.Pente, Zones(190))
        assertEquals(Coloration.BRULANT, Coloration.a(a, 0.25))
        assertEquals(Coloration.FROID, Coloration.a(a, 0.75))
    }

    @Test fun `l'expression de Mapbox suit line-progress`() {
        val e = Coloration.expression(listOf(Arret(0.0, Coloration.FROID), Arret(1.0, Coloration.BRULANT)))
        assertEquals("""["interpolate",["linear"],["line-progress"],0.0,"#59D0E0",1.0,"#E0372F"]""", e)
    }

    @Test fun `le trace en GeoJSON pour Mapbox`() {
        val g = ligneGeoJson(trace(Fabrique.flux(2)))
        assertEquals("""{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[[5.000000,45.000000],[5.000000,45.000027]]}}""", g)
    }

    @Test fun `la trace garde les points avec position et leur fraction`() {
        val t = trace(Fabrique.flux(11))
        assertEquals(11, t.size)
        assertEquals(0.0, t.first().fraction, 0.0)
        assertEquals(1.0, t.last().fraction, 1e-9)
        assertEquals(0.5, t[5].fraction, 1e-6)
    }
}

class ReductionTest {
    @Test fun `10 800 points deviennent 5 000 au plus, avec le premier, le dernier et le pouls maximum`() {
        val f = Fabrique.flux(10_800, bpm = { if (it == 7_777) 199 else 130 + it % 20 })
        val r = reduire(f)
        assertTrue(r.t.size <= 5_000)
        assertTrue(r.t.size > 4_000)
        assertTrue(r.valide())
        assertEquals(0, r.t.first())
        assertEquals(10_799, r.t.last())
        assertEquals(199, r.bpm.filterNotNull().max())
        assertTrue(r.t.zipWithNext().all { (a, b) -> b > a })
        // Les colonnes restent alignées : au temps 7 777, le pouls maximum.
        assertEquals(199, r.bpm[r.t.indexOf(7_777)])
    }

    @Test fun `un flux court est rendu tel quel, les colonnes vides restent vides`() {
        val f = Fabrique.flux(100, positions = false)
        assertEquals(f, reduire(f))
        val r = reduire(Fabrique.flux(9_000, positions = false), 1_000)
        assertTrue(r.lat.isEmpty() && r.lon.isEmpty())
        assertTrue(r.valide())
        assertTrue(r.t.size <= 1_000)
    }
}

class AlertesTest {
    private val t0 = 1_765_000_000_000
    private fun minutes(n: Int, bpm: Int, depuis: Long = t0) = (0..n).map { PointJour(t = depuis + it * 60_000L, bpm = bpm) }

    @Test fun `11 min a 115 bpm au repos, une alerte`() {
        val a = alertes(minutes(11, 115), Seuils(), enSeance = { false })
        assertEquals(1, a.size)
        assertEquals(SorteAlerte.PoulsHaut, a[0].sorte)
        assertEquals(115, a[0].bpm)
        assertEquals(t0, a[0].debut)
    }

    @Test fun `pendant une seance, aucune alerte`() {
        assertEquals(0, alertes(minutes(11, 115), Seuils(), enSeance = { true }).size)
    }

    @Test fun `9 min, aucune alerte`() {
        assertEquals(0, alertes(minutes(9, 115), Seuils(), enSeance = { false }).size)
    }

    @Test fun `la nuit, ni seuil haut ni seuil bas`() {
        assertEquals(0, alertes(minutes(20, 115), Seuils(), enSeance = { false }, endormi = { true }).size)
        assertEquals(0, alertes(minutes(20, 35), Seuils(), enSeance = { false }, endormi = { true }).size)
    }

    @Test fun `eveille, 12 min sous 40 bpm, une alerte basse`() {
        val a = alertes(minutes(12, 36), Seuils(), enSeance = { false })
        assertEquals(listOf(SorteAlerte.PoulsBas), a.map { it.sorte })
        assertEquals(36, a[0].bpm)
    }

    @Test fun `un trou de plus de 5 min coupe la periode`() {
        val p = minutes(6, 120) + minutes(6, 120, t0 + 20 * 60_000L)
        assertEquals(0, alertes(p, Seuils(), enSeance = { false }).size)
    }

    @Test fun `des points sans pouls ou dans le desordre ne genent pas`() {
        val p = (minutes(11, 120) + PointJour(t = t0 + 30_000, bpm = null)).shuffled(java.util.Random(4))
        assertEquals(1, alertes(p, Seuils(), enSeance = { false }).size)
    }

    @Test fun `nuit courte et montre injoignable`() {
        assertTrue(nuitCourte(t0, t0 + 5 * 3_600_000L))
        assertTrue(!nuitCourte(t0, t0 + 7 * 3_600_000L))
        assertTrue(injoignable(t0, t0 + 3 * 3_600_000L))
        assertTrue(!injoignable(t0, t0 + 3_600_000L))
        assertTrue(!injoignable(null, t0))
    }
}

/** Défaut du 11 décembre 2026 : le tracé d'une séance, du flux à la carte de l'aperçu. Lieu inventé. */
class TraceCarteTest {
    @Test fun `les positions invalides du flux sont ecartees du trace`() {
        val f = Fabrique.flux(6)
        val lat = f.lat.toMutableList(); val lon = f.lon.toMutableList()
        lat[1] = 0.0; lon[1] = 0.0          // (0, 0) : une montre sans position
        lat[2] = Double.NaN                 // illisible
        lat[3] = 95.0                       // hors du globe
        val t = trace(f.copy(lat = lat, lon = lon))
        assertEquals(listOf(0, 4, 5), t.map { it.index })
    }

    @Test fun `la carte de l'apercu relit exactement la ligne que le telephone lui donne`() {
        val tr = trace(Fabrique.flux(30))
        val lus = pointsDeLigne(ligneGeoJson(tr))
        assertEquals(tr.size, lus.size)
        tr.zip(lus).forEach { (a, b) -> assertEquals(a.lat, b.lat, 1e-6); assertEquals(a.lon, b.lon, 1e-6) }
        // Une géométrie seule aussi ; ce qui n'est pas une ligne ne donne rien.
        assertEquals(2, pointsDeLigne("""{"type":"LineString","coordinates":[[5.0,45.0],[5.001,45.001]]}""").size)
        assertEquals(emptyList<Any>(), pointsDeLigne("pas du json"))
        assertEquals(emptyList<Any>(), pointsDeLigne(ligneGeoJson(emptyList())))
    }
}
