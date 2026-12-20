package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Mesure
import work.igor.voiture.ecrans.route.StationTrouvee

/** « Plein fait » (croquis 147, § 5) : à l'arrêt, litres, prix au litre prérempli, compteur vivant, total calculé. */
class PleinFaitTest {
    private val t = Jeu.MAINTENANT
    private fun aVitesse(kmh: Double) = Jeu.LECTURE.copy(mesures = Jeu.LECTURE.mesures + (Pids.VITESSE to Mesure(Pids.VITESSE, kmh, t)))
    private fun station(d: Int?, prix: Double?, rupture: Boolean = false) = StationTrouvee("S", 48.0, 2.0, d, prix, rupture)

    @Test fun `les litres prennent une virgule et deux decimales, trois chiffres avant`() {
        var s = ""
        for (k in listOf("4", "2", ",", "5", "7", "9")) s = ReglesPlein.tape(s, ToucheKm.Chiffre(k).let { if (k == ",") ToucheKm.Virgule else it }, ChampPlein.Litres)
        assertEquals("42,57", s)
        assertEquals(42.57, ReglesPlein.litres(s)!!, 1e-9)
        assertEquals("1234".fold("") { a, c -> ReglesPlein.tape(a, ToucheKm.Chiffre(c.toString()), ChampPlein.Litres) }, "123")
        assertEquals("0,", ReglesPlein.tape("", ToucheKm.Virgule, ChampPlein.Litres))
        assertEquals("0,5", ReglesPlein.tape("0,", ToucheKm.Chiffre("5"), ChampPlein.Litres))
        assertEquals("0,5", ReglesPlein.tape("0,5", ToucheKm.Virgule, ChampPlein.Litres))
    }

    @Test fun `bornes des litres, du prix et du compteur`() {
        assertNull(ReglesPlein.litres("0,05"))
        assertNull(ReglesPlein.litres("101"))
        assertEquals(100.0, ReglesPlein.litres("100")!!, 0.0)
        assertEquals(1.849, ReglesPlein.prix("1,849")!!, 1e-9)
        assertNull(ReglesPlein.prix("4,5"))
        assertEquals("1,849", "1,8499".fold("") { a, c -> ReglesPlein.tape(a, if (c == ',') ToucheKm.Virgule else ToucheKm.Chiffre(c.toString()), ChampPlein.Prix) })
        assertEquals("123456", "1234567".fold("") { a, c -> ReglesPlein.tape(a, ToucheKm.Chiffre(c.toString()), ChampPlein.Km) })
        assertEquals("12", ReglesPlein.tape("12", ToucheKm.Virgule, ChampPlein.Km))
    }

    @Test fun `le total est litres fois prix, arrondi au centime`() {
        assertEquals(78.71, ReglesPlein.total(42.57, 1.849)!!, 1e-9)
        assertNull(ReglesPlein.total(42.57, null))
    }

    @Test fun `prix de la station a 50 m au plus, la plus proche, jamais en rupture`() {
        assertEquals(1.799, ReglesPlein.prixStation(listOf(station(80, 1.5), station(40, 1.899), station(12, 1.799)))!!, 0.0)
        assertNull(ReglesPlein.prixStation(listOf(station(51, 1.5), station(null, 1.6))))
        assertNull(ReglesPlein.prixStation(listOf(station(10, null))))
        assertNull(ReglesPlein.prixStation(listOf(station(10, 1.7, rupture = true))))
    }

    @Test fun `le pave s'ouvre a l'arret, prerempli du dernier prix et du compteur, et demande confirmation`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvrePlein(Jeu.CONTACT, km = 123_456, dernierPrix = 1.859)
        val s = e.saisiePlein!!
        assertEquals("", s.litres)
        assertEquals("1,859", s.prix)
        assertEquals("123456", s.km)
        assertEquals(ChampPlein.Litres, s.champ)
        for (k in listOf("4", "0")) e.tapePlein(ToucheKm.Chiffre(k))
        // le prix de la station proche remplace celui d'avant tant qu'on n'a pas touché au prix
        e.prixStation(1.799)
        assertEquals("1,799", e.saisiePlein!!.prix)
        val g = ReglesPlein.geste(e.saisiePlein!!)
        assertEquals(GesteAutoradio.Plein(40.0, 1.799, 123_456), g)
        assertNull(e.demande(g!!, Jeu.CONTACT))
        assertNull(e.saisiePlein)
        assertTrue(e.confirmation!!.detail.contains("40 L"))
        assertTrue(e.confirmation!!.detail.contains("71,96 €"))
        assertEquals(g, e.confirme(Jeu.CONTACT, t))
    }

    @Test fun `un prix tape n'est plus remplace par celui de la station`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvrePlein(Jeu.CONTACT, km = null, dernierPrix = null)
        e.champPlein(ChampPlein.Prix)
        e.tapePlein(ToucheKm.Chiffre("2"))
        e.prixStation(1.799)
        assertEquals("2", e.saisiePlein!!.prix)
        // sans compteur ni litres : rien à envoyer
        assertNull(ReglesPlein.geste(e.saisiePlein!!))
    }

    @Test fun `en roulant le pave ne s'ouvre pas, et se ferme si la voiture repart`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvrePlein(aVitesse(30.0), km = 1, dernierPrix = null)
        assertNull(e.saisiePlein)
        assertNotNull(e.refus)
        e.ouvrePlein(Jeu.CONTACT, km = 1, dernierPrix = null)
        e.recoit(aVitesse(30.0), null, t)
        assertNull(e.saisiePlein)
        assertNotNull(e.refus)
        // confirmé après le départ : refusé
        e.ouvrePlein(Jeu.CONTACT, km = 1, dernierPrix = null)
        e.demande(GesteAutoradio.Plein(10.0, null, 1), Jeu.CONTACT)
        assertNull(e.confirme(aVitesse(30.0), t))
    }

    @Test fun `retour ferme le pave`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvrePlein(Jeu.CONTACT, km = 1, dernierPrix = null)
        assertTrue(e.retour())
        assertNull(e.saisiePlein)
    }
}
