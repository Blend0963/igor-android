package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.SeanceResume
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Tour
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les morceaux purs des demandes 8 et 9 (nuit choisie, séance renommée, tous les chiffres) ; valeurs inventées. */
class DetailsPagesMontreTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun t(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val trace = listOf(PointGeo(45.1, 5.7), PointGeo(45.2, 5.8))

    @Test fun `le titre d'une nuit dit les deux jours`() {
        assertEquals("nuit du 4 au 5 déc.", titreNuit(Nuit("n", t(4, 23), t(5, 7), emptyList()), zone))
        assertEquals("nuit du 30 nov. au 1 déc.", titreNuit(Nuit("n", ZonedDateTime.of(2026, 11, 30, 23, 0, 0, 0, zone).toInstant().toEpochMilli(), t(1, 7), emptyList()), zone))
    }

    @Test fun `les sept nuits des barres gardent la nuit choisie`() {
        val nuits = (1..20).map { k -> NuitResume(Nuit("n$k", k * 10L, k * 10L + 5, emptyList())) }
        assertEquals((14..20).map { "n$it" }, septNuits(nuits, "n20").map { it.nuit.id })
        assertEquals((14..20).map { "n$it" }, septNuits(nuits, "n15").map { it.nuit.id })
        assertEquals((4..10).map { "n$it" }, septNuits(nuits, "n7").map { it.nuit.id })
        assertEquals((1..7).map { "n$it" }, septNuits(nuits, "n2").map { it.nuit.id })
        assertEquals(listOf("n1"), septNuits(nuits.take(1), null).map { it.nuit.id })
    }

    @Test fun `les categories presentes, dans l'ordre de la liste fixe`() {
        val l = listOf(SeanceResume("a", "velo", 3, 60), SeanceResume("b", "course", 2, 60), SeanceResume("c", "trail", 1, 60))
        assertEquals(listOf(Categorie.Course, Categorie.Velo), categoriesPresentes(l))
        assertEquals(listOf(Categorie.Randonnee), categoriesPresentes(listOf(SeanceResume("d", "course", 1, 60, categorie = Categorie.Randonnee))))
    }

    @Test fun `la derniere sortie est la plus recente avec un trace`() {
        val l = listOf(SeanceResume("salle", "salle", 30, 60), SeanceResume("vieille", "course", 10, 60, apercu = trace), SeanceResume("neuve", "velo", 20, 60, apercu = trace))
        assertEquals("neuve", derniereSortie(l)?.id)
        assertNull(derniereSortie(listOf(SeanceResume("salle", "salle", 30, 60))))
    }

    @Test fun `la categorie n'est ecrite que si elle ajoute quelque chose au titre`() {
        assertNull(categorieEnPlus(SeanceResume("a", "course", 1, 60)))
        assertEquals("Course", categorieEnPlus(SeanceResume("a", "course", 1, 60, nom = "Tour du lac")))
        assertEquals("Randonnée", categorieEnPlus(SeanceResume("a", "marche", 1, 60, categorie = Categorie.Randonnee)))
        // Le titre dit déjà le type : ni « Course » sous « Course à pied », ni « Autre » sous « Squash ».
        assertNull(categorieEnPlus(SeanceResume("a", "natation", 1, 60, activite = "piscine")))
        assertNull(categorieEnPlus(SeanceResume("a", "autre", 1, 60, activite = "squash")))
        assertEquals("Autre", categorieEnPlus(SeanceResume("a", "autre", 1, 60, activite = "squash", nom = "Match du jeudi")))
    }

    @Test fun `tous les chiffres d'une seance, sans valeur inventee`() {
        val s = Seance("s", "course", t(5, 9, 58), 3_420, 10_412.0, 214.0, 209.0, 712, 141, 172, 166,
            tours = listOf(Tour(0, 330, 1_000.0), Tour(1, 340, 1_000.0)), flux = Flux(t = listOf(0, 1)))
        val c = tousLesChiffres(s, SeanceResume("s", "course", s.debut, s.dureeS, allureMoyS = 328), zone).toMap()
        assertEquals("09:58", c["départ"])
        assertEquals("10:55", c["arrivée"])
        assertEquals("57:00", c["durée"])
        assertEquals("10,4 km", c["distance"])
        assertEquals("5:28 /km", c["allure moyenne"])
        assertEquals("11,0 km/h", c["vitesse moyenne"])
        assertEquals("+214 m", c["montée"])
        assertEquals("−209 m", c["descente"])
        assertEquals("141 bpm", c["pouls moyen"])
        assertEquals("172 bpm", c["pouls maximum"])
        assertEquals("166 pas/min", c["cadence"])
        assertEquals("712 kcal", c["calories"])
        assertEquals("2", c["tours"])
        // Une séance de salle : ni distance, ni allure, ni montée.
        val salle = tousLesChiffres(Seance("x", "salle", t(3, 18), 2_700, calories = 310, flux = Flux(t = emptyList())), SeanceResume("x", "salle", t(3, 18), 2_700), zone).toMap()
        assertTrue(salle.keys.none { it in setOf("distance", "allure moyenne", "vitesse moyenne", "montée", "pouls moyen", "tours") })
        assertEquals("310 kcal", salle["calories"])
    }

    @Test fun `what the watch computed for the session, a dash when it gave nothing, no line for an old session`() {
        val s = Seance("s", "course", t(5, 9, 58), 3_420, teAerobie = 3.4, recuperationH = 18, flux = Flux(t = emptyList()))
        val c = tousLesChiffres(s, SeanceResume("s", "course", s.debut, s.dureeS), zone).toMap()
        assertEquals("3,4", c["Training Effect aérobie"])
        assertEquals("—", c["Training Effect anaérobie"])
        assertEquals("18 h", c["récupération"])
        assertEquals("—", c["VO2max"])
        val vieille = tousLesChiffres(Seance("v", "course", t(5, 9, 58), 3_420, flux = Flux(t = emptyList())), SeanceResume("v", "course", s.debut, s.dureeS), zone).toMap()
        assertTrue(vieille.keys.none { it.startsWith("Training") || it == "récupération" || it == "VO2max" })
    }
}
