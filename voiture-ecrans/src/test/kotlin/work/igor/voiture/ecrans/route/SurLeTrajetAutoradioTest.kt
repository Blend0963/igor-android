package work.igor.voiture.ecrans.route

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.GenreLeLong
import work.igor.commun.explorer.LieuLeLong
import work.igor.commun.explorer.PointGeo
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.ecrans.EtatEcrans

/** « Sur le trajet » à l'autoradio (croquis 157, planche B) : l'ordre, les mots, le « + », la fenêtre. */
class SurLeTrajetAutoradioTest {
    companion object {
        fun lieu(nom: String, km: Double, ouvert: Boolean?, detour: Double = 0.0, autoroute: Boolean = false, ouvreA: String? = null, prix: Map<String, Double> = emptyMap()) =
            LieuLeLong(nom, GenreLeLong.CARBURANT, nom, "", PointGeo(45.0 + km / 100, 4.8), km, 0.0, detour, autoroute, null, null, ouvert, null, ouvreA, prix)
        val SAINT_RAMBERT = lieu("Aire de Saint-Rambert", 18.2, true, autoroute = true, prix = mapOf("gazole" to 1.82))
        val ROND_POINT = lieu("Station du Rond-Point", 27.4, true, detour = 4.2, prix = mapOf("gazole" to 1.69))
        val VIGNES = lieu("Station des Vignes", 61.0, false, detour = 6.0, ouvreA = "06:00", prix = mapOf("gazole" to 1.66))
        val INCONNUE = lieu("Relais du Col", 40.0, null)
    }

    private class Faux(val r: ReponseGeo<List<LieuLeLong>>) : ChercheurLieux {
        val demandes = mutableListOf<List<String>>()
        override suspend fun lieux(texte: String) = ReponseGeo.Ok(emptyList<LieuTrouve>())
        override suspend fun stations(carburant: Carburant) = ReponseGeo.Ok(PrixStations(emptyList(), null))
        override suspend fun leLong(genres: List<String>): ReponseGeo<List<LieuLeLong>> { demandes += genres; return r }
    }

    @Test fun `open ones first by km, closed at your passing at the bottom`() {
        assertEquals(listOf(SAINT_RAMBERT, ROND_POINT, INCONNUE, VIGNES), ReglesSurLeTrajet.ordre(listOf(VIGNES, INCONNUE, ROND_POINT, SAINT_RAMBERT)))
    }

    @Test fun `the words of a line`() {
        assertEquals("Ouvert · sur l'autoroute", ReglesSurLeTrajet.detail(SAINT_RAMBERT))
        assertEquals("Ouvert · +4 min", ReglesSurLeTrajet.detail(ROND_POINT))
        assertEquals("Ouvre à 06:00 · +6 min", ReglesSurLeTrajet.detail(VIGNES))
        assertEquals("Peut-être fermé", ReglesSurLeTrajet.detail(INCONNUE))
        assertEquals("1,82 €", ReglesSurLeTrajet.prix(SAINT_RAMBERT, "gazole"))
        assertEquals("", ReglesSurLeTrajet.prix(SAINT_RAMBERT, "e85"))
        assertEquals("27", ReglesSurLeTrajet.km(ROND_POINT))
        assertEquals(GesteTrajet.Etape(ROND_POINT.position.lat, 4.8, "Station du Rond-Point"), ReglesSurLeTrajet.etape(ROND_POINT))
    }

    @Test fun `four genres, at most four keys each, pause groups the stops`() {
        assertEquals(listOf("Carburant", "Bornes", "Aires", "Pause"), GenreAutoradio.entries.map { it.nom })
        assertEquals(listOf("boulangeries", "cafes", "restos", "toilettes"), GenreAutoradio.Pause.cles)
        for (g in GenreAutoradio.entries) for (k in g.cles) assert(GenreLeLong.de(k) != null) { k }
    }

    @Test fun `loading asks the genre and orders, a refusal is said`() = runBlocking {
        val f = Faux(ReponseGeo.Ok(listOf(VIGNES, ROND_POINT)))
        val e = EtatSurLeTrajetAutoradio(GenreAutoradio.Pause)
        e.charge(f)
        assertEquals(listOf(listOf("boulangeries", "cafes", "restos", "toilettes")), f.demandes)
        assertEquals(ListeSurLeTrajet.Trouves(listOf(ROND_POINT, VIGNES)), e.liste)
        e.charge(Faux(ReponseGeo.Refus(ReglesSurLeTrajet.SANS_GUIDAGE)))
        assertEquals(ListeSurLeTrajet.Refus("Pas de guidage du téléphone en cours."), e.liste)
    }

    @Test fun `a host that does not know the service says it is not available`() = runBlocking {
        val e = EtatSurLeTrajetAutoradio()
        e.charge(FauxChercheur())
        assertEquals(ListeSurLeTrajet.Refus("Sur le trajet n'est pas disponible."), e.liste)
    }

    @Test fun `the window opens alone, back closes it, the genre is kept`() {
        val e = EtatEcrans()
        e.ouvreStations(true, Carburant.Gazole)
        e.ouvreSurLeTrajet("sp98")
        assertNull(e.stations)
        assertEquals("sp98", e.surLeTrajet?.carburant)
        e.surLeTrajet!!.genre = GenreAutoradio.Aires
        assertEquals(true, e.retour())
        assertNull(e.surLeTrajet)
        e.ouvreSurLeTrajet("gazole")
        assertEquals(GenreAutoradio.Aires, e.surLeTrajet?.genre)
    }
}
