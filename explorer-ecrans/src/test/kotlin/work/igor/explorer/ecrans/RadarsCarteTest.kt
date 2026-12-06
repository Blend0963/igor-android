package work.igor.explorer.ecrans

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.Radar
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.RadarsCarte

/** Un trajet tout droit vers le nord, un point tous les 100 m ([PAS]) ; valeurs neutres, inventées. */
private const val LAT0 = 48.80
private const val LON = 2.30
private const val PAS = 0.0008993

private fun pt(i: Double, decale: Double = 0.0) = PointGeo(LAT0 + i * PAS, LON + decale)

private fun itineraire(points: Int): Itineraire {
    val pts = (0 until points).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
    val t = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":${(points - 1) * 100},"duration":600,"mode":"car","steps":[]}]}"""
    return Lecture.itineraires(Json.parseToJsonElement(t)).routes.single()
}

class RadarsCarteTest {
    /** 200 km de route tout droit. */
    private val long = Parcours(itineraire(2001))

    @Test fun `the radars have their own layer, drawn at every zoom`() {
        // Plus de couche partagée avec les incidents (qui la remplaçaient), plus de zoom minimal.
        assertTrue(Couche.RADARS != Couche.ALERTES)
        assertNull(Couche.RADARS.zoomMin)
        // Au-dessus des incidents, sous la voiture garée, le lieu choisi et la destination.
        assertTrue(Couche.RADARS.ordinal > Couche.ALERTES.ordinal)
        assertTrue(Couche.RADARS.ordinal < Couche.VOITURE.ordinal)
    }

    @Test fun `every radar of the route is kept, however far and however many`() {
        // 150 radars, un par kilomètre jusqu'à 150 km : bien plus que les 30 ou 60 d'avant.
        val radars = (1..150).map { Radar("t$it", pt(it * 10.0), "Radar fixe", false) }
        val places = RadarsCarte.places(long, radars, emptyList())
        assertEquals(150, places.size)
        val points = RadarsCarte.points(places, 0.0)
        assertEquals(150, points.size)
        assertEquals(radars.map { it.id }.toSet(), points.map { it.id }.toSet())
        assertTrue(points.all { it.picto == "cctv" && it.couleur == PaletteExplorer.AMBRE && it.zoomMin == null })
    }

    @Test fun `the radars around are kept only when they are on the route`() {
        val trajet = listOf(Radar("t0", pt(50.0), "Radar fixe", false))
        val autour = listOf(
            Radar("fr1", pt(80.0, decale = 0.0002), "Radar tronçon", false),   // 15 m de la route : dessus
            Radar("fr2", pt(90.0, decale = 0.003), "Radar fixe", false),       // 220 m : une autre route
        )
        val ids = RadarsCarte.places(long, trajet, autour).map { it.radar.id }
        assertEquals(listOf("t0", "fr1"), ids)
    }

    @Test fun `a radar of the route given by the site is kept even a little off the drawn line`() {
        // Le site les prend à 40 m d'une trace simplifiée : ils sont du parcours, même à 60 m de la trace détaillée.
        val trajet = listOf(Radar("t0", pt(50.0, decale = 0.0008), "Radar fixe", false))
        assertEquals(listOf("t0"), RadarsCarte.places(long, trajet, emptyList()).map { it.radar.id })
    }

    @Test fun `the same radar twice (along the route and around) is drawn once`() {
        val trajet = listOf(Radar("t0", PointGeo(48.85, LON), "Radar fixe", false))
        val autour = listOf(Radar("fr9", PointGeo(48.850004, LON), "Radar fixe", false))
        assertEquals(listOf("t0"), RadarsCarte.places(long, trajet, autour).map { it.radar.id })
    }

    @Test fun `the nearest ahead comes first and on top, then the next ones, the passed ones last`() {
        val radars = listOf(
            Radar("passe", pt(10.0), "Radar fixe", false),
            Radar("loin", pt(90.0), "Radar fixe", false),
            Radar("proche", pt(31.0), "Radar fixe", false),
            Radar("milieu", pt(60.0), "Radar fixe", false),
            Radar("passe2", pt(25.0), "Radar fixe", false),
        )
        val points = RadarsCarte.points(RadarsCarte.places(long, radars, emptyList()), 3000.0)
        assertEquals(listOf("proche", "milieu", "loin", "passe2", "passe"), points.map { it.id })
        // La priorité décroît : le plus proche devant est dessiné par-dessus les autres quand ils se touchent.
        val p = points.map { it.priorite!! }
        assertEquals(p.sortedDescending(), p)
        assertEquals(p.toSet().size, p.size)
    }

    @Test fun `a radar just reached still counts as ahead`() {
        val radars = listOf(Radar("la", pt(30.0), "Radar fixe", false), Radar("apres", pt(40.0), "Radar fixe", false))
        assertEquals("la", RadarsCarte.points(RadarsCarte.places(long, radars, emptyList()), 3010.0).first().id)
        assertEquals("apres", RadarsCarte.points(RadarsCarte.places(long, radars, emptyList()), 3100.0).first().id)
    }

    @Test fun `a sane ceiling, the ones ahead kept first`() {
        val radars = (1..(RadarsCarte.MAX + 50)).map { Radar("t$it", pt(it * 3.0), "Radar fixe", false) }
        val points = RadarsCarte.points(RadarsCarte.places(long, radars, emptyList()), 150.0 * 100)
        assertEquals(RadarsCarte.MAX, points.size)
        assertEquals("t50", points.first().id)
        assertTrue(RadarsCarte.MAX >= 400)
    }

    @Test fun `no route, no radar`() {
        assertTrue(RadarsCarte.points(emptyList(), 0.0).isEmpty())
        assertTrue(RadarsCarte.places(long, emptyList(), emptyList()).isEmpty())
    }
}
