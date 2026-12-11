package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesLaguneArdoiseTest {
    @Test fun `lagune et ardoise proposent Auto Jour Nuit`() {
        assertEquals(listOf(Eclairage.AUTO, Eclairage.JOUR, Eclairage.NUIT), ThemeCarte.LAGUNE.eclairagesProposes)
        assertTrue(ThemeCarte.IGOR.eclairagesProposes.isEmpty())
    }

    @Test fun `police gardee et relue`() {
        val r = ReglagesCarte(theme = ThemeCarte.ARDOISE, police = PoliceCarte.BARLOW)
        assertEquals(r, ReglagesCarte.lis(r.enTexte()))
    }

    @Test fun `texte ancien inchange et police par defaut`() {
        val t = "v=2;theme=igor;eclairage=auto;calques=trafic,trajets;vue=3d"
        assertEquals(t, ReglagesCarte.lis(t).enTexte())
        assertEquals(PoliceCarte.OSWALD, ReglagesCarte.lis(t).police)
    }

    @Test fun `police inconnue donne Oswald`() {
        assertEquals(PoliceCarte.OSWALD, ReglagesCarte.lis("v=2;theme=lagune;police=zzz").police)
    }

    @Test fun `aube gardee donne le jour sur Lagune`() {
        assertTrue(ReglagesCarte(theme = ThemeCarte.LAGUNE, eclairage = Eclairage.AUBE).eclairageVoulu.clair)
    }

    @Test fun `les polices du style sont signees, rien d'autre de plus`() {
        assertTrue(GeoChemin.duMoteur("styles/fonts/oswald/Oswald%20Regular/0-255.pbf"))
        assertFalse(GeoChemin.duMoteur("styles"))
        assertFalse(GeoChemin.duMoteur("places/x"))
    }

    @Test fun `chemin et parametres du style`() {
        assertEquals("styles/ardoise.json", StylesIgorGeo.chemin(ThemeCarte.ARDOISE))
        assertEquals(mapOf("t" to "jour", "p" to "barlow", "b3" to "1"), StylesIgorGeo.parametres(true, PoliceCarte.BARLOW, true))
    }
}
