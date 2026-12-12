package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PoliceCarte
import work.igor.explorer.ecrans.panneaux.eclairageAffiche
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.Touche
import java.time.ZoneOffset
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class EtatTest {
    // --- les réglages ---
    @Test fun `each change of the settings is kept`() {
        val gardes = mutableListOf<String>()
        val e = ExplorerEtat(ReglagesCarte(), garde = { gardes += it.enTexte() })
        e.carte.choisisTheme(ThemeCarte.MAPBOX)
        e.carte.choisisEclairage(Eclairage.CREPUSCULE)
        e.carte.choisisTheme(ThemeCarte.IGOR)
        e.carte.bascule(Calque.SENTIERS, true)
        e.carte.bascule(Calque.TRAFIC, false)
        e.carte.basculeVue3d()
        val r = e.carte.reglages.value
        // Le thème Igor choisi : l'éclairage de Mapbox reste gardé pour la prochaine fois.
        assertEquals(ThemeCarte.IGOR, r.theme); assertEquals(Eclairage.CREPUSCULE, r.eclairage); assertFalse(r.vue3d)
        assertEquals(setOf(Calque.TRAJETS, Calque.SENTIERS), r.calques)
        assertEquals(6, gardes.size)
        assertEquals(r, ReglagesCarte.lis(gardes.last()))
    }

    @Test fun `choosing a light means Mapbox's theme (Igor's has none)`() {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.IGOR))
        e.carte.choisisEclairage(Eclairage.AUBE)
        assertEquals(ThemeCarte.MAPBOX, e.carte.reglages.value.theme)
        assertEquals(Eclairage.AUBE, e.carte.reglages.value.eclairage)
    }

    @Test fun `choosing Jour on Lagune keeps Lagune`() {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.LAGUNE))
        e.carte.choisisEclairage(Eclairage.JOUR)
        assertEquals(ThemeCarte.LAGUNE, e.carte.reglages.value.theme)
        assertEquals(Eclairage.JOUR, e.carte.reglages.value.eclairage)
        val a = ExplorerEtat(ReglagesCarte(ThemeCarte.ARDOISE))
        a.carte.choisisEclairage(Eclairage.NUIT)
        assertEquals(ThemeCarte.ARDOISE, a.carte.reglages.value.theme)
    }

    @Test fun `choosing Aube on Lagune goes to Mapbox`() {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.LAGUNE))
        e.carte.choisisEclairage(Eclairage.AUBE)
        assertEquals(ThemeCarte.MAPBOX, e.carte.reglages.value.theme)
        assertEquals(Eclairage.AUBE, e.carte.reglages.value.eclairage)
    }

    @Test fun `an inherited Aube or Crepuscule shows as Jour or Nuit on Lagune, and is not rewritten`() {
        assertEquals(Eclairage.JOUR, eclairageAffiche(ThemeCarte.LAGUNE, Eclairage.AUBE))
        assertEquals(Eclairage.NUIT, eclairageAffiche(ThemeCarte.ARDOISE, Eclairage.CREPUSCULE))
        assertEquals(Eclairage.AUTO, eclairageAffiche(ThemeCarte.LAGUNE, Eclairage.AUTO))
        assertEquals(Eclairage.AUBE, eclairageAffiche(ThemeCarte.MAPBOX, Eclairage.AUBE))
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.MAPBOX, eclairage = Eclairage.AUBE))
        e.carte.choisisTheme(ThemeCarte.LAGUNE)
        assertEquals(Eclairage.AUBE, e.carte.reglages.value.eclairage) // gardé tel quel
        // Les pastilles proposées sur Lagune : Auto, Jour, Nuit.
        assertEquals(listOf(Eclairage.AUTO, Eclairage.JOUR, Eclairage.NUIT), ThemeCarte.LAGUNE.eclairagesProposes)
    }

    // --- les panneaux ---
    @Test fun `a tab of the bar opens its panel, a second touch closes it`() {
        val p = ExplorerEtat().panneaux
        assertNull(p.ouvert.value)
        p.bascule(Panneau.CALQUES); assertEquals(Panneau.CALQUES, p.ouvert.value)
        p.bascule(Panneau.LIEUX); assertEquals(Panneau.LIEUX, p.ouvert.value)
        p.bascule(Panneau.LIEUX); assertNull(p.ouvert.value)
    }

    @Test fun `back goes to the panel before, then closes`() {
        val p = ExplorerEtat().panneaux
        p.ouvre(Panneau.LIEUX)
        p.ouvre(Panneau.LIEU)
        assertTrue(p.retour()); assertEquals(Panneau.LIEUX, p.ouvert.value)
        assertTrue(p.retour()); assertNull(p.ouvert.value)
        assertFalse(p.retour())
    }

    @Test fun `the bar's five tabs, in the croquis' order`() {
        assertEquals(listOf("Stations", "Lieux", "Calques", "Trajets", "Voix"), Panneau.BARRE.map { it.nom })
    }

    // --- le mode trajet (socle) ---
    @Test fun `on the dock, the trip mode closes the panels and follows the road`() {
        val e = ExplorerEtat()
        e.panneaux.ouvre(Panneau.CALQUES)
        e.carte.basculeOrientation()
        e.passeEnMode(ModeExplorer.TRAJET)
        assertEquals(ModeExplorer.TRAJET, e.mode.value)
        assertNull(e.panneaux.ouvert.value)
        assertTrue(e.carte.suivi.value); assertEquals(Orientation.ROUTE, e.carte.orientation.value)
        e.passeEnMode(ModeExplorer.EXPLORATION)
        assertEquals(ModeExplorer.EXPLORATION, e.mode.value)
    }

    // --- la liaison avec la carte ---
    private fun ms(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 3, h, m, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
    private val paris = PointGeo(48.8566, 2.3522)

    @Test fun `the font choice reaches the map`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.LAGUNE))
        val c = CarteFactice()
        val l = LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 })
        backgroundScope.launch { l.suis() }
        runCurrent()
        assertTrue("police OSWALD" in c.journal)
        e.carte.choisisPolice(PoliceCarte.BARLOW); runCurrent()
        assertTrue("police BARLOW" in c.journal)
        assertEquals(PoliceCarte.BARLOW, e.carte.reglages.value.police)
    }

    @Test fun `going from Lagune to Igor sends the theme again`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.LAGUNE, eclairage = Eclairage.JOUR))
        val c = CarteFactice()
        val l = LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 })
        backgroundScope.launch { l.suis() }
        runCurrent()
        assertEquals(ThemeCarte.LAGUNE, c.theme); assertEquals(Eclairage.JOUR, c.eclairage)
        c.journal.clear()
        e.carte.choisisTheme(ThemeCarte.IGOR); runCurrent()
        assertTrue(c.journal.any { it.startsWith("theme IGOR") })
        assertEquals(Eclairage.NUIT, c.eclairage)
    }

    @Test fun `the map is given the settings at once, then each change`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.MAPBOX, eclairage = Eclairage.JOUR))
        val c = CarteFactice()
        val l = LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 })
        backgroundScope.launch { l.suis() }
        runCurrent()
        assertEquals(ThemeCarte.MAPBOX, c.theme); assertEquals(Eclairage.JOUR, c.eclairage)
        // 2D ou 3D : la carte suit le zoom d'elle-même ; rien ne lui est imposé tant que le bouton n'est pas touché.
        assertNull(c.vue3d)
        assertEquals(ReglagesCarte.PAR_DEFAUT, c.calques)
        assertTrue(c.suivi)
        // Le thème Igor : la nuit, quel que soit l'éclairage gardé.
        e.carte.choisisTheme(ThemeCarte.IGOR); runCurrent()
        assertEquals(ThemeCarte.IGOR, c.theme); assertEquals(Eclairage.NUIT, c.eclairage)
        e.carte.choisisTheme(ThemeCarte.MAPBOX); runCurrent()
        assertEquals(ThemeCarte.MAPBOX, c.theme); assertEquals(Eclairage.JOUR, c.eclairage)
        e.carte.choisisEclairage(Eclairage.AUBE); runCurrent()
        assertEquals(Eclairage.AUBE, c.eclairage)
        e.carte.basculeVue3d(); runCurrent()
        assertEquals(false, c.vue3d)
        // La carte s'est penchée seule (en zoomant) : le bouton propose la 2D, et la demande de nouveau.
        e.carte.cameraBougee(CameraCarte(paris, 16.0, 0.0, 60.0), parLeDoigt = true); runCurrent()
        assertTrue(e.carte.en3d.value)
        c.journal.clear()
        e.carte.basculeVue3d(); runCurrent()
        assertEquals(listOf("vue3d false"), c.journal.filter { it.startsWith("vue3d") })
        // À plat, vue de haut : le bouton 3D a le dernier mot.
        e.carte.cameraBougee(CameraCarte(paris, 9.0, 0.0, 0.0), parLeDoigt = true); runCurrent()
        assertFalse(e.carte.en3d.value)
        e.carte.basculeVue3d(); runCurrent()
        assertEquals(true, c.vue3d)
        // Les lieux du fond de carte : rien d'éteint, pas en voiture, pas d'insignes.
        assertEquals(Triple(emptySet<work.igor.commun.explorer.Famille>(), false, false), c.lieuxDuFond)
        e.chercher.couche.eteintes.value = setOf(work.igor.commun.explorer.Famille.MANGER); runCurrent()
        assertEquals(setOf(work.igor.commun.explorer.Famille.MANGER), c.lieuxDuFond!!.first)
        e.carte.bascule(Calque.TRANSPORTS, true); runCurrent()
        assertTrue(Calque.TRANSPORTS in c.calques)
    }

    @Test fun `the background places go into road mode during a car trip followed by the camera, not after a finger move`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.MAPBOX))
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c).suis() }
        runCurrent()
        assertFalse(c.enRoute)
        e.guidage.actif.value = true; runCurrent()
        assertTrue(c.enRoute)
        assertTrue(c.lieuxDuFond!!.second)
        // Le doigt déplace la carte : la carte habituelle ; le suivi repris : de nouveau en route.
        e.carte.arreteSuivi(); runCurrent()
        assertFalse(c.enRoute)
        e.carte.suivre(); runCurrent()
        assertTrue(c.enRoute)
        // À pied : jamais.
        e.itineraires.mode.value = work.igor.commun.explorer.guidage.ModeTrajet.A_PIED; runCurrent()
        assertFalse(c.enRoute)
    }

    @Test fun `auto light follows the sun once the position is known, and the minutes`() = runTest {
        var maintenant = ms(12, 0)
        val e = ExplorerEtat(ReglagesCarte(ThemeCarte.MAPBOX))
        val c = CarteFactice()
        val l = LiaisonCarte(e, c, horloge = { maintenant }, heureLocale = { 2 })
        backgroundScope.launch { l.suis() }
        runCurrent()
        assertEquals(Eclairage.NUIT, c.eclairage) // sans position : l'heure locale (2 h)
        c.recoit(PositionCarte(paris, 90.0, 10.0, 5.0, maintenant)); runCurrent()
        assertEquals(Eclairage.JOUR, c.eclairage)
        assertEquals(paris, e.carte.position.value!!.point)
        maintenant = ms(22, 0)
        advanceTimeBy(61_000); runCurrent()
        assertEquals(Eclairage.NUIT, c.eclairage)
        // Pas de nouvel appel tant que rien ne change.
        val n = c.journal.count { it.startsWith("theme") }
        advanceTimeBy(61_000); runCurrent()
        assertEquals(n, c.journal.count { it.startsWith("theme") })
    }

    @Test fun `Igor's theme stays black even at noon in the sun`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 }).suis() }
        runCurrent()
        c.recoit(PositionCarte(paris, 90.0, 10.0, 5.0, ms(12, 0))); runCurrent()
        assertEquals(ThemeCarte.IGOR, c.theme); assertEquals(Eclairage.NUIT, c.eclairage)
    }

    @Test fun `a finger on the map stops following, the button takes it back`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        runCurrent()
        c.glisse(); runCurrent()
        assertFalse(e.carte.suivi.value); assertFalse(c.suivi)
        e.carte.suivre(); runCurrent()
        assertTrue(c.suivi)
    }

    @Test fun `north up, then the road again`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        runCurrent()
        e.carte.basculeOrientation(); runCurrent()
        assertEquals(Orientation.NORD, c.orientation)
        e.carte.glisse(); runCurrent()
        e.carte.basculeOrientation(); e.carte.basculeOrientation(); runCurrent()
        assertTrue("nord" in c.journal)
    }

    @Test fun `touches reach the screens, by layer`() = runTest {
        val e = ExplorerEtat()
        val c = CarteFactice()
        val vues = mutableListOf<Touche>()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        backgroundScope.launch { e.touches.collect { vues += it } }
        runCurrent()
        c.touche(Couche.LIEUX, "n12"); c.toucheCarte(paris); c.appuieLongtemps(paris); runCurrent()
        assertEquals(listOf(Touche.Point(Couche.LIEUX, "n12"), Touche.Carte(paris), Touche.Long(paris)), vues)
    }

    // --- Retour, sans le moteur ---
    @Test fun `back on the routes cancels them at once, closing the sheet too, a bar tab too`() {
        val e = ExplorerEtat()
        e.panneaux.ouvre(Panneau.LIEU)
        e.itineraires.allerVers(PointGeo(48.9, 2.4), "Pontoise")
        e.panneaux.ouvre(Panneau.ITINERAIRES)
        e.itineraires.departDans.value = 7
        assertTrue(e.retour())
        assertEquals(Panneau.LIEU, e.panneaux.ouvert.value)
        assertNull(e.itineraires.destination.value)
        assertNull(e.itineraires.departDans.value)
        // La feuille fermée (glissée vers le bas) pendant le choix : le choix aussi.
        e.itineraires.allerVers(PointGeo(48.9, 2.4), "Pontoise")
        e.panneaux.ouvre(Panneau.ITINERAIRES)
        e.fermePanneaux()
        assertNull(e.panneaux.ouvert.value)
        assertNull(e.itineraires.destination.value)
        // Un onglet de la barre pendant le choix : le choix est abandonné, l'onglet s'ouvre.
        e.itineraires.allerVers(PointGeo(48.9, 2.4), "Pontoise")
        e.panneaux.ouvre(Panneau.ITINERAIRES)
        e.onglet(Panneau.STATIONS)
        assertEquals(Panneau.STATIONS, e.panneaux.ouvert.value)
        assertNull(e.itineraires.destination.value)
    }

    @Test fun `back during guidance asks first, a panel open is closed first`() {
        val e = ExplorerEtat()
        e.guidage.actif.value = true
        e.panneaux.ouvre(Panneau.VOIX)
        assertTrue(e.retour())
        assertNull(e.panneaux.ouvert.value)
        assertFalse(e.guidage.confirmeArret.value)
        assertTrue(e.retour())
        assertTrue(e.guidage.confirmeArret.value)
        e.guidage.continueLeGuidage()
        assertFalse(e.guidage.confirmeArret.value)
        assertTrue(e.guidage.actif.value)
        e.guidage.actif.value = false
        assertFalse(e.retour())
    }
}

private fun work.igor.explorer.ecrans.etat.EtatCarte.glisse() = arreteSuivi()
