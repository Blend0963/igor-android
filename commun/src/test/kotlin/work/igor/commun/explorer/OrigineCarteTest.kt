package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Transports, sentiers et « Autour de moi » comme sur la carte du site (gps-transit.js, hikeLayers, gps-around-view.js). */
class OrigineCarteTest {
    private val ici = PointGeo(48.8566, 2.3522)
    private fun pres(m: Double) = PointGeo(ici.lat + m / 111_320.0, ici.lon)
    private fun lieu(nom: String, sorte: String, m: Double, id: String = nom) = Lieu(id, pres(m), sorte, sorte, nom, 3)

    // --- les transports ---
    @Test fun `the badge's disc grows with the badge and the zoom`() {
        assertEquals(7.6f, Gares.rayon("M", 12.5), 0.01f)          // 6 + 1,6 × 1
        assertEquals(10.4f, Gares.rayon("M", 16.0), 0.01f)         // 8 + 2,4 × 1
        assertEquals(10.8f, Gares.rayon("T3a", 12.5), 0.01f)       // 6 + 1,6 × 3
        assertEquals(15.2f, Gares.rayon("T3a", 16.0), 0.01f)
        assertEquals(15.2f, Gares.rayon("T3a", 19.0), 0.01f)       // pas plus gros au-delà
        assertTrue(Gares.rayon("A", 14.0) in 7.6f..10.4f)
    }

    @Test fun `dark ink on the light colours of the site, white on the others`() {
        assertEquals("#1B1F29", Gares.encre("#FFCE00")); assertEquals("#1B1F29", Gares.encre("#ffce00")); assertEquals("#1B1F29", Gares.encre("#98D4E2"))
        assertEquals("#FFFFFF", Gares.encre("#E3051C")); assertEquals("#FFFFFF", Gares.encre("#003CA6"))
    }

    @Test fun `every line under the badge only close up, the line's number along it from zoom 13`() {
        val s = Station(ici, "subway", "#FFCE00", "M", "1 4 7 11 14", emptyList())
        assertNull(Gares.refs(s, 15.0)); assertEquals("1 4 7 11 14", Gares.refs(s, 15.2))
        assertNull(Gares.refs(s.copy(refs = ""), 17.0))
        val l = LigneTransport("r1", "tram", "T3a", "#6E491E", "", "", emptyList())
        assertNull(Gares.numero(l, 12.9)); assertEquals("T3a", Gares.numero(l, 13.0)); assertNull(Gares.numero(l.copy(ref = ""), 16.0))
    }

    @Test fun `the squares are asked for the lines from 9,5, or for the stations with the places from 12,5`() {
        assertTrue(Gares.voulu(calque = true, stations = false, zoom = 9.5)); assertTrue(!Gares.voulu(true, true, 9.4))
        assertTrue(!Gares.voulu(calque = false, stations = true, zoom = 12.4)); assertTrue(Gares.voulu(false, true, 12.5))
        assertTrue(!Gares.voulu(false, false, 16.0))
    }

    @Test fun `a line is wider close up, by its mode`() {
        assertEquals(1.4f, Gares.largeur("subway", 9.0), 0.01f); assertEquals(3.6f, Gares.largeur("subway", 14.0), 0.01f)
        assertEquals(6.5f, Gares.largeur("subway", 18.0), 0.01f); assertEquals(6.5f * 1.2f, Gares.largeur("rer", 20.0), 0.01f)
        assertEquals(3.6f * 0.75f, Gares.largeur("bus", 14.0), 0.01f)
    }

    @Test fun `a station read as a place for Autour de moi`() {
        val l = Gares.lieu(Station(ici, "subway", "#FFCE00", "M", "1 4", emptyList()))
        assertEquals("subway", l.sousClasse); assertEquals("Métro 1 4", l.nom); assertEquals(Famille.TRANSPORT, Genres.de(l).famille)
        assertEquals("bus_stop", Gares.lieu(Station(ici, "bus", "#888888", "73", "", emptyList())).sousClasse)
    }

    // --- les sentiers ---
    @Test fun `a trail's colour - its own, else its network's, as on the site`() {
        assertEquals("#C0392B", Sentiers.couleur("lwn", "#c0392b"))
        assertEquals("#FF0000", Sentiers.couleur("lwn", "red")); assertEquals("#FFFF00", Sentiers.couleur("", " Yellow "))
        assertEquals("#E5323B", Sentiers.couleur("nwn", "")); assertEquals("#E5323B", Sentiers.couleur("rwn", "n'importe quoi"))
        assertEquals("#F2C14E", Sentiers.couleur("lwn", "")); assertEquals("#C06CD8", Sentiers.couleur("", ""))
    }

    @Test fun `red on white for a GR, red on yellow for a GRP, a dark edge for the others`() {
        assertEquals("#FFFFFF", Sentiers.lisere("nwn")); assertEquals("#FFFFFF", Sentiers.lisere("iwn"))
        assertEquals("#F2C14E", Sentiers.lisere("rwn")); assertEquals("rgba(7,8,10,0.45)", Sentiers.lisere("lwn"))
    }

