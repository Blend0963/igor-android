package work.igor.commun.explorer

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class ModeSportTest {
    @Test fun `the mode is kept in the settings, Ville by default, old settings read as Ville`() {
        assertEquals(ModeCarte.VILLE, ReglagesCarte().mode)
        val r = ReglagesCarte(mode = ModeCarte.SPORT)
        assertTrue("mode=sport" in r.enTexte())
        assertEquals(ModeCarte.SPORT, ReglagesCarte.lis(r.enTexte()).mode)
        assertFalse("mode=" in ReglagesCarte().enTexte())
        assertEquals(ModeCarte.VILLE, ReglagesCarte.lis("v=3;calques=trafic;vue=3d").mode)
        assertEquals(ModeCarte.VILLE, ReglagesCarte.lis("v=3;mode=nimporte").mode)
    }

    @Test fun `Sport shows trails, pistes and relief, hides the traffic, and gives back the user's own layers in Ville`() {
        val r = ReglagesCarte(calques = setOf(Calque.TRAFIC, Calque.TRAJETS))
        assertEquals(setOf(Calque.TRAFIC, Calque.TRAJETS), ModeSport.calquesMontres(r))
        val s = ModeSport.calquesMontres(r.copy(mode = ModeCarte.SPORT))
        assertEquals(setOf(Calque.TRAJETS, Calque.SENTIERS, Calque.PISTES, Calque.RELIEF), s)
        // Les calques forcés ne sont pas gardés : revenir en Ville rend ceux de l'utilisateur.
        assertFalse(Calque.SENTIERS in r.copy(mode = ModeCarte.SPORT).calques)
    }

    @Test fun `the Sport map is Mapbox Standard at dawn by day, in Barlow, without buildings nor Mapbox places`() {
        val jour = ModeSport.configStandard(Eclairage.JOUR).toMap()
        assertEquals("dawn", jour["lightPreset"])
        assertEquals("default", jour["theme"])
        assertEquals("Barlow", jour["font"])
        assertEquals(false, jour["show3dBuildings"])
        assertEquals(true, jour["show3dTrees"])
        assertEquals(false, jour["showPointOfInterestLabels"])
        assertEquals(false, jour["showTransitLabels"])
        assertEquals("dawn", ModeSport.configStandard(Eclairage.AUBE).toMap()["lightPreset"])
        assertEquals("dusk", ModeSport.configStandard(Eclairage.CREPUSCULE).toMap()["lightPreset"])
        assertEquals("night", ModeSport.configStandard(Eclairage.NUIT).toMap()["lightPreset"])
        assertEquals("night", ModeSport.configStandard(Eclairage.AUTO).toMap()["lightPreset"])
    }

    @Test fun `the Ville map keeps its own settings and gives the buildings back`() {
        val ville = ModeSport.configVille(Eclairage.JOUR).toMap()
        assertEquals(PaletteExplorer.configStandard(Eclairage.JOUR).toMap() + mapOf("font" to "DIN Pro", "show3dBuildings" to true), ville)
    }

    @Test fun `the camera tilts to 65 degrees in Sport, and peaks come earlier and bigger`() {
        assertEquals(65.0, ModeSport.INCLINAISON, 0.0)
        assertTrue(ModeSport.DUREE_BASCULE_MS in 800..2000)
        assertEquals(Epingles.ZOOM_SOMMETS to 12.0, ModeSport.sommets(false))
        assertEquals(9.0 to 15.0, ModeSport.sommets(true))
    }

    @Test fun `peaks are always shown in Sport, even when the nature family is off`() {
        val off = setOf(Famille.NATURE)
        assertFalse(ModeSport.sommetsVisibles(off, false))
        assertTrue(ModeSport.sommetsVisibles(off, true))
        assertTrue(ModeSport.sommetsVisibles(emptySet(), false))
    }

    @Test fun `Sport holds the map at 65 degrees at every zoom, Ville gives the zoom law back`() {
        val i = Inclinaison()
        assertEquals(65.0, i.sport(true, 8.0), 0.0)
        assertEquals(65.0, i.zoom(16.0), 0.0)
        assertEquals(65.0, i.zoom(5.0), 0.0)
        assertEquals(i.loi(16.0), i.sport(false, 16.0), 0.0)
        assertEquals(0.0, i.zoom(5.0), 0.0)
    }

    @Test fun `Ville never shows the sport layers, even kept in old settings, Sport still does`() {
        val r = ReglagesCarte.lis("v=3;calques=sentiers,pistes,trafic")
        assertEquals(setOf(Calque.TRAFIC), ModeSport.calquesMontres(r))
        val s = ModeSport.calquesMontres(r.copy(mode = ModeCarte.SPORT))
        assertTrue(Calque.SENTIERS in s && Calque.PISTES in s)
    }

    @Test fun `Ville offers neither the sport layers nor the Randos tile, Sport offers everything`() {
        assertEquals(Calque.entries - Calque.SENTIERS - Calque.PISTES, ModeSport.calquesOfferts(ModeCarte.VILLE))
        assertEquals(Calque.entries.toList(), ModeSport.calquesOfferts(ModeCarte.SPORT))
        assertEquals(Categorie.entries - Categorie.RANDOS, ModeSport.categoriesOffertes(ModeCarte.VILLE))
        assertEquals(Categorie.entries.toList(), ModeSport.categoriesOffertes(ModeCarte.SPORT))
    }
}
