package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint

/** Les vignettes : une à la fois, 6 s, et ce que chacune dit. */
class VignettesTest {
    private val t0 = 9_000_000L
    private val devant = listOf(
        PointDevant(SortePoint.Radar, 2300, "Radar fixe 80"), PointDevant(SortePoint.Station, 5100, "Station Un", prix = 1.689, lat = 48.91, lon = 2.31),
        PointDevant(SortePoint.Bouchon, 7400, "+6 min", long = 1800, niveau = 2), PointDevant(SortePoint.Peage, 12_000, "péage"),
        PointDevant(SortePoint.Meteo, 9000, "Forte pluie", long = 12_000, sorte = "rain"), PointDevant(SortePoint.Etape, 6000, "Relais"),
        PointDevant(SortePoint.Bouchon, 13_000, "ralenti", niveau = 1), PointDevant(SortePoint.Station, 13_500, "Station Deux"))
    private val trame = Trames.guidee(1, devant = devant)
    private val frise = Frise.vue(trame, t0, t0, 92.0, Trames.UTC)!!
    private fun vue(v: Vignettes, t: Long = t0) = v.vue(frise, trame, 92.0, t, Trames.UTC)

    @Test fun `one at a time, six seconds, a touch on it keeps it, elsewhere closes it`() {
        val v = Vignettes()
        assertNull(vue(v))
        v.touchePoint("p|péage", frise, t0)
        assertEquals("p|péage", vue(v)!!.id); assertEquals(1.0, vue(v)!!.barre, 1e-9); assertEquals(0.5, vue(v, t0 + 3000)!!.barre, 1e-9)
        v.touchePoint("c|Radar fixe 80", frise, t0 + 1000)
        assertEquals("c|Radar fixe 80", vue(v, t0 + 1000)!!.id)
        v.toucheVignette(t0 + 5000)
        assertNotNull(vue(v, t0 + 10_500)); assertNull(vue(v, t0 + 11_000))
        v.touchePoint("p|péage", frise, t0 + 12_000); v.ferme()
        assertNull(vue(v, t0 + 12_100))
        // Le même point touché deux fois : ouvert, puis fermé.
        v.touchePoint("p|péage", frise, t0 + 13_000); v.touchePoint("p|péage", frise, t0 + 14_000)
        assertNull(vue(v, t0 + 14_000))
    }

    @Test fun `its point gone from the frieze, it closes, and the far end has none`() {
        val v = Vignettes()
        v.touchePoint("p|péage", frise, t0)
        assertNull(v.vue(Frise.vue(Trames.guidee(2), t0, t0, 0.0, Trames.UTC), Trames.guidee(2), 0.0, t0, Trames.UTC))
        assertNull(v.ouverte(t0))
        val loin = Frise.vue(Trames.guidee(3, resteM = 80_000), t0, t0, 0.0, Trames.UTC)!!
        v.touchePoint("more", loin, t0)
        assertNull(v.ouverte(t0))
    }

    @Test fun `the radar, its limit and your speed`() {
        val v = Vignettes(); v.touchePoint("c|Radar fixe 80", frise, t0)
        val x = vue(v)!!
        assertEquals("Radar fixe 80", x.titre); assertEquals("2,3 km", x.distance)
        assertEquals(listOf(LigneVignette("speedometer", "Limite", "80 km/h"), LigneVignette("car", "Vous", "92 km/h", Ton.Alerte)), x.lignes)
    }

    @Test fun `the station asks its prices, every fuel then shown`() {
        val v = Vignettes()
        val d = v.touchePoint("f|Station Un", frise, t0)!!
        assertEquals(DemandePrix("f|Station Un", 48.91, 2.31, 1), d)
        assertEquals("prix…", vue(v)!!.attente); assertEquals("Station Un", vue(v)!!.titre)
        v.prixRecus(d, listOf(StationPrix(48.95, 2.31, "loin"), StationPrix(48.9101, 2.3101, "1 rue des Essais", "Villeneuve", mapOf("gazole" to 1.689, "sp98" to 1.899), setOf("e85"))))
        val x = vue(v)!!
        assertNull(x.attente); assertEquals("1 rue des Essais · Villeneuve", x.sousTitre)
        assertEquals(listOf("Gazole", "SP95-E10", "SP95", "SP98", "Superéthanol", "GPLc"), x.lignes.map { it.nom })
        assertEquals(listOf("1,689 €", "n/a", "n/a", "1,899 €", "rupture", "n/a"), x.lignes.map { it.valeur })
        assertEquals(listOf(Ton.Bon, Ton.Discret, Ton.Discret, Ton.Normal, Ton.Mauvais, Ton.Discret), x.lignes.map { it.ton })
        val w = Vignettes(); val d2 = w.touchePoint("f|Station Un", frise, t0)!!
        w.prixRecus(d2, null)
        assertEquals("prix indisponibles", vue(w)!!.attente)
        // Sans position dans la trame : rien à demander.
        assertNull(Vignettes().touchePoint("f|Station Deux", frise, t0))
    }

