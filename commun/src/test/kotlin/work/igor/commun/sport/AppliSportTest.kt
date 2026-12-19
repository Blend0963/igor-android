package work.igor.commun.sport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.SommetAtteint
import work.igor.connect.contrat.Flux
import java.time.ZoneId

/** Igor Sport, l'application (croquis 149) : la logique pure des cinq onglets. */
class AppliSportTest {
    private fun s(id: String, sport: String, activite: String? = null, debut: Long = 0L) =
        SeanceResume(id = id, sport = sport, debut = debut, dureeS = 3600, activite = activite)

    @Test fun cinqOngletsDansLOrdreDuCroquis() {
        assertEquals(listOf("Accueil", "Carte", "Séances", "Casier", "Collection"), OngletSport.entries.map { it.titre })
    }

    @Test fun filtresDesSeances() {
        val l = listOf(s("a", "trail"), s("b", "randonnee"), s("c", "marche"), s("d", "autre", "ski_alpin"), s("e", "vtt"), s("f", "course"), s("g", "salle"), s("h", "autre", "snowboard"))
        assertEquals(listOf("a"), FiltreSeance.TRAIL.de(l).map { it.id })
        assertEquals(listOf("b", "c"), FiltreSeance.RANDO.de(l).map { it.id })
        assertEquals(listOf("d", "h"), FiltreSeance.SKI.de(l).map { it.id })
        assertEquals(listOf("e"), FiltreSeance.VTT.de(l).map { it.id })
        assertEquals(listOf("f"), FiltreSeance.COURSE.de(l).map { it.id })
        // « Tout » : le sport seulement, pas la salle (ni tracé ni carte).
        assertFalse("g" in FiltreSeance.TOUT.de(l).map { it.id })
        assertEquals(7, FiltreSeance.TOUT.de(l).size)
    }

    @Test fun traceEtProfilDuFluxSansPositionsFausses() {
        val f = Flux(t = listOf(0, 1, 2, 3), lat = listOf(45.0, null, 0.0, 45.01), lon = listOf(6.0, 6.0, 0.0, 6.01), alt = listOf(1000.0, 1001.0, null, 1050.0))
        val (pts, profil) = TraceSeance.de(f)
        assertEquals(listOf(PointGeo(45.0, 6.0), PointGeo(45.01, 6.01)), pts)
        assertEquals(listOf(1000.0, 1050.0), profil)
        val long = Flux(t = (0 until 5000).toList(), lat = (0 until 5000).map { 45.0 + it * 1e-5 }, lon = (0 until 5000).map { 6.0 }, alt = (0 until 5000).map { null })
        val (p2, a2) = TraceSeance.de(long)
        assertTrue(p2.size <= TraceSeance.MAX)
        assertEquals(p2.size, a2.size)
        assertEquals(PointGeo(45.0 + 4999 * 1e-5, 6.0), p2.last())
    }

    @Test fun miniTraceDansUnCarreEtBoucle() {
        val boucle = listOf(PointGeo(45.0, 6.0), PointGeo(45.01, 6.0), PointGeo(45.01, 6.02), PointGeo(45.0, 6.0001))
        val m = MiniTrace.de(boucle)
        assertTrue(m.all { (x, y) -> x in 0f..1f && y in 0f..1f })
        // Le nord est en haut : le premier point (au sud) est en bas.
        assertTrue(m[0].second > m[1].second)
        assertTrue(MiniTrace.boucle(boucle))
        assertFalse(MiniTrace.boucle(boucle.dropLast(1)))
        assertTrue(MiniTrace.de(listOf(PointGeo(1.0, 1.0))).isEmpty())
    }

    @Test fun ligneDUneSeance() {
        val z = ZoneId.of("Europe/Paris")
        // Mardi 17 décembre 2024, 10 h à Paris.
        val r = SeanceResume(id = "x", sport = "trail", debut = 1734426000000L, dureeS = 6531, distanceM = 14200.0, dPlus = 1120.0)
        assertEquals("mar. 17 · 14,2 km · D+ 1\u202F120 m", LigneSeance.sous(r, z))
        assertEquals("1:48:51", LigneSeance.duree(6531))
        assertEquals("48:51", LigneSeance.duree(2931))
        assertEquals("3,8", LigneSeance.te(3.84))
        assertNull(LigneSeance.te(null))
    }

