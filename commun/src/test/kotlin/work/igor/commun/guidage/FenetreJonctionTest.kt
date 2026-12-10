package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.GenreManoeuvre.ARRIVEE
import work.igor.commun.guidage.GenreManoeuvre.CARREFOUR
import work.igor.commun.guidage.GenreManoeuvre.DEPART
import work.igor.commun.guidage.GenreManoeuvre.ECHANGEUR
import work.igor.commun.guidage.GenreManoeuvre.FOURCHE
import work.igor.commun.guidage.GenreManoeuvre.PRESELECTION
import work.igor.commun.guidage.GenreManoeuvre.ROND_POINT
import work.igor.commun.guidage.GenreManoeuvre.SORTIE
import work.igor.commun.guidage.GenreManoeuvre.TOUT_DROIT

class FenetreJonctionTest {
    private fun m(a: Double, g: GenreManoeuvre, branches: Int? = null, ecart: Double? = null) =
        ManoeuvreVue(a, g, branches, ecart, if (g == ROND_POINT) FenetreJonction.ANNEAU_M else 0.0)

    private fun kmh(v: Double) = v / 3.6

    @Test fun `ce qui declenche - rond-point, sortie, fourche, echangeur, carrefour complique`() {
        assertEquals(SorteJonction.ROND_POINT, FenetreJonction.sorte(m(1000.0, ROND_POINT)))
        assertEquals(SorteJonction.AUTOROUTE, FenetreJonction.sorte(m(1000.0, SORTIE)))
        assertEquals(SorteJonction.AUTOROUTE, FenetreJonction.sorte(m(1000.0, FOURCHE)))
        assertEquals(SorteJonction.AUTOROUTE, FenetreJonction.sorte(m(1000.0, ECHANGEUR)))
        assertEquals(SorteJonction.CARREFOUR_COMPLIQUE, FenetreJonction.sorte(m(1000.0, CARREFOUR, branches = 5)))
        assertEquals(SorteJonction.CARREFOUR_COMPLIQUE, FenetreJonction.sorte(m(1000.0, CARREFOUR, ecart = 30.0)))
        val proches = listOf(m(1000.0, CARREFOUR), m(1070.0, CARREFOUR))
        assertEquals(SorteJonction.CARREFOUR_COMPLIQUE, FenetreJonction.sorte(proches[0], proches))
        assertEquals(SorteJonction.CARREFOUR_COMPLIQUE, FenetreJonction.sorte(proches[1], proches))
        assertTrue(SorteJonction.ROND_POINT.planDessus); assertTrue(SorteJonction.CARREFOUR_COMPLIQUE.planDessus)
        assertFalse(SorteJonction.AUTOROUTE.planDessus); assertTrue(SorteJonction.AUTOROUTE.zoom)
    }

    @Test fun `ce qui ne declenche jamais - tout droit, virage simple en croix, arrivee`() {
        assertNull(FenetreJonction.sorte(m(1000.0, TOUT_DROIT)))
        assertNull(FenetreJonction.sorte(m(1000.0, ARRIVEE)))
        assertNull(FenetreJonction.sorte(m(1000.0, DEPART)))
        assertNull(FenetreJonction.sorte(m(1000.0, CARREFOUR, branches = 4, ecart = 90.0)))
        // Une arrivée ou un tout droit tout près ne font pas un carrefour compliqué.
        val l = listOf(m(1000.0, CARREFOUR), m(1050.0, ARRIVEE), m(950.0, TOUT_DROIT))
        assertNull(FenetreJonction.sorte(l[0], l))
        // Deux virages à 80 m ou plus : chacun reste simple.
        val loin = listOf(m(1000.0, CARREFOUR), m(1080.0, CARREFOUR))
        assertNull(FenetreJonction.sorte(loin[0], loin))
        // La présélection : seulement la vue de l'autoradio, comme avant, pas de zoom.
        assertEquals(SorteJonction.AUTORADIO_SEUL, FenetreJonction.sorte(m(1000.0, PRESELECTION)))
        assertFalse(SorteJonction.AUTORADIO_SEUL.zoom)
    }

    @Test fun `le debut - autoroute 12 s borne 250 a 500 m, ville 150 m plus 25 m par 10 kmh, 250 m au plus`() {
        assertEquals(250.0, FenetreJonction.debut(SorteJonction.AUTOROUTE, kmh(50.0)), 0.01)
        assertEquals(400.0, FenetreJonction.debut(SorteJonction.AUTOROUTE, kmh(120.0)), 0.01)
        assertEquals(500.0, FenetreJonction.debut(SorteJonction.AUTOROUTE, kmh(160.0)), 0.01)
        assertEquals(150.0, FenetreJonction.debut(SorteJonction.ROND_POINT, kmh(20.0)), 0.01)
        assertEquals(150.0, FenetreJonction.debut(SorteJonction.ROND_POINT, kmh(30.0)), 0.01)
        assertEquals(200.0, FenetreJonction.debut(SorteJonction.ROND_POINT, kmh(50.0)), 0.01)
        assertEquals(250.0, FenetreJonction.debut(SorteJonction.CARREFOUR_COMPLIQUE, kmh(70.0)), 0.01)
        assertEquals(250.0, FenetreJonction.debut(SorteJonction.ROND_POINT, kmh(110.0)), 0.01)
        assertEquals(150.0, FenetreJonction.debut(SorteJonction.ROND_POINT, -3.0), 0.01)
    }

