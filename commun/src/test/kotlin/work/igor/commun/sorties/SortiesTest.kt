package work.igor.commun.sorties

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.montre.SeanceResume

class SortiesTest {
    private fun s(id: String, temps: Int?, montee: Int? = null, boucle: Boolean = false, loin: Double = 3.0) =
        Sortie(id, "S $id", "", 10.0, boucle, true, work.igor.commun.explorer.PointGeo(45.0, 6.0), loin, temps, montee, "osm")

    @Test fun `the list is read field by field, a bad line is skipped`() {
        val l = LecturesSorties.liste("""{"ok":true,"sorties":[
          {"id":"osm-r12","nom":"Le tour du Mont Clair","reseau":"lwn","route":"hiking","distance_km":14.2,"boucle":true,"complet":true,
           "depart":[45.9,6.87],"eloignement_km":12.1,"temps_min":250,"source":"osm","balise":"pr"},
          {"id":"gt-0-5","nom":"Gorges","reseau":"","distance_km":9.8,"boucle":false,"complet":false,"depart":[45.8,6.8],"eloignement_km":3,"temps_min":160,"montee_m":320,"source":"Geotrek · Parc"},
          {"id":"../x","nom":"faux","depart":[1,2]}],"credits":["© OpenStreetMap"]}""")!!
        assertEquals(listOf("osm-r12", "gt-0-5"), l.sorties.map { it.id })
        assertEquals(250, l.sorties[0].tempsMin); assertTrue(l.sorties[0].boucle); assertNull(l.sorties[0].monteeM); assertEquals("pr", l.sorties[0].balise)
        assertEquals(320, l.sorties[1].monteeM); assertFalse(l.sorties[1].complet)
        assertEquals(listOf("© OpenStreetMap"), l.credits)
        assertNull(LecturesSorties.liste("""{"ok":false,"error":"sentiers indisponibles"}"""))
    }

    @Test fun `trier et filtrer sur la longueur, la forme, le type et la duree`() {
        val l = listOf(s("a", 250, 650), s("b", 400).copy(distanceKm = 21.0, balise = "gr"), s("c", null, 200, boucle = true, loin = 1.0).copy(distanceKm = 4.0, balise = "pr"))
        fun ids(f: Filtres) = f.applique(l).map { it.id }
        assertEquals(listOf("c", "a", "b"), ids(Filtres()))
        assertEquals(listOf("b", "a", "c"), ids(Filtres(tri = TriSorties.LONGUE))); assertEquals(listOf("c", "a", "b"), ids(Filtres(tri = TriSorties.COURTE)))
        assertEquals("la montée inconnue à la fin", listOf("a", "c", "b"), ids(Filtres(tri = TriSorties.MONTEE))); assertEquals(listOf("c", "a", "b"), ids(Filtres(tri = TriSorties.PLAT)))
        assertEquals(listOf("a", "b"), ids(Filtres(longueur = LongueurSortie.LONGUE))); assertEquals(listOf("b"), ids(Filtres(longueur = LongueurSortie.TRES_LONGUE)))
        assertEquals(listOf("c"), ids(Filtres(boucle = true))); assertEquals(listOf("a", "b"), ids(Filtres(boucle = false)))
        assertEquals(listOf("b"), ids(Filtres(type = TypeRando.GR))); assertEquals(listOf("a"), ids(Filtres(type = TypeRando.AUTRE)))
        assertEquals("durée inconnue écartée", listOf("a"), ids(Filtres(duree = DureeSortie.MOYENNE))); assertEquals(listOf("b"), ids(Filtres(duree = DureeSortie.JOURNEE)))
        val f = Filtres(TriSorties.LONGUE, LongueurSortie.LONGUE, true, rayonKm = 30)
        assertEquals(listOf("Plus de 10 km", "Boucle", "Départ à moins de 30 km"), f.actifs().map { it.first })
        assertEquals(null, f.actifs()[0].second.longueur); assertEquals(15, f.actifs()[2].second.rayonKm); assertEquals(Filtres(tri = TriSorties.LONGUE), f.efface())
    }

    @Test fun `le type en clair, jamais lwn ni rwn`() {
        fun t(reseau: String, balise: String? = null) = s("a", 1).copy(reseau = reseau, balise = balise).typeEnClair
        assertEquals("PR", t("lwn", "pr")); assertEquals("GR de Pays", t("rwn", "grp")); assertEquals("GR", t("nwn"))
        assertEquals("Sentier local", t("lwn")); assertEquals("Sentier régional", t("rwn", "bleu")); assertEquals("Véloroute régionale", t("rcn", "route"))
        assertEquals("Parc du Vercors", t("Parc du Vercors")); assertNull(t("")); assertNull(t("xyz"))
        assertEquals("45 min", dureeSortie(45)); assertEquals("4 h 50", dureeSortie(290)); assertEquals("2 jours", dureeSortie(680))
    }

