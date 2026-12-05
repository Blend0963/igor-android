package work.igor.voiture.igor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Les réglages d'« Igor sur la route » : les défauts du plan, la sérialisation, la tolérance aux vieilles valeurs. */
class ReglagesIgorTest {
    @Test fun `les defauts sont ceux du plan`() {
        val r = ReglagesIgor()
        assertEquals(NiveauIgor.Normal, r.niveau)
        assertEquals(Rendu.Voix, r.rendu(SorteIgor.Alerte))
        assertEquals(Rendu.Voix, r.rendu(SorteIgor.Conseil))
        assertEquals(Rendu.Ecrit, r.rendu(SorteIgor.Bilan))
        assertEquals(Rendu.Ecrit, r.rendu(SorteIgor.Maison))
        assertFalse(r.sousTitres)
        assertFalse(r.nuit)
        assertEquals(0, r.detourStationMin)
    }

    @Test fun `aller et retour par le texte`() {
        val r = ReglagesIgor(NiveauIgor.Bavard, sousTitres = true, nuit = true, detourStationMin = 5).avec(SorteIgor.Bilan, Rendu.Voix).avec(SorteIgor.Alerte, Rendu.Ecrit)
        assertEquals(r, ReglagesIgor.lit(r.ecrit()))
    }

    @Test fun `un texte abime donne les defauts, champ par champ`() {
        assertEquals(ReglagesIgor(), ReglagesIgor.lit(null))
        assertEquals(ReglagesIgor(), ReglagesIgor.lit(""))
        assertEquals(ReglagesIgor(), ReglagesIgor.lit("n'importe quoi;;=;"))
        val r = ReglagesIgor.lit("niveau=discret;bilans=voix;detour=7;nuit=peut-etre")
        assertEquals(NiveauIgor.Discret, r.niveau)
        assertEquals(Rendu.Voix, r.rendu(SorteIgor.Bilan))
        // Un détour hors de la liste (0, 3, 5, 10) n'est pas pris.
        assertEquals(0, r.detourStationMin)
        assertFalse(r.nuit)
    }

    @Test fun `le detour ne prend que les valeurs proposees`() {
        assertEquals(listOf(0, 3, 5, 10), ReglagesIgor.DETOURS)
        assertEquals(10, ReglagesIgor().avecDetour(10).detourStationMin)
        assertEquals(0, ReglagesIgor().avecDetour(4).detourStationMin)
    }
}
