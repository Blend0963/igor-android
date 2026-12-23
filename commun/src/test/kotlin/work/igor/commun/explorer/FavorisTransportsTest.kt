package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 161 : les transports favoris (une ligne dans un sens, à un arrêt) et la bande du widget. */
class FavorisTransportsTest {
    private val etoile = PointGeo(48.87380, 2.29500)
    private val gare = PointGeo(48.88000, 2.35500)
    private fun f(ligne: String, direction: String, mode: String = "Métro", p: PointGeo = etoile, arret: String = "Charles de Gaulle – Étoile") =
        FavoriTransport(arret, p.lat, p.lon, mode, ligne, direction, "#FFCE00", "")
    private val t0 = 1_766_336_400_000L
    private fun d(ligne: String, direction: String, min: Int, direct: Boolean = true, mode: String = "Métro") =
        Depart(mode, ligne, "#FFCE00", "#111111", direction, "", min, direct, 0, "", t0 + min * 60_000L)

    @Test fun `a favourite is one line in one direction at one stop`() {
        val l1 = Favoris.bascule(emptyList(), f("1", "La Défense"))
        assertEquals(Favoris.Bascule.AJOUTE, l1.second)
        // L'autre sens de la même ligne est un autre favori.
        val l2 = Favoris.bascule(l1.first, f("1", "Château de Vincennes"))
        assertEquals(2, l2.first.size)
        // Touchée encore, l'étoile retire (casse et accents de la direction ignorés).
        val l3 = Favoris.bascule(l2.first, f("1", "la defense"))
        assertEquals(Favoris.Bascule.RETIRE, l3.second)
        assertEquals(listOf("Château de Vincennes"), l3.first.map { it.direction })
        assertTrue(Favoris.contient(l2.first, etoile, "1", "LA DÉFENSE"))
        assertFalse(Favoris.contient(l2.first, gare, "1", "La Défense"))
    }

    @Test fun `twelve favourites at most`() {
        var l = emptyList<FavoriTransport>()
        repeat(Favoris.MAX) { l = Favoris.bascule(l, f("$it", "Nord")).first }
        val r = Favoris.bascule(l, f("99", "Sud"))
        assertEquals(Favoris.Bascule.PLEIN, r.second)
        assertEquals(12, r.first.size)
    }

    @Test fun `favourites are written and read back, doubtful entries dropped`() {
        val l = listOf(f("A", "Saint-Germain-en-Laye", "RER"), f("30", "Gare de l'Est", "Bus"))
        assertEquals(l, Favoris.lis(Favoris.ecris(l)))
        assertEquals(emptyList<FavoriTransport>(), Favoris.lis("pas du json"))
        assertEquals(emptyList<FavoriTransport>(), Favoris.lis(null))
        val douteux = """[{"arret":"X","lat":91,"lon":2,"mode":"Bus","ligne":"1","direction":"Y","couleur":"#fff"},
            {"arret":"X","lat":48,"lon":2,"mode":"Bus","ligne":"","direction":"Y","couleur":"#fff"},
            {"arret":"X","lat":48,"lon":2,"mode":"Bus","ligne":"2","direction":"Y","couleur":"#fff"}]"""
        assertEquals(listOf("2"), Favoris.lis(douteux).map { it.ligne })
    }

    @Test fun `favourites are grouped by stop for the settings`() {
        val l = listOf(f("A", "Saint-Germain", "RER"), f("92", "Porte de Champerret", "Bus", gare, "Gare Centre"), f("1", "La Défense"))
        val g = Favoris.parStation(l)
        assertEquals(listOf("Charles de Gaulle – Étoile", "Gare Centre"), g.map { it.first })
        assertEquals(listOf("A", "1"), g[0].second.map { it.ligne })
    }

    @Test fun `the metro gets a round badge, the RER and the tram a square one`() {
        assertFalse(f("1", "La Défense", "Métro").pastille().carree)
        assertTrue(f("T2", "Pont de Bezons", "Tramway").pastille().carree)
        assertFalse(f("A", "Cergy", "RER").pastille().carree) // le RER : rond aussi, comme la fiche (croquis 59)
    }

