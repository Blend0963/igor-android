package work.igor.voiture.ecrans.route

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.explorer.PointGeo
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.voiture.ecrans.EtatEcrans
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.JeuRoute

/** La fenêtre « Trajet » (croquis 248) : la bande, les pauses, les mots. */
class SurLeTrajetAutoradioTest {
    companion object {
        fun lieu(nom: String, km: Double, ouvert: Boolean? = true, detour: Double = 0.0, autoroute: Boolean = false, ouvreA: String? = null, prix: Map<String, Double> = emptyMap(), genre: GenreLeLong = GenreLeLong.CARBURANT, aire: String? = null) =
            LieuLeLong("$nom$genre", genre, nom, "", PointGeo(45.0 + km / 100, 4.8), km, 0.0, detour, autoroute, aire, null, ouvert, null, ouvreA, prix)
        private fun gaz(p: Double) = mapOf("gazole" to p)
        val STATIONS = listOf(
            lieu("Aire des Tilleuls", 12.0, autoroute = true, prix = gaz(1.789)), lieu("Station des Tilleuls", 18.0, detour = 2.0, prix = gaz(1.729)),
            lieu("Station du Rond-Point", 27.4, detour = 4.2, prix = gaz(1.689)), lieu("Relais du Col", 40.0, null, detour = 6.0, prix = gaz(1.705)),
            lieu("Station des Vignes", 61.0, false, detour = 6.0, ouvreA = "06:00", prix = gaz(1.664)),
        )
        val COMMERCES = listOf(
            lieu("Aire des Ormes", 48.0, autoroute = true, genre = GenreLeLong.AIRES, aire = "Aire des Ormes"), lieu("Café des Ormes", 48.1, autoroute = true, genre = GenreLeLong.CAFES, aire = "Aire des Ormes"),
            lieu("Toilettes", 48.1, autoroute = true, genre = GenreLeLong.TOILETTES, aire = "Aire des Ormes"),
            lieu("Le Fournil de Val-Songe", 71.0, detour = 4.0, genre = GenreLeLong.BOULANGERIES), lieu("Café de la Place", 71.2, null, detour = 4.0, genre = GenreLeLong.CAFES),
            lieu("Resto A", 71.3, detour = 4.0, genre = GenreLeLong.RESTOS), lieu("Resto B", 71.3, detour = 4.0, genre = GenreLeLong.RESTOS), lieu("Resto C", 71.4, detour = 5.0, genre = GenreLeLong.RESTOS),
        )
        /** Le trajet du croquis : 186 km, un accident, deux aires, un péage, une étape. */
        val TRAJET = VueTrajet("Bureau", 186_000, 112 * 60, Jeu.MAINTENANT + 112 * 60_000L, listOf(
            PointDevant(SortePoint.Radar, 900, "Radar fixe 90"),
            PointDevant(SortePoint.Alerte, 1_800, "Accident", long = 2_000, sorte = "accident", id = "x", retardMin = 14),
            PointDevant(SortePoint.Aire, 12_000, "Aire des Tilleuls", prix = 1.789, lat = 48.0, lon = 2.0, restos = 2, cafe = "h24", toilettes = true, autoroute = true),
            PointDevant(SortePoint.Peage, 31_000, "Gare de Valombre", prix = 8.4),
            PointDevant(SortePoint.Etape, 96_000, "Pharmacie du Parc"),
        ))
    }

    private val pauses = ReglesTrajet.pauses(TRAJET, STATIONS + COMMERCES, "gazole", Jeu.MAINTENANT)

    @Test fun `three stops, spaced, the rest areas first, what each one offers`() {
        assertEquals(listOf("Aire des Tilleuls", "Aire des Ormes", "Le Fournil de Val-Songe"), pauses.map { it.nom })
        assertEquals(listOf("sur l'autoroute", "sur l'autoroute", "détour 4 min"), pauses.map { it.ou })
        assertEquals(listOf("1,789 €", "2", "24 h/24", "sur place"), pauses[0].services.map { it.texte })
        assertEquals(listOf("café", "sur place"), pauses[1].services.map { it.texte })
        assertEquals(listOf("ouverte", "3", "café"), pauses[2].services.map { it.texte })
        // Huit minutes à l'allure du téléphone (112 min pour 186 km).
        assertEquals(listOf(7, 29, 43), pauses.map { it.min })
        assertEquals(GesteTrajet.Etape(48.0, 2.0, "Aire des Tilleuls"), pauses[0].etape)
    }