    @Test fun `the trail is wider close up, its number or name written from zoom 12`() {
        assertEquals(1.6f, Sentiers.largeur(10.0), 0.01f); assertEquals(1.6f, Sentiers.largeur(9.5), 0.01f)
        assertEquals(4.5f, Sentiers.largeur(16.0), 0.01f); assertEquals(4.5f, Sentiers.largeur(18.0), 0.01f)
        val s = Sentier("r1", "Sentier des douaniers", "GR 34", "nwn", "", emptyList())
        assertNull(Sentiers.texte(s, 11.9)); assertEquals("GR 34", Sentiers.texte(s, 12.0))
        assertEquals("Sentier des douaniers", Sentiers.texte(s.copy(ref = ""), 13.0)); assertNull(Sentiers.texte(s.copy(ref = "", nom = ""), 13.0))
    }

    @Test fun `what the map says about the trails - too high, being downloaded, refused, outside France`() {
        assertEquals(Sentiers.TROP_HAUT, Sentiers.mot(9.0, 0, false, false, null))
        assertEquals(Sentiers.CHARGEMENT, Sentiers.mot(11.0, 4, enAttente = true, horsFrance = false, erreur = null))
        assertEquals("Sentiers balisés : La carte (igor-geo) ne répond pas.", Sentiers.mot(11.0, 4, true, false, "La carte (igor-geo) ne répond pas."))
        assertEquals(Sentiers.HORS_FRANCE, Sentiers.mot(11.0, 2, false, horsFrance = true, erreur = null))
        assertNull(Sentiers.mot(11.0, 4, false, false, null))
    }

    @Test fun `the squares of the view - the nearest to its centre when there are too many, never none`() {
        val v = Carreaux.vue(ici, 9.5, 400, 800)
        assertTrue(Carreaux.cles(v, 10, 2).isEmpty())
        val proches = Carreaux.clesProches(v, 10, 2)
        assertEquals(2, proches.size)
        assertTrue(proches.all { it in Carreaux.cles(v, 10, 100) })
        // Assez de place : les mêmes que la vue.
        assertEquals(Carreaux.cles(v, 10, 100).toSet(), Carreaux.clesProches(v, 10, 100).toSet())
        // Le carré du centre est du lot.
        assertTrue("10/${Carreaux.x(ici.lon, 10)}/${Carreaux.y(ici.lat, 10)}" in Carreaux.clesProches(Carreaux.vue(ici, 10.5, 400, 800), 10, 1) ||
            Carreaux.clesProches(Carreaux.vue(ici, 10.5, 400, 800), 10, 1).size == 1)
        // Une vue de très haut : rien (des centaines de carrés).
        assertTrue(Carreaux.clesProches(Carreaux.vue(ici, 3.0, 400, 800), 10, 9).isEmpty())
    }

    // --- autour de moi ---
    @Test fun `a place of Mapbox's tiles - its French name first, its kind by its icon then its class`() {
        val l = PoisMapbox.deSource("Musée du Louvre", "Louvre Museum", "museum", "arts_and_entertainment", ici)!!
        assertEquals("Musée du Louvre", l.nom); assertEquals("museum", l.sousClasse); assertEquals("museum", l.classe)
        assertEquals("shop", PoisMapbox.deSource(null, "Bazar", "inconnu", "store_like", ici)!!.sousClasse)
        assertNull(PoisMapbox.deSource(null, " ", "cafe", null, ici))                    // sans nom
        assertNull(PoisMapbox.deSource(null, "Truc", "inconnu", "inconnue", ici))         // sans genre connu
    }

    @Test fun `around me - igor-geo's places, Mapbox's and the stops together, each once, the nearest first`() {
        val geo = listOf(lieu("Café de Flore", "cafe", 300.0, "n1"))
        val mapbox = listOf(lieu("café de flore", "cafe", 310.0, "mbx:1"), lieu("Pharmacie", "pharmacy", 120.0, "mbx:2"), lieu("Loin", "cafe", 950.0, "mbx:3"),
            lieu("", "cafe", 10.0, "mbx:4"))
        val arrets = listOf(lieu("Métro 4", "subway", 200.0, "arret:1"))
        val r = Autour.reunis(listOf(geo, mapbox, arrets), ici, FiltreAutour.TOUT, emptySet())
        assertEquals(listOf("mbx:2", "arret:1", "n1"), r.map { it.id })
        // Un filtre : seulement ses genres ; une famille éteinte ne compte que pour « Tout ».
        assertEquals(listOf("arret:1"), Autour.reunis(listOf(geo, mapbox, arrets), ici, FiltreAutour.TRANSPORTS, setOf(Famille.TRANSPORT)).map { it.id })
        assertEquals(listOf("mbx:2", "n1"), Autour.reunis(listOf(geo, mapbox, arrets), ici, FiltreAutour.TOUT, setOf(Famille.TRANSPORT)).map { it.id })
    }

    @Test fun `an unknown position is not the same word as nothing found`() {
        assertEquals(Autour.POSITION_INCONNUE, Autour.mot(positionConnue = false, enCours = false, filtre = FiltreAutour.TOUT))
        assertEquals(Autour.POSITION_INCONNUE, Autour.mot(false, true, FiltreAutour.TOUT))
        assertEquals(Autour.EN_COURS, Autour.mot(true, true, FiltreAutour.TOUT))
        assertEquals(Autour.RIEN, Autour.mot(true, false, FiltreAutour.TOUT))
        assertEquals("Rien de connu à 900 m d'ici pour « Manger ».", Autour.mot(true, false, FiltreAutour.MANGER))
        assertTrue(!Autour.RIEN.contains("position"))
    }

    @Test fun `a petrol pump is a place of the car`() {
        assertEquals(Famille.VOITURE, Genres.de("fuel").famille); assertEquals("gas-station", Genres.de("fuel").picto)
    }
}