    @Test fun `personal pace is the median of the last 10 sessions of that sport`() {
        // 10 courses de 5 à 14 min/km (plus une vieille à 30 qui ne compte pas), un vélo ignoré.
        val courses = (0 until 10).map { i -> SeanceResume("c$i", "course", 1_000_000L - i, (5 + i) * 60 * 10, distanceM = 10_000.0) } +
            SeanceResume("vieille", "course", 0, 30 * 60 * 10, distanceM = 10_000.0) +
            SeanceResume("v", "velo", 2_000_000L, 3_600, distanceM = 30_000.0)
        assertEquals(9.5, Allure.mediane(courses, "trail")!!, 0.001)
        assertEquals(2.0, Allure.mediane(courses, "velo")!!, 0.001)
        assertNull(Allure.mediane(courses, "kayak"))
        // Une séance trop courte (moins d'un km) ne donne pas d'allure.
        assertNull(Allure.mediane(listOf(SeanceResume("x", "course", 1, 300, distanceM = 400.0)), "course"))
    }

    @Test fun `recent places, five at most, the last one first, no duplicates`() {
        var r = emptyList<LieuSortie>()
        for (n in listOf("Corse", "Vercors", "Écosse", "Chamonix", "Annecy", "Corse", "Briançon")) r = LieuxRecents.ajoute(r, LieuSortie(n, "", 1.0, 2.0))
        assertEquals(listOf("Briançon", "Corse", "Annecy", "Chamonix", "Écosse"), r.map { it.nom })
        assertEquals(r, LieuxRecents.lis(LieuxRecents.ecris(r)))
        assertEquals(emptyList<LieuSortie>(), LieuxRecents.lis("pas du json"))
    }

    @Test fun `the client asks the map door, places listed, the sheet and its stages`() = runBlocking {
        val chemins = mutableListOf<String>()
        class P(val corps: Map<String, String>) : Porte {
            override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
                chemins += path
                return corps.entries.firstOrNull { path.startsWith(it.key) }?.let { Answer(200, it.value) } ?: Answer(404, "")
            }
        }
        val c = ClientSorties(P(mapOf(
            "/site/app/geo/sorties/lieux" to """{"ok":true,"lieux":[{"nom":"Saint-Martin","detail":"Isère, France","lat":45.1,"lon":5.7},{"nom":"Saint-Martin","detail":"Savoie, France","lat":45.4,"lon":6.5}]}""",
            "/site/app/geo/sorties?" to """{"ok":true,"sorties":[],"credits":[]}""",
            "/site/app/geo/sortie/osm-r12/etapes" to """{"ok":true,"etapes":[{"jour":1,"debut_km":0,"fin_km":17,"km":17,"minutes":340,"fin":[45.9,6.9]}]}""",
            "/site/app/geo/sortie/osm-r12" to """{"ok":true,"id":"osm-r12","nom":"Tour","reseau":"","distance_km":14.2,"boucle":true,"complet":false,"depart":[45.9,6.87],
                "points":[],"profil":[1000,null,1024],"montee_m":650,"descente_m":640,"point_haut_m":1024,"gpx":false,"etat":"tracé incomplet","source":"osm",
                "abris":[{"nom":"Cabane","sorte":"cabane","lat":45.9,"lon":6.88,"distance_m":300,"lien":"javascript:x"}],"credits":["© OpenStreetMap"]}""",
        )))
        assertEquals(2, c.lieux("Saint-Martin").size)
        assertEquals("/site/app/geo/sorties/lieux?q=Saint-Martin", chemins.last())
        c.sorties(45.0, 6.0, "trail", 9.5)
        assertEquals("/site/app/geo/sorties?lat=45.0&lon=6.0&rayon_km=15&sport=trail&allure=9.5&max=400", chemins.last())
        val f = c.fiche("osm-r12")!!
        assertFalse(f.gpx); assertEquals(650, f.monteeM); assertEquals(listOf(1000.0, null, 1024.0), f.profil)
        assertNull(f.abris[0].lien)
        assertEquals(17.0, c.etapes("osm-r12", 3)[0].km, 0.0)
        assertEquals("/site/app/geo/sortie/osm-r12/etapes?jours=3", chemins.last())
        // Un sport inconnu ou un identifiant bizarre ne part pas.
        val n = chemins.size
        assertNull(c.fiche("../../x")); assertEquals(emptyList<Sortie>(), c.sorties(45.0, 6.0, "golf", null).sorties); c.sorties(45.0, 6.0, "ski_station", null)
        assertEquals(n, chemins.size)
    }
}