    @Test fun `the jam, the toll, the weather, the stop`() {
        val v = Vignettes()
        v.touchePoint("j|+6 min", frise, t0)
        vue(v)!!.let { assertEquals("Bouchon", it.titre); assertEquals("+6 min", it.sousTitre)
            assertEquals(listOf(LigneVignette("arrow-expand-horizontal", "Longueur", "1,8 km"), LigneVignette("clock-alert-outline", "Retard", "+6 min", Ton.Mauvais)), it.lignes) }
        v.touchePoint("j|ralenti", frise, t0)
        vue(v)!!.let { assertEquals("Ralentissement", it.titre); assertEquals(emptyList<LigneVignette>(), it.lignes) }
        v.touchePoint("p|péage", frise, t0)
        vue(v)!!.let { assertEquals("Péage", it.titre); assertEquals("gare de péage", it.sousTitre); assertEquals("12 km", it.distance) }
        v.touchePoint("w|Forte pluie", frise, t0)
        vue(v)!!.let { assertEquals("Forte pluie", it.titre); assertEquals("à l'heure où vous y passerez", it.sousTitre)
            assertEquals(listOf(LigneVignette("map-marker-distance", "Sur", "12 km"), LigneVignette("lightbulb-on-outline", "Conseil", "distances doublées", Ton.Alerte)), it.lignes) }
        v.touchePoint("e|Relais", frise, t0)
        vue(v)!!.let { assertEquals("Relais", it.titre); assertEquals("étape", it.sousTitre) }
    }

    @Test fun `the arrival, its time, the minutes left, the weather there`() {
        val v = Vignettes(); v.touchePoint("dest", frise, t0)
        val x = vue(v)!!
        assertEquals("Arrivée", x.titre); assertEquals("à 18:27", x.sousTitre); assertEquals("22 min", x.quand); assertEquals("14 km", x.distance)
        assertEquals(listOf(LigneVignette("weather-rainy", "Météo", "7 °C · Pluie")), x.lignes)
    }

    @Test fun `a group opens its list, each line then opens its own card`() {
        val pres = listOf(PointDevant(SortePoint.Radar, 2600, "Radar fixe 90"), PointDevant(SortePoint.Radar, 2900, "Radar feu"),
            PointDevant(SortePoint.Station, 3000, "Station A", prix = 1.689, lat = 48.9, lon = 2.3), PointDevant(SortePoint.Radar, 3300, "Radar tronçon"))
        val tr = Trames.guidee(1, resteM = 24_000, devant = pres)
        val f = Frise.vue(tr, t0, t0, 92.0, Trames.UTC)!!
        val g = f.groupes.first()
        val v = Vignettes()
        assertNull(v.touchePoint(g.id, f, t0))
        val x = v.vue(f, tr, 92.0, t0, Trames.UTC)!!
        assertEquals("3 radars, 1 station", x.titre); assertEquals("entre 2,6 et 3,3 km", x.sousTitre); assertEquals(IconeFrise.Radar, x.icone)
        assertEquals(listOf("Radar fixe 90", "Radar feu", "Station A · 1,689 €", "Radar tronçon"), x.membres.map { it.nom })
        assertEquals(listOf("2,6 km", "2,9 km", "3 km", "3,3 km"), x.membres.map { it.distance })
        // Une ligne touchée : la vignette du point (la station demande ses prix).
        assertNotNull(v.touchePoint(x.membres[2].id, f, t0 + 500))
        assertEquals("Station A", v.vue(f, tr, 92.0, t0 + 500, Trames.UTC)!!.titre)
        // Le groupe touché deux fois : ouvert, puis fermé.
        val w = Vignettes(); w.touchePoint(g.id, f, t0); w.touchePoint(g.id, f, t0 + 100)
        assertNull(w.vue(f, tr, 92.0, t0 + 100, Trames.UTC))
    }
}
