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
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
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
        e.carte.bascule(Calque.SENTIERS, true)
        e.carte.bascule(Calque.TRAFIC, false)
        e.carte.basculeVue3d()
        val r = e.carte.reglages.value
        assertFalse(r.vue3d)
        assertEquals(setOf(Calque.TRAJETS, Calque.SENTIERS), r.calques)
        assertEquals(3, gardes.size)
        assertEquals(r, ReglagesCarte.lis(gardes.last()))
    }

    @Test fun `the relief is a plain switch, off by default and switched off again at each opening`() {
        val gardes = mutableListOf<String>()
        val e = ExplorerEtat(ReglagesCarte.lis(null), garde = { gardes += it.enTexte() })
        assertFalse(Calque.RELIEF in e.carte.reglages.value.calques)
        e.carte.bascule(Calque.RELIEF, true)
        assertTrue(Calque.RELIEF in e.carte.reglages.value.calques)
        // Le texte gardé ne le porte pas : relu à la prochaine ouverture, il est coupé.
        assertFalse(Calque.RELIEF in ReglagesCarte.lis(gardes.last()).calques)
        // L'état survit (guidage continué en arrière-plan) : l'ouverture le coupe quand même, le reste tel quel.
        e.carte.bascule(Calque.SENTIERS, true)
        e.carte.ouverture()
        assertEquals(setOf(Calque.TRAFIC, Calque.TRAJETS, Calque.SENTIERS), e.carte.reglages.value.calques)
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
        assertEquals("nord en haut à l'ouverture", Orientation.NORD, e.carte.orientation.value)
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

    @Test fun `the map is given the settings at once, then each change`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val c = CarteFactice()
        val l = LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 })
        backgroundScope.launch { l.suis() }
        runCurrent()
        // Mapbox seul, la lumière selon le soleil (sans position : l'heure locale, 13 h).
        assertEquals(Eclairage.JOUR, c.eclairage)
        // 2D ou 3D : la carte suit le zoom d'elle-même ; rien ne lui est imposé tant que le bouton n'est pas touché.
        assertNull(c.vue3d)
        assertEquals(ReglagesCarte.PAR_DEFAUT, c.calques)
        assertTrue(c.suivi)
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
        // Les lieux du fond de carte : rien d'éteint, pas en voiture, aucun carré couvert par igor-geo.
        assertEquals(Triple(emptySet<work.igor.commun.explorer.Famille>(), false, emptySet<String>()), c.lieuxDuFond)
        e.chercher.couche.eteintes.value = setOf(work.igor.commun.explorer.Famille.MANGER); runCurrent()
        assertEquals(setOf(work.igor.commun.explorer.Famille.MANGER), c.lieuxDuFond!!.first)
        e.carte.bascule(Calque.TRANSPORTS, true); runCurrent()
        assertTrue(Calque.TRANSPORTS in c.calques)
        // Le relief coupé : pas de courbes de niveau.
        assertEquals(work.igor.commun.explorer.VueRandonnee(sentiers = false, courbes = false), c.randonnee)
        // Le relief va au moteur comme un calque, sans condition d'usage, et allume les courbes de niveau.
        e.carte.bascule(Calque.RELIEF, true); runCurrent()
        assertEquals(true, c.randonnee?.courbes)
        assertTrue(Calque.RELIEF in c.calques)
        e.guidage.actif.value = true; runCurrent()
        assertTrue(Calque.RELIEF in c.calques)
        // Coupé de nouveau : les courbes s'en vont ; la couche raster des sentiers ne revient jamais (sentiers vectoriels).
        e.carte.bascule(Calque.RELIEF, false); runCurrent()
        assertEquals(false, c.randonnee?.courbes)
        e.carte.bascule(Calque.SENTIERS, true); runCurrent()
        assertEquals(work.igor.commun.explorer.VueRandonnee(sentiers = false, courbes = false), c.randonnee)
    }

    @Test fun `the route colours take the light the map shows, never AUTO`() = runTest {
        val e = ExplorerEtat()
        assertNull(e.carte.lumiere.value)
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 19 }).suis() }
        runCurrent()
        assertEquals(Eclairage.CREPUSCULE, e.carte.lumiere.value)
        assertEquals(Eclairage.CREPUSCULE, c.eclairage)
        // Midi à Paris, la position connue : le jour.
        c.recoit(PositionCarte(paris, 90.0, 10.0, 5.0, ms(12, 0))); runCurrent()
        assertEquals(Eclairage.JOUR, e.carte.lumiere.value)
    }

    @Test fun `Igor noir from the head unit - only in the car, at night colours, and back to the hour when it ends`() = runTest {
        val pont = work.igor.commun.guidage.PontGuidage.carteNoire
        try {
            val e = ExplorerEtat()
            val c = CarteFactice()
            backgroundScope.launch { LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 }).suis() }
            runCurrent()
            assertEquals(Eclairage.JOUR, c.eclairage); assertEquals(false, c.noire)
            // Le réglage choisi sur l'autoradio, mais pas d'écran déporté (Explorer ordinaire) : rien ne change.
            pont.value = true; runCurrent()
            assertEquals(Eclairage.JOUR, c.eclairage); assertEquals(false, c.noire)
            // Relié à la voiture (un trajet s'enregistre), l'autoradio écoutant ou non : la carte seule, tout noir, le tracé de nuit.
            e.trajetEnCours.debut.value = 1L; runCurrent()
            assertEquals(true, c.noire); assertEquals(Eclairage.NUIT, c.eclairage); assertEquals(Eclairage.NUIT, e.carte.lumiere.value)
            // « Selon l'heure » sur l'autoradio : la lumière du soleil revient.
            pont.value = false; runCurrent()
            assertEquals(false, c.noire); assertEquals(Eclairage.JOUR, c.eclairage)
            // De nouveau noir, puis le trajet finit (hors de la voiture) : la carte d'Explorer reprend l'heure.
            pont.value = true; runCurrent(); assertEquals(true, c.noire)
            e.trajetEnCours.debut.value = null; runCurrent()
            assertEquals(false, c.noire); assertEquals(Eclairage.JOUR, c.eclairage)
        } finally { pont.value = false }
    }

    @Test fun `the satellite view goes to the map at once, each change is kept`() = runTest {
        val gardes = mutableListOf<ReglagesCarte>()
        val e = ExplorerEtat(ReglagesCarte(satellite = true), garde = { gardes += it })
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, horloge = { ms(12, 0) }, heureLocale = { 13 }).suis() }
        runCurrent()
        assertTrue(c.satellite)
        e.carte.satellite(false); runCurrent()
        assertFalse(c.satellite)
        assertEquals(false, gardes.last().satellite)
        assertEquals(listOf("satellite true", "satellite false"), c.journal.filter { it.startsWith("satellite") })
        // Le relief coupé à l'ouverture ne touche pas la vue satellite.
        e.carte.satellite(true); e.carte.ouverture(); runCurrent()
        assertTrue(e.carte.reglages.value.satellite)
    }

    @Test fun `on the car screen the background shows the places of the car alone, whatever was ticked, guided or not`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(calques = ReglagesCarte.PAR_DEFAUT + work.igor.commun.explorer.Calque.RELIEF))
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c).suis() }
        runCurrent()
        assertEquals(true, c.randonnee?.courbes)
        e.chercher.couche.eteintes.value = setOf(work.igor.commun.explorer.Famille.VOITURE); runCurrent()
        e.trajetEnCours.debut.value = 1L; runCurrent()
        assertEquals(work.igor.commun.explorer.Famille.entries.toSet() - work.igor.commun.explorer.Famille.VOITURE, c.lieuxDuFond!!.first)
        assertTrue(c.enRoute); assertTrue(c.lieuxDuFond!!.second)
        assertEquals(false, c.randonnee?.courbes)
        // La carte déplacée au doigt : toujours la route seule.
        e.carte.arreteSuivi(); runCurrent()
        assertTrue(c.enRoute)
        // Hors de la voiture : ce que l'on avait choisi.
        e.trajetEnCours.debut.value = null; runCurrent()
        assertFalse(c.enRoute)
        assertEquals(setOf(work.igor.commun.explorer.Famille.VOITURE), c.lieuxDuFond!!.first)
        assertEquals(true, c.randonnee?.courbes)
    }

    @Test fun `the background places go into road mode during a car trip followed by the camera, not after a finger move`() = runTest {
        val e = ExplorerEtat()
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
        val e = ExplorerEtat()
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
        val n = c.journal.count { it.startsWith("lumiere") }
        advanceTimeBy(61_000); runCurrent()
        assertEquals(n, c.journal.count { it.startsWith("lumiere") })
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
        assertEquals(Orientation.NORD, c.orientation)
        c.glisse(); runCurrent()
        e.carte.basculeOrientation(); runCurrent(); e.carte.basculeOrientation(); runCurrent()
        assertTrue("nord" in c.journal)
    }

    @Test fun `la carte s'ouvre au nord et n'y tourne pas, le guidage la tourne, puis elle y revient`() = runTest {
        val e = ExplorerEtat(); val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        runCurrent()
        assertEquals(Orientation.NORD, c.orientation); assertFalse(c.rotation)
        c.glisse(); runCurrent()
        assertFalse("rien ne bouge sous le doigt", "nord" in c.journal)
        e.passeEnMode(ModeExplorer.TRAJET); runCurrent()
        assertEquals(Orientation.ROUTE, c.orientation); assertTrue(c.rotation)
        e.ouverture(); assertEquals("en route, rouvrir ne change rien", Orientation.ROUTE, e.carte.orientation.value)
        e.passeEnMode(ModeExplorer.EXPLORATION); runCurrent()
        assertEquals(Orientation.NORD, e.carte.orientation.value); assertFalse(c.rotation)
        // Le bouton la libère ; la prochaine ouverture la remet au nord.
        e.carte.basculeOrientation(); runCurrent(); assertTrue(c.rotation)
        e.ouverture(); assertEquals(Orientation.NORD, e.carte.orientation.value)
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