    @Test fun debloqueParLaSeance() {
        val c = CollectionSommets(listOf(
            SommetAtteint("n1", "Pointe Noire", 2740, PointGeo(45.0, 6.0), "x", 0),
            SommetAtteint("n2", "Le Bec", 2080, PointGeo(45.0, 6.0), "y", 0),
        ), total = 2, saison = 2, aTraiter = 0, enCours = false)
        assertEquals(listOf("Pointe Noire"), Debloque.sommets(c, "x").map { it.nom })
        assertTrue(Debloque.sommets(null, "x").isEmpty())
    }

    @Test fun materielDUneSeance() {
        val m = listOf(
            Materiel("1", "Speedgoat 5", Categorie.Course, depuis = 0, kmMax = null, retire = false, marque = "Hoka", place = PlaceCasier.PIEDS),
            Materiel("2", "Vieux", Categorie.Course, depuis = 0, kmMax = null, retire = true, marque = null, place = PlaceCasier.PIEDS),
            Materiel("3", "Neuf", Categorie.Course, depuis = 5000, kmMax = null, retire = false, marque = null, place = PlaceCasier.PIEDS),
            Materiel("4", "Vélo", Categorie.Velo, depuis = 0, kmMax = null, retire = false, marque = null, place = PlaceCasier.VELO),
        )
        assertEquals(listOf("1"), MaterielSeance.pour(m, s("x", "trail", debut = 1000)).map { it.id })
    }

    @Test fun marquesEtProduitLus() {
        val m = LecturesCasier.marques("""{"ok":true,"marques":[{"nom":"Salomon","qid":"Q1","description":"fabricant"},{"nom":"","qid":"Q2"},{"qid":"Q3"}]}""")
        assertEquals(listOf(MarqueProposee("Salomon", "fabricant")), m)
        assertTrue(LecturesCasier.marques("pas du json").isEmpty())
        val p = LecturesCasier.produit("""{"ok":true,"produit":{"nom":"Speedgoat 5","marque":"Hoka"},"source":"openproductsfacts"}""")
        assertEquals(ProduitTrouve("Speedgoat 5", "Hoka", "Open Products Facts"), p)
        assertNull(LecturesCasier.produit("""{"ok":true,"produit":null}"""))
        assertEquals("UPCitemdb", LecturesCasier.produit("""{"ok":true,"produit":{"nom":"X Y","marque":null},"source":"upcitemdb"}""")?.source)
    }

    @Test fun modelesProposesDuCasierPuisDuCode() {
        val m = listOf(
            Materiel("1", "ADV Skin 12", Categorie.Course, 0, null, false, "Salomon", PlaceCasier.SAC),
            Materiel("2", "Speedgoat 5", Categorie.Course, 0, null, false, "Hoka", PlaceCasier.PIEDS),
        )
        val p = ProduitTrouve("S/Lab Ultra 3", "Salomon", "UPCitemdb")
        assertEquals(listOf(ModeleTrouve("ADV Skin 12", "votre casier"), ModeleTrouve("S/Lab Ultra 3", "code-barres")),
            ModelesProposes.pour("salomon", m, listOf(p)))
        assertTrue(ModelesProposes.pour("", m, listOf(p)).isEmpty())
    }

    @Test fun nomDuProduitSansLaMarqueDevant() {
        assertEquals("Speedcross 6 Trail Running Shoes", ModelesProposes.modele(ProduitTrouve("Salomon Speedcross 6 Trail Running Shoes", "Salomon", "UPCitemdb")))
        assertEquals("Speedgoat 5", ModelesProposes.modele(ProduitTrouve("Speedgoat 5", "Hoka", "x")))
    }
}