    @Test fun `la bascule a son seuil, tenue en ralentissant, retour 40 m apres la sortie de l'anneau`() {
        val l = listOf(m(1000.0, ROND_POINT), m(3000.0, ARRIVEE))
        val s = SuiviJonction()
        assertNull(s.avance(l, 790.0, kmh(50.0), 0))
        val o = s.avance(l, 805.0, kmh(50.0), 1_000)
        assertNotNull(o); assertEquals(SorteJonction.ROND_POINT, o!!.sorte); assertEquals(195.0, o.m, 0.01); assertFalse(o.enchainee)
        // On ralentit (la portée tombe à 150 m) : la fenêtre ouverte reste.
        assertNotNull(s.avance(l, 830.0, kmh(10.0), 2_000))
        // Dans l'anneau, puis jusqu'à 40 m après sa sortie (1000 + 50 + 40).
        assertEquals(-60.0, s.avance(l, 1060.0, kmh(25.0), 10_000)!!.m, 0.01)
        assertNotNull(s.avance(l, 1089.0, kmh(30.0), 11_000))
        assertNull(s.avance(l, 1090.0, kmh(30.0), 12_000))
        assertNull(s.avance(l, 1095.0, kmh(30.0), 13_000))
    }

    @Test fun `autoroute - 40 m apres le nez ou 5 s, le premier des deux`() {
        val l = listOf(m(10_000.0, SORTIE), m(20_000.0, ARRIVEE))
        val s = SuiviJonction()
        assertNull(s.avance(l, 9_590.0, kmh(120.0), 0))
        assertEquals(SorteJonction.AUTOROUTE, s.avance(l, 9_610.0, kmh(120.0), 1_000)!!.sorte)
        // Le nez passé à 10 km/h dans un bouchon : 5 s après, on revient, même avant 40 m.
        assertNotNull(s.avance(l, 10_001.0, kmh(10.0), 20_000))
        assertNotNull(s.avance(l, 10_010.0, kmh(10.0), 24_000))
        assertNull(s.avance(l, 10_015.0, kmh(10.0), 25_000))
        // Vite : 40 m après le nez avant les 5 s.
        val s2 = SuiviJonction()
        assertNotNull(s2.avance(l, 9_700.0, kmh(100.0), 0))
        assertNotNull(s2.avance(l, 10_010.0, kmh(100.0), 10_000))
        assertNull(s2.avance(l, 10_040.0, kmh(100.0), 11_000))
    }

    @Test fun `enchainement - la manoeuvre suivante a moins de 300 m, on y passe sans revenir`() {
        // La sortie, puis le rond-point au bout de la bretelle (250 m), puis un virage simple loin.
        val l = listOf(m(10_000.0, SORTIE), m(10_250.0, ROND_POINT), m(12_000.0, CARREFOUR))
        val s = SuiviJonction()
        assertNotNull(s.avance(l, 9_700.0, kmh(110.0), 0))
        val r = s.avance(l, 10_045.0, kmh(60.0), 4_000)!!
        assertEquals(10_250.0, r.manoeuvre.a, 0.01); assertTrue(r.enchainee); assertEquals(SorteJonction.ROND_POINT, r.sorte)
        assertEquals(205.0, r.m, 0.01)
        // À 350 m, pas d'enchaînement : retour, puis la fenêtre suivante s'ouvre à son heure seulement.
        val l2 = listOf(m(10_000.0, SORTIE), m(10_350.0, ROND_POINT))
        val s2 = SuiviJonction()
        assertNotNull(s2.avance(l2, 9_700.0, kmh(110.0), 0))
        assertNull(s2.avance(l2, 10_045.0, kmh(60.0), 4_000))
        assertNotNull(s2.avance(l2, 10_150.0, kmh(50.0), 6_000))
    }

    @Test fun `un virage simple avant la jonction - on ne zoome pas par-dessus`() {
        val l = listOf(m(1000.0, CARREFOUR), m(1150.0, ROND_POINT))
        val s = SuiviJonction()
        assertNull(s.avance(l, 900.0, kmh(30.0), 0))
        assertNull(s.avance(l, 990.0, kmh(30.0), 1_000))
        // Le virage passé, le rond-point est à 150 m : la fenêtre s'ouvre.
        assertNotNull(s.avance(l, 1000.0, kmh(30.0), 2_000))
    }

    @Test fun `hors itineraire puis recalcul - plus de fenetre, rouverte si la jonction vient encore`() {
        val l = listOf(m(1000.0, ROND_POINT))
        val s = SuiviJonction()
        assertNotNull(s.avance(l, 880.0, kmh(30.0), 0))
        s.oublie()
        // Nouvel itinéraire, même rond-point un peu décalé : la fenêtre se rouvre (on est dans la portée).
        val l2 = listOf(m(1005.0, ROND_POINT))
        assertEquals(1005.0, s.avance(l2, 900.0, kmh(30.0), 2_000)!!.manoeuvre.a, 0.01)
        // Un recalcul pendant la fenêtre : la même manœuvre est retrouvée, la fenêtre reste ouverte.
        val l3 = listOf(m(1002.0, ROND_POINT))
        assertEquals(1002.0, s.avance(l3, 980.0, kmh(10.0), 3_000)!!.manoeuvre.a, 0.01)
        // Un itinéraire tout autre : plus de fenêtre.
        assertNull(s.avance(listOf(m(4000.0, ROND_POINT)), 990.0, kmh(10.0), 4_000))
    }
}