    @Test fun `only the nearest stop inside the zone is shown`() {
        val l = listOf(f("1", "La Défense"), f("92", "Porte de Champerret", "Bus", gare, "Gare Centre"))
        // À 180 m environ de l'Étoile (0,0016° de latitude).
        val ici = PointGeo(etoile.lat + 0.0016, etoile.lon)
        val s = ZoneFavoris.proche(ici, l, 400)
        assertNotNull(s)
        assertEquals("Charles de Gaulle – Étoile", s!!.arret)
        assertEquals("à 180 m", ZoneFavoris.distance(s.distanceM))
        // Plus petite zone : dehors.
        assertNull(ZoneFavoris.proche(ici, l, 150))
        // Loin de tout : rien.
        assertNull(ZoneFavoris.proche(PointGeo(45.0, 5.0), l, 600))
        // Les zones d'avant (250, 400, 600 m) passent à 1 km.
        assertEquals(1000, ZoneFavoris.rayon(400))
        // « Toujours » : la plus proche où que l'on soit, la première choisie quand la position manque.
        assertNotNull(ZoneFavoris.proche(PointGeo(45.0, 5.0), l, ZoneFavoris.TOUJOURS))
        assertEquals("Gare Centre", ZoneFavoris.proche(PointGeo(gare.lat + 0.1, gare.lon), l, ZoneFavoris.TOUJOURS)!!.arret)
        assertEquals(l[0].arret, ZoneFavoris.proche(null, l, ZoneFavoris.TOUJOURS)!!.arret)
        assertNull(ZoneFavoris.proche(null, l, 2000))
        assertEquals("", ZoneFavoris.distance(ZoneFavoris.INCONNUE)); assertEquals("à 1,4 km", ZoneFavoris.distance(1410)); assertEquals("à 1 km", ZoneFavoris.distance(1000))
        assertEquals(listOf("500 m", "1 km", "2 km", "Toujours"), ZoneFavoris.RAYONS.map(ZoneFavoris::nom))
        assertEquals(500, ZoneFavoris.rayon(500))
    }

    @Test fun `the band shows each favourite with its two next departures and whether they are live`() {
        val s = ZoneFavoris.StationProche("Charles de Gaulle – Étoile", etoile, 180,
            listOf(f("1", "La Défense"), f("A", "Saint-Germain-en-Laye", "RER"), f("30", "Gare de l'Est", "Bus")))
        val departs = listOf(
            d("1", "La Défense", 5), d("1", "La Défense", 1), d("1", "Château de Vincennes", 2),
            d("A", "Saint-Germain-en-Laye", 9, direct = false, mode = "RER"), d("A", "Saint-Germain-en-Laye", 2, direct = false, mode = "RER"),
            d("30", "Gare de l'Est", 6, mode = "Bus"), d("30", "Gare de l'Est", 21, direct = false, mode = "Bus"),
        )
        val b = BandeFavoris.de(s, departs, t0)!!
        // Le prochain départ d'abord, quelle que soit la ligne ; l'autre sens du 1 n'est pas un favori.
        assertEquals(listOf("1", "A", "30"), b.lignes.map { it.favori.ligne })
        assertEquals("1 min", b.lignes[0].premier.texte); assertTrue(b.lignes[0].premier.direct); assertTrue(b.lignes[0].premier.proche)
        assertEquals("5 min", b.lignes[0].suivant!!.texte)
        // Le RER sans le direct : dit comme tel.
        assertFalse(b.lignes[1].premier.direct)
        assertFalse(b.lignes[2].suivant!!.direct)
        assertTrue(b.direct)
        assertEquals(0, b.autres)
        assertEquals("à 180 m", b.distance)
    }

    @Test fun `des passages lus depuis plus de cinq minutes restent, sans se dire en direct`() {
        val s = ZoneFavoris.StationProche("Étoile", etoile, 180, listOf(f("1", "La Défense")))
        val b = BandeFavoris.de(s, listOf(d("1", "La Défense", 14)), t0 + 8 * 60_000L, frais = false)!!
        assertEquals(6, b.lignes[0].premier.minutes); assertFalse(b.direct); assertFalse(b.lignes[0].premier.direct)
    }

    @Test fun `no live time at all is said too`() {
        val s = ZoneFavoris.StationProche("Gare Centre", gare, 90, listOf(f("92", "Porte de Champerret", "Bus", gare)))
        val b = BandeFavoris.de(s, listOf(d("92", "Porte de Champerret", 12, direct = false, mode = "Bus")), t0)!!
        assertFalse(b.direct)
        assertNull(b.lignes[0].suivant)
    }

