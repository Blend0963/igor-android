package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo

/** Les itinéraires en transports (croquis 122) : la lecture d'igor-geo 0.85, la liste, la frise, le dessin sur la carte. */
class ItineraireTransportsTest {
    private val routes = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option(), TrajetExemple.BUS)).routes
    private val d: DetailTransports = routes[0].transports!!

    // --- la lecture ---
    @Test fun `each leg comes with its line, its colour, its direction, its stops and its own trace`() {
        assertEquals(2, routes.size)
        assertEquals(7, d.etapes.size)
        val m7 = d.etapes[1]
        assertFalse(m7.aPied)
        assertEquals("7", m7.ligne)
        assertEquals("métro", m7.sorte)
        assertEquals("#F3A4BA", m7.couleur)
        assertEquals("#000000", m7.couleurTexte)
        assertEquals("Mairie d'Ivry", m7.direction)
        assertEquals("Porte de la Villette", m7.depart.nom)
        assertEquals("1", m7.depart.quai)
        assertEquals("14:06", m7.depart.heure)
        assertEquals(listOf("Crimée", "Riquet", "Stalingrad", "Louis Blanc"), m7.intermediaires.map { it.nom })
        assertEquals("", m7.intermediaires[3].heure)
        assertEquals(5, m7.arrets)
        assertEquals(PointGeo(48.8977, 2.3858), m7.trace.first())
        assertEquals(PointGeo(48.8762, 2.3584), m7.trace.last())
        assertEquals(660.0, m7.dureeS, 0.0)
        assertTrue(d.etapes[0].aPied)
        assertEquals(320.0, d.etapes[0].distanceM, 0.0)
    }

    @Test fun `the option summary - times, door to door, transfers, walking, lines`() {
        assertEquals("14:02", d.dep)
        assertEquals("14:44", d.arr)
        assertEquals(2520.0, d.trajetS!!, 0.0)
        assertEquals(2, d.correspondances)
        assertEquals(17, d.marcheMin)
        assertEquals(listOf("7", "E", "A"), d.lignes.map { it.ligne })
        // L'ancien champ « legs » reste lu comme avant (libellé « métro M7 · RER RER E… »).
        assertEquals(7, routes[0].correspondances.size)
    }

    @Test fun `an old igor-geo without the new fields - no detail, the display of before`() {
        val r = Lecture.itineraires(TrajetExemple.ANCIENNE).routes.single()
        assertNull(r.transports)
        assertEquals(2, r.correspondances.size)
        assertEquals(3, r.trace.size)
    }

    @Test fun `a missing summary is rebuilt from the legs, a stop without position stays without position`() {
        val sansResume = TrajetExemple.option().replace("\"transfers\":2,", "").replace("\"walk_min\":17,", "").replace("\"lines\":[", "\"x\":[")
            .replace("\"lat\":48.8813,\"lon\":2.3646", "\"lat\":null,\"lon\":null")
        val e = Lecture.itineraires(TrajetExemple.reponse(sansResume)).routes[0].transports!!
        assertEquals(2, e.correspondances)
        assertEquals(17, e.marcheMin)
        assertEquals(listOf("7", "E", "A"), e.lignes.map { it.ligne })
        assertNull(e.etapes[1].intermediaires[3].position)
    }

    @Test fun `a strange colour is not drawn - the colour of its mode instead`() {
        val bizarre = TrajetExemple.option().replace("\"#F3A4BA\",\"text_color\":\"#000000\",\"color_source\"", "\"rose\",\"text_color\":\"\",\"color_source\"")
        val e = Lecture.itineraires(TrajetExemple.reponse(bizarre)).routes[0].transports!!
        assertEquals(Gares.couleurEpingle("subway"), ItineraireTransports.couleur(e.etapes[1]))
        assertEquals(Gares.texteSur(Gares.couleurEpingle("subway")), ItineraireTransports.pastille(e.etapes[1]).couleurTexte)
    }

    // --- la liste des options ---
    @Test fun `the chain of an option - walking minutes and the lines in their colours`() {
        val m = ItineraireTransports.maillons(d)
        assertEquals(
            listOf("à pied 4", "7", "à pied 3", "E", "à pied 4", "A", "à pied 6"),
            m.map { when (it) { is Maillon.Marche -> "à pied ${it.minutes}"; is Maillon.Ligne -> it.pastille.texte } },
        )
        val sept = (m[1] as Maillon.Ligne).pastille
        assertEquals("#F3A4BA", sept.couleur); assertEquals("#000000", sept.couleurTexte); assertFalse(sept.carree)
        assertTrue((m[3] as Maillon.Ligne).pastille.carree)
    }

    @Test fun `the texts of an option - times, duration, walking and transfers, first departure`() {
        assertEquals("14:02 → 14:44", ItineraireTransports.horaires(d))
        assertEquals("42 min", ItineraireTransports.duree(d, routes[0]))
        assertEquals("17 min de marche · 2 correspondances · métro 7 à 14:06", ItineraireTransports.resume(d))
        val bus = routes[1].transports!!
        assertEquals("11 min de marche · sans correspondance · bus 56 à 14:06", ItineraireTransports.resume(bus))
        assertEquals("métro 7", ItineraireTransports.nomLigne(d.etapes[1]))
        assertEquals("RER E", ItineraireTransports.nomLigne(d.etapes[3]))
    }

    // --- la frise ---
    @Test fun `the timeline - where to board, the direction, where to get off, the transfers on foot`() {
        val f = ItineraireTransports.frise(d, "Travail", "12 rue de Rivoli")
        assertEquals(8, f.size)
        assertEquals(listOf("Votre position", "Porte de la Villette", "Gare de l'Est · descendez", "Magenta", "Haussmann-Saint-Lazare · descendez", "Auber",
            "Gare de Lyon · descendez", "Travail"), f.map { it.titre })
        assertEquals(listOf("14:02", "14:06", "14:17", "14:20", "14:24", "14:31", "14:38", "14:44"), f.map { it.heure })
        assertEquals("À pied 4 min · 320 m", f[0].detail)
        assertTrue(f[0].troncon!!.pointille)
        assertEquals("Direction Mairie d'Ivry · quai 1", f[1].detail)
        assertEquals("7", f[1].pastille!!.texte)
        assertEquals("#F3A4BA", f[1].troncon!!.couleur)
        assertEquals("5 arrêts · 11 min", f[1].troncon!!.resume)
        assertEquals(listOf("Crimée", "Riquet", "Stalingrad", "Louis Blanc"), f[1].troncon!!.arrets.map { it.nom })
        assertEquals("Correspondance à pied 3 min vers le RER E", f[2].detail)
        assertEquals("Direction Haussmann-Saint-Lazare · voie 2", f[3].detail)
        assertEquals("1 arrêt · 4 min", f[3].troncon!!.resume)
        assertEquals("2 arrêts · 7 min", f[5].troncon!!.resume)
        assertEquals("Puis à pied 6 min · 450 m", f[6].detail)
        assertEquals("12 rue de Rivoli", f[7].detail)
        assertNull(f[7].troncon)
        // Le rond de chaque arrêt : la couleur de la ligne prise, ou de celle d'où l'on descend.
        assertEquals("#F3A4BA", f[2].couleur)
        assertNull(f[0].couleur)
    }

    @Test fun `a transfer on the same platform - one stop, change of line`() {
        val e = TrajetExemple.ETAPES
        val direct = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option(listOf(e[0], e[5], e[5].replace("\"Auber\"", "\"Gare de Lyon\"")
            .replace("48.8728", "48.8443").replace("2.3298", "2.3730"))))).routes[0].transports!!
        val f = ItineraireTransports.frise(direct, "Travail", "")
        assertEquals("Gare de Lyon", f[2].titre)
        assertTrue(f[2].detail, f[2].detail.startsWith("Correspondance · direction Boissy-Saint-Léger"))
    }

    // --- la carte ---
    @Test fun `on the map - each leg in the colour of its line, the walk dotted, a border for day and night`() {
        val jour = ItineraireTransports.traits(d, sombre = false)
        assertEquals(7, jour.size)
        assertTrue(jour[0].pointille)
        assertEquals(ItineraireTransports.MARCHE_JOUR, jour[0].couleur)
        assertNull(jour[0].lisere)
        assertFalse(jour[1].pointille)
        assertEquals("#F3A4BA", jour[1].couleur)
        assertEquals(ItineraireTransports.LISERE_JOUR, jour[1].lisere)
        assertEquals("#E3051C", jour[5].couleur)
        val nuit = ItineraireTransports.traits(d, sombre = true)
        assertEquals(ItineraireTransports.LISERE_NUIT, nuit[1].lisere)
        assertEquals(ItineraireTransports.MARCHE_NUIT, nuit[0].couleur)
    }

    @Test fun `on the map - the stations crossed and the transfers in station pins, named where one boards or gets off`() {
        val a = ItineraireTransports.arrets(d)
        assertEquals(listOf("Porte de la Villette", "Gare de l'Est", "Magenta", "Haussmann-Saint-Lazare", "Auber", "Gare de Lyon"),
            a.filter { it.principal }.map { it.titre })
        assertEquals(5, a.count { !it.principal })
        assertTrue(a.filter { !it.principal }.all { it.titre == null })
        assertEquals("subway", a.first { it.titre == "Porte de la Villette" }.mode)
        assertEquals("train", a.first { it.titre == "Magenta" }.mode)
        assertEquals(a.size, a.map { it.id }.toSet().size)
        // Un arrêt sans position n'est pas dessiné.
        val sans = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option().replace("\"lat\":48.8813,\"lon\":2.3646", "\"lat\":null,\"lon\":null"))).routes[0].transports!!
        assertEquals(4, ItineraireTransports.arrets(sans).count { !it.principal })
    }

    @Test fun `the camera frames the whole trip`() {
        val c = ItineraireTransports.cadre(d)
        assertNotNull(c.firstOrNull { it == PointGeo(48.8985, 2.3925) })
        assertNotNull(c.firstOrNull { it == PointGeo(48.8456, 2.37) })
    }

    @Test fun `the modes of HERE become the pins of the map`() {
        assertEquals("subway", ItineraireTransports.modeArret("subway"))
        assertEquals("tram", ItineraireTransports.modeArret("lightRail"))
        assertEquals("tram", ItineraireTransports.modeArret("tram"))
        assertEquals("bus", ItineraireTransports.modeArret("bus"))
        assertEquals("bus", ItineraireTransports.modeArret("busRapid"))
        assertEquals("train", ItineraireTransports.modeArret("cityTrain"))
        assertEquals("train", ItineraireTransports.modeArret("regionalTrain"))
    }

    // --- les petites choses (relecture, mineurs) ---

    @Test fun `a platform in letters keeps its capital`() {
        assertEquals("quai 1", ItineraireTransports.quai("1"))
        assertEquals("quai A", ItineraireTransports.quai("A"))
        assertEquals("quai B12", ItineraireTransports.quai("B12"))
        assertEquals("voie 2", ItineraireTransports.quai("Voie 2"))
        assertEquals("quai 3", ItineraireTransports.quai("Quai 3"))
    }

    @Test fun `empty times are rebuilt from the legs, and no walking says so`() {
        val o = TrajetExemple.option().replace("\"dep\":\"14:02\",\"arr\":\"14:44\"", "\"dep\":\"\",\"arr\":\"\"").replace("\"walk_min\":17", "\"walk_min\":0")
        val v = Lecture.itineraires(TrajetExemple.reponse(o)).routes[0].transports!!
        assertEquals("14:02 → 14:44", ItineraireTransports.horaires(v))
        assertTrue(ItineraireTransports.resume(v), ItineraireTransports.resume(v).startsWith("sans marche · "))
    }
}