    @Test fun `closed places do not count, a lone pump is no stop, nothing past the arrival`() {
        assertTrue(ReglesTrajet.pauses(TRAJET.copy(points = emptyList()), listOf(lieu("Pompe", 20.0)), "gazole", 0).isEmpty())
        val ferme = listOf(lieu("Pain", 20.0, false, genre = GenreLeLong.BOULANGERIES), lieu("Café", 20.1, false, genre = GenreLeLong.CAFES))
        assertTrue(ReglesTrajet.pauses(TRAJET.copy(points = emptyList()), ferme, "gazole", 0).isEmpty())
        assertEquals(1, ReglesTrajet.pauses(TRAJET.copy(resteM = 30_000), STATIONS + COMMERCES, "gazole", 0).size)
        // Sans réponse du cœur, l'aire de la trame est déjà là.
        assertEquals(listOf("Aire des Tilleuls"), ReglesTrajet.pauses(TRAJET, emptyList(), "gazole", 0).map { it.nom })
    }

    @Test fun `many shops downtown never throw`() {
        val ville = (0..59).map { lieu("L$it", 0.3 + it * 0.2, genre = GenreLeLong.entries[it % 7], autoroute = it % 5 == 0) }
        assertTrue(ReglesTrajet.pauses(TRAJET, ville, "gazole", 0).size in 1..3)
        assertTrue(ReglesTrajet.pauses(null, ville, "gazole", 0).size in 1..3)
    }

    @Test fun `the band, in order, no token over another, the far rest area added`() {
        val b = ReglesTrajet.bande(TRAJET, pauses)
        assertEquals(listOf("1,8 km", "12 km", "31 km", "48 km", "96 km"), b.map { it.dessus })
        assertEquals(listOf("+14 min", "aire", "8,40 €", "aire", "étape"), b.map { it.dessous })
        assertTrue(b.zipWithNext().all { (x, y) -> y.x - x.x >= 0.1249 } && b.first().x >= 0.1249 && b.last().x <= 0.8751)
        assertTrue(b[0].fin!! > b[0].x && b[0].fin!! < b[1].x)
        // Tout tient aussi quand tout est à la fin, et sur un trajet fini.
        val fin = ReglesTrajet.bande(TRAJET.copy(points = List(9) { PointDevant(SortePoint.Aire, 185_000 + it, "A$it") }))
        assertEquals(5, fin.size); assertTrue(fin.zipWithNext().all { (x, y) -> y.x - x.x >= 0.1249 } && fin.last().x <= 0.8751)
        ReglesTrajet.bande(TRAJET.copy(resteM = 0))
    }

    @Test fun `the tolls left, silent when a price is missing`() {
        assertEquals("8,40 €", ReglesTrajet.peage(TRAJET))
        assertEquals("", ReglesTrajet.peage(TRAJET.copy(points = emptyList())))
        assertEquals("", ReglesTrajet.peage(TRAJET.copy(points = TRAJET.points + PointDevant(SortePoint.Peage, 50_000, "B"))))
        assertEquals("≈ 10,40 €", ReglesTrajet.peage(TRAJET.copy(points = TRAJET.points + PointDevant(SortePoint.Peage, 50_000, "B", prix = 2.0, estime = true))))
    }

    @Test fun `only a guidance of the phone gives the trip`() {
        assertNull(VueTrajet.de(null)); assertNull(VueTrajet.de(JeuRoute.ITINERAIRES))
        assertEquals("Bureau", VueTrajet.de(JeuRoute.GUIDEE)!!.destination)
        assertEquals(27_000, JeuRoute.route(JeuRoute.GUIDEE).trajet!!.resteM)
    }

    private class Faux(val r: (List<String>) -> ReponseGeo<List<LieuLeLong>>) : ChercheurLieux {
        val demandes = mutableListOf<List<String>>()
        override suspend fun lieux(texte: String) = ReponseGeo.Ok(emptyList<LieuTrouve>())
        override suspend fun stations(carburant: Carburant) = ReponseGeo.Ok(PrixStations(emptyList(), null))
        override suspend fun leLong(genres: List<String>): ReponseGeo<List<LieuLeLong>> { demandes += genres; return r(genres) }
    }

    @Test fun `two searches, one failing keeps the other`() = runBlocking {
        val e = EtatSurLeTrajetAutoradio()
        val f = Faux { if ("aires" in it) ReponseGeo.Ok(STATIONS) else ReponseGeo.Refus(ReglesSurLeTrajet.INDISPONIBLE) }
        e.charge(f)
        assertEquals(2, f.demandes.size); assertTrue(f.demandes.all { it.size <= 4 && it.all { k -> GenreLeLong.de(k) != null } })
        assertEquals(STATIONS, e.lieux); assertEquals(ReglesSurLeTrajet.INDISPONIBLE, e.refus); assertEquals(false, e.enCours)
    }

    @Test fun `one window at a time`() {
        val e = EtatEcrans()
        e.ouvreStations(true, Carburant.Gazole)
        e.ouvreSurLeTrajet("sp98")
        assertNull(e.stations); assertEquals("sp98", e.surLeTrajet?.carburant)
        assertEquals(true, e.retour()); assertNull(e.surLeTrajet)
    }
}