    @Test fun `three lines then the others are counted`() {
        val favs = listOf(f("A", "Marne"), f("1", "Vincennes"), f("6", "Nation"), f("92", "Champerret", "Bus"))
        val s = ZoneFavoris.StationProche("Étoile", etoile, 320, favs)
        val b = BandeFavoris.de(s, listOf(d("A", "Marne", 3), d("1", "Vincennes", 4), d("6", "Nation", 7), d("92", "Champerret", 12, mode = "Bus")), t0)!!
        assertEquals(3, b.lignes.size)
        assertEquals(1, b.autres)
        assertEquals("+ 1 autre : 92 · Champerret dans 12 min", b.autre)
        val favs5 = favs + f("2", "Nation")
        val b5 = BandeFavoris.de(s.copy(favoris = favs5), listOf(d("A", "Marne", 3), d("1", "Vincennes", 4), d("6", "Nation", 7),
            d("92", "Champerret", 12, mode = "Bus"), d("2", "Nation", 14)), t0)!!
        assertEquals("+ 2 autres", b5.autre)
    }

    @Test fun `nothing to show when no favourite has a departure, and departed ones are dropped`() {
        val s = ZoneFavoris.StationProche("Étoile", etoile, 100, listOf(f("1", "La Défense")))
        assertNull(BandeFavoris.de(s, emptyList(), t0))
        assertNull(BandeFavoris.de(s, listOf(d("6", "Nation", 3)), t0))
        // Cinq minutes plus tard, le passage de 1 min est parti, celui de 5 min est « à quai ».
        val b = BandeFavoris.de(s, listOf(d("1", "La Défense", 1), d("1", "La Défense", 5)), t0 + 5 * 60_000L)!!
        assertEquals("à quai", b.lignes[0].premier.texte)
        assertNull(b.lignes[0].suivant)
    }

    @Test fun `the direction may be a little longer at igor-geo`() {
        val s = ZoneFavoris.StationProche("Étoile", etoile, 100, listOf(f("A", "Saint-Germain-en-Laye", "RER")))
        val b = BandeFavoris.de(s, listOf(d("A", "Saint-Germain-en-Laye (RER)", 4, mode = "RER")), t0)
        assertNotNull(b)
    }

    @Test fun `the stop sheet keeps the two directions of a line together, with what a star needs`() {
        val l = listOf(d("1", "La Défense", 3), d("A", "Cergy", 2, mode = "RER"), d("1", "Château de Vincennes", 5), d("A", "Boissy", 7, mode = "RER"))
        val r = Gares.parLigne(Gares.rangees(l))
        assertEquals(listOf("1", "1", "A", "A"), r.map { it.ligne })
        assertEquals(listOf("La Défense", "Château de Vincennes", "Cergy", "Boissy"), r.map { it.direction })
        assertEquals("RER", r[2].mode)
    }

    /** Relecture : le widget redemande les passages comme la fiche (même mode envoyé à igor-geo). */
    @Test fun `the mode the sheet asked with is kept and sent back`() {
        val a = f("238", "Saint-Gratien", "Bus").copy(demande = "bus")
        val b = f("1", "La Défense").copy(demande = "")
        assertEquals(listOf("bus", ""), Favoris.lis(Favoris.ecris(listOf(a, b))).map { it.demande })
        assertEquals("bus", Favoris.demande(listOf(a, a.copy(direction = "Gare"))))
        assertNull(Favoris.demande(listOf(a, b)))
        assertNull(Favoris.demande(listOf(b)))
    }

    @Test fun `a departure more than an hour away is said at its time`() {
        val favs = listOf(f("A", "Marne"), f("1", "Vincennes"), f("6", "Nation"), f("92", "Champerret", "Bus"))
        val s = ZoneFavoris.StationProche("Étoile", etoile, 320, favs)
        val loin = Depart("Bus", "92", "#FFCE00", "", "Champerret", "18:30", 75, true, 0, "", t0 + 75 * 60_000L)
        val b = BandeFavoris.de(s, listOf(d("A", "Marne", 3), d("1", "Vincennes", 4), d("6", "Nation", 7), loin), t0)!!
        assertEquals("+ 1 autre : 92 · Champerret à 18:30", b.autre)
    }
}
