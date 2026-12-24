package work.igor.explorer.ecrans.bloc

import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.CameraBloc
import work.igor.commun.explorer.bloc.FamilleBloc
import work.igor.commun.explorer.bloc.FormeTelephone
import work.igor.commun.explorer.bloc.HautBloc
import work.igor.commun.explorer.bloc.NomCarte
import work.igor.commun.explorer.bloc.SceneBloc

@OptIn(ExperimentalCoroutinesApi::class)
class PiloteBlocTest {
    private val ici = PointGeo(48.8568, 2.3480)
    private val musee = Lieu("m", PointGeo(48.8580, 2.3500), "", "museum", "Musée", 1)
    private val gare = Lieu("g", PointGeo(48.8570, 2.3470), "", "station", "Gare", 1)

    private class Banc(val m: FauxMoteurBloc, val p: PiloteBloc) { var images = 0 }
    private fun TestScope.banc(m: FauxMoteurBloc = FauxMoteurBloc(tousLieux = listOf(musee, gare)), animer: Boolean = true): Banc {
        val b = Banc(m, PiloteBloc(m) { animer })
        backgroundScope.launch { b.p.vis { delay(16); b.images++; currentTime } }
        advanceTimeBy(400); runCurrent(); return b
    }
    private fun TestScope.passe(ms: Long) { advanceTimeBy(ms); runCurrent() }

    @Test fun `au repos, plus aucune image`() = runTest {
        val b = banc(); val n = b.images
        passe(5_000); assertEquals(n, b.images)
        assertEquals(CameraBloc.PENTE, b.m.v.pente, 1e-6); assertEquals(402.0, b.m.v.marges.bas, 0.0)
    }

    @Test fun `un monument trop haut recule la ville une fois la carte posee, la ville plein ecran l'oublie`() = runTest {
        val m = FauxMoteurBloc(tousLieux = listOf(musee)); val b = banc(m); m.tousHauts = listOf(HautBloc(PointGeo(48.8582, 2.3465), 330.0))
        b.p.doigt(DoigtBloc.GLISSE); b.p.cameraBougee(); passe(400); assertEquals(14.85, b.m.v.zoom, 1e-9)
        b.p.doigt(DoigtBloc.LACHE); passe(200); b.p.repos(); passe(4_000)
        val s = b.p.camera.reculVoulu; assertTrue("$s", s in .5..0.95); assertEquals(14.85 + kotlin.math.log2(s), b.m.v.zoom, 2e-3)
        val n = b.images; b.p.repos(); passe(3_000); assertEquals(s, b.p.camera.reculVoulu, 0.0); assertTrue(b.images - n < 20)
        // Un lieu choisi tout près : le vol arrive à la bonne taille, sans second mouvement.
        b.p.choisit(musee); passe(2_500); val z = b.m.v.zoom; b.p.repos(); passe(2_000); assertEquals(z, b.m.v.zoom, 5e-3); b.p.choisit(null); passe(1_000)
        val r = b.p.camera.reculVoulu; val z2 = b.m.v.zoom; b.p.range(true); passe(3_000); assertEquals(z2 - kotlin.math.log2(r) + CameraBloc.PLUS_PRES, b.m.v.zoom, 5e-3)
    }

    @Test fun `le volet range ouvre la ville sans a-coup, puis se repose`() = runTest {
        val b = banc(); b.p.range(true); var avant = 0.0; var saut = 0.0
        repeat(80) { passe(16); saut = maxOf(saut, abs(b.p.part - avant)); avant = b.p.part }
        assertEquals(1.0, b.p.part, 1e-6); assertTrue("$saut", saut < 0.07)
        assertEquals(15.30, b.m.v.zoom, 1e-3); assertEquals(170.0, b.m.v.marges.bas, 1e-6); assertTrue(b.p.forme.sansBord)
        val n = b.images; passe(3_000); assertEquals(n, b.images)
        b.p.range(false); passe(1_500); assertEquals(14.85, b.m.v.zoom, 1e-3); assertEquals(0.0, b.p.part, 1e-6)
    }

    @Test fun `un volet plus court rend sa place au bloc, en douceur, sans toucher au zoom`() = runTest {
        val b = banc(); passe(3_000); val z = b.m.v.zoom; val c = b.m.v.centre
        b.p.basVolet(230.0); var avant = b.m.v.marges.bas; var saut = 0.0
        repeat(60) { passe(16); saut = maxOf(saut, abs(b.m.v.marges.bas - avant)); avant = b.m.v.marges.bas }
        assertEquals(230.0, b.m.v.marges.bas, 1e-6); assertTrue("$saut", saut < 15); assertEquals(z, b.m.v.zoom, 1e-6); assertEquals(c.lat, b.m.v.centre.lat, 1e-9)
        passe(2_000); val n = b.images; b.p.basVolet(232.0); passe(2_000); assertEquals(n, b.images); assertEquals(230.0, b.m.v.marges.bas, 1e-6)
        // Un volet minuscule ne fait pas plonger le bloc ; un volet immense ne le pousse pas plus haut qu'au croquis.
        b.p.basVolet(60.0); passe(2_000); assertEquals(CameraBloc.BAS_VOLET_MIN, b.m.v.marges.bas, 1e-6)
        b.p.basVolet(700.0); passe(2_000); assertEquals(402.0, b.m.v.marges.bas, 1e-6)
    }

    @Test fun `le doigt sur la carte, le bloc attend qu'il la rende pour se recentrer`() = runTest {
        val b = banc(); passe(3_000)
        b.p.doigt(DoigtBloc.GLISSE); b.p.basVolet(230.0); passe(1_000); assertEquals(402.0, b.m.v.marges.bas, 1e-6)
        b.p.doigt(DoigtBloc.LACHE); passe(200); b.p.repos(); passe(2_000); assertEquals(230.0, b.m.v.marges.bas, 1e-6)
    }

    @Test fun `le volet monte et redescend sans toucher au bloc`() = runTest {
        val b = banc(); passe(3000)
        b.p.leve(-10.0); assertEquals(-10.0, b.p.leve!!, 1e-9)
        b.p.leveFini(-10.0); assertFalse(b.p.monte); assertEquals(null, b.p.leve)
        b.p.leve(-60.0); b.p.leveFini(-60.0); assertTrue(b.p.monte)
        b.p.leveFini(20.0); assertTrue(b.p.monte)
        assertFalse(b.p.ville); assertEquals(0.0, b.p.part, 1e-9)
        b.p.leveFini(60.0); assertFalse(b.p.monte)
        // La ville en plein écran : le volet repart d'en bas quand on le ressort.
        b.p.monte(true); b.p.range(true); assertFalse(b.p.monte)
        b.p.range(false); assertFalse(b.p.monte)
    }

    @Test fun `le doigt mene le volet et le lache`() = runTest {
        val b = banc(); var ferme = 0; b.p.surRange = { ferme++ }
        b.p.tire(.4); passe(40); assertEquals(.4, b.p.part, 1e-6); assertFalse(b.p.ville)
        b.p.lache(.002); passe(1_000); assertTrue(b.p.ville); assertEquals(1, ferme); assertEquals(1.0, b.p.part, 1e-6)
        b.p.tire(.8); passe(40); b.p.lache(0.0); passe(1_000); assertTrue(b.p.ville)
    }

    @Test fun `toucher un quartier y descend, la Terre s'atteint en ouvrant d'abord le bloc`() = runTest {
        val b = banc(); var parti = 0; b.p.surDepart = { parti++ }
        b.p.echelle(3)
        // Le bloc s'ouvre avant de s'éloigner : jamais incliné sous le zoom 6.
        repeat(400) { passe(16); if (b.m.v.zoom < 6) assertEquals(0.0, b.m.v.pente, 0.6) }
        assertEquals(.75, b.m.v.zoom, 1e-3); assertEquals(0.0, b.m.v.cap, 1e-6); assertEquals(1, parti)
        b.p.touche(NomPose("Paris", ici, descend = CameraBloc.ZOOMS[0])); passe(4_000)
        assertEquals(14.85, b.m.v.zoom, 1e-3); assertEquals(CameraBloc.PENTE, b.m.v.pente, .1); assertEquals(CameraBloc.CAP, b.m.v.cap, .01)
    }

    @Test fun `un lieu choisi, puis lache`() = runTest {
        val b = banc(); passe(200)
        assertEquals(listOf("Musée"), b.p.noms.map { it.nom }); assertEquals(FamilleBloc.A_VOIR, b.p.famille)
        b.p.choisit(gare); passe(3_000)
        assertEquals(FamilleBloc.TRANSPORTS, b.p.famille); assertEquals(gare.position.lat, b.m.v.centre.lat, 1e-9); assertEquals(CameraBloc.ZOOM_LIEU, b.m.v.zoom, 1e-6)
        assertEquals(gare, b.p.noms.first().lieu); assertEquals(FamilleBloc.TRANSPORTS.rouge, b.m.aspects.last().rouge)
        b.p.choisit(null); passe(1_000); assertNull(b.p.choisi)
    }

    /** Relevé sur le téléphone : en plein écran, glisser la carte ramenait le bloc. */
    @Test fun `la carte ne touche jamais au volet, ni glissee ni pincee`() = runTest {
        val b = banc(); var ordres = 0; b.p.surRange = { ordres++ }
        for (ville in listOf(true, false)) {
            b.p.range(ville); passe(1_000); val avant = ordres
            for (z in listOf(12.0, 9.0, 14.0, 16.5, 18.0)) for (d in listOf(DoigtBloc.GLISSE, DoigtBloc.PINCE)) {
                b.p.doigt(d); b.m.pose(zoom = z); b.p.cameraBougee(); passe(50); b.p.doigt(DoigtBloc.LACHE); passe(600); b.p.repos(); passe(600)
                assertEquals("$d à $z", ville, b.p.ville)
            }
            assertEquals(avant, ordres)
        }
    }

    @Test fun `l'itineraire se cadre a plat, nord en haut, dans la place libre`() = runTest {
        val b = banc(); b.p.scene(SceneBloc.ITINERAIRE); b.p.cadre(listOf(ici, musee.position)); b.p.bouts(listOf(NomPose("Départ", ici), NomPose("Musée", musee.position))); passe(2_000)
        assertEquals(0.0, b.m.v.pente, .05); assertEquals(0.0, b.m.v.cap, 1e-6); assertEquals(425.0, b.m.v.marges.bas, 0.0); assertTrue(b.p.forme.sansBord)
        for (q in listOf(ici, musee.position)) { val e = b.m.v.ecran(q)!!; assertTrue("$e", e.x in 20.0..391.0 && e.y in 120.0..495.0) }
        assertEquals(listOf("Départ", "Musée"), b.p.noms.map { it.nom })
        b.p.scene(SceneBloc.EXPLORER); passe(3_000); assertEquals(CameraBloc.PENTE, b.m.v.pente, .05); assertEquals(0.0, b.p.forme.part, 1e-3)
    }

    @Test fun `en route, la camera est au guidage`() = runTest {
        val b = banc(); b.p.scene(SceneBloc.GUIDAGE); val n = b.m.poses; passe(3_000)
        assertEquals(n, b.m.poses); assertEquals(330.0, b.m.enRoute!!.haut, 0.0); assertTrue(b.p.forme.sansBord)
        b.p.eclaireRoute(ici, musee.position); assertEquals(2, b.m.aspects.last().lieux.size)
        b.p.telephone(FormeTelephone.DEPLIE); assertEquals(395.0, b.m.enRoute!!.droite, 0.0)
        b.p.scene(SceneBloc.EXPLORER); assertNull(b.m.enRoute)
    }

    @Test fun `la position suivie recentre, sauf si l'on regarde ailleurs`() = runTest {
        val b = banc(); val la = PointGeo(48.8600, 2.3520); b.p.position(ici); b.p.suis(); passe(2_000)
        b.p.position(la); passe(1_200); assertEquals(la.lat, b.m.v.centre.lat, 1e-9)
        b.p.lacheSuivi(); b.p.position(ici); passe(1_200); assertEquals(la.lat, b.m.v.centre.lat, 1e-9)
    }

    @Test fun `2D couche le bloc, 3D le releve`() = runTest {
        val b = banc(); b.p.bascule2D(); assertTrue(b.p.deuxD); passe(1_500)
        assertEquals(0.0, b.m.v.pente, .05); assertEquals(0.0, b.m.v.cap, 1e-6)
        b.p.bascule2D(); passe(1_500); assertFalse(b.p.deuxD); assertEquals(CameraBloc.PENTE, b.m.v.pente, .05); assertEquals(CameraBloc.CAP, b.m.v.cap, 1e-6)
    }

    @Test fun `vu de haut, des quartiers, et le nom de la ville`() = runTest {
        val noms = listOf(NomCarte("Le Marais", PointGeo(48.859, 2.36), "settlement_subdivision", "neighbourhood", 5, "FR"), NomCarte("Paris", ici, "settlement", "city", 1, "FR"))
        val b = banc(FauxMoteurBloc(tousLieux = listOf(musee), tousNoms = noms)); passe(200); assertFalse(b.p.deHaut)
        b.p.echelle(1); passe(3_500)
        assertTrue(b.p.deHaut); assertEquals("Paris", b.p.ou!!.nom); assertEquals(1, b.p.ou!!.echelle); assertEquals(listOf("Le Marais"), b.p.noms.map { it.nom })
        // La liste du volet déplié reste celle du quartier que l'on vient de quitter.
        assertTrue(b.p.proches.isNotEmpty())
    }

    @Test fun `animations reduites, tout est en place tout de suite`() = runTest {
        val b = banc(animer = false); b.p.range(true); passe(60); assertEquals(1.0, b.p.part, 1e-6); b.p.echelle(3); passe(120); assertEquals(.75, b.m.v.zoom, 1e-6)
    }

    /** En campagne, la carte n'a presque rien : les lieux d'igor-geo comblent, sans jamais doubler les siens. */
    @Test fun `les lieux d'igor-geo completent ceux de la carte`() = runTest {
        val b = banc(FauxMoteurBloc(tousLieux = listOf(musee))); assertEquals(listOf("Musée"), b.p.proches.map { it.nom })
        b.p.complete(listOf(musee.copy(id = "geo:1", position = PointGeo(48.8584, 2.3500), nom = "musee"), Lieu("geo:2", PointGeo(48.8560, 2.3460), "", "castle", "Château", 2)))
        passe(200); assertEquals(setOf("Musée", "Château"), b.p.proches.map { it.nom }.toSet()); assertEquals(setOf("Musée", "Château"), b.p.noms.map { it.nom }.toSet())
    }

    @Test fun `une famille eteinte dans Lieux disparait du bloc, et revient`() = runTest {
        val b = banc(); val tout = work.igor.commun.explorer.FiltreTransports.TOUT
        assertEquals(FamilleBloc.A_VOIR, b.p.famille); assertEquals(listOf("Musée"), b.p.noms.map { it.nom })
        b.p.allume(setOf(work.igor.commun.explorer.Famille.TOURISME), tout); passe(200)
        assertFalse(FamilleBloc.A_VOIR in b.p.familles); assertEquals(FamilleBloc.TRANSPORTS, b.p.famille); assertEquals(listOf("Gare"), b.p.noms.map { it.nom })
        b.p.allume(setOf(work.igor.commun.explorer.Famille.TOURISME), setOf(work.igor.commun.explorer.ModeTransport.METRO)); passe(200); assertTrue(b.p.noms.isEmpty()); assertTrue(b.p.proches.isEmpty())
        b.p.allume(emptySet(), tout); passe(200); b.p.famille(FamilleBloc.A_VOIR); assertEquals(listOf("Musée"), b.p.noms.map { it.nom })
    }

    /** Les noms ne prennent pas le doigt : la carte le garde, et rend le toucher ici. */
    @Test fun `toucher un nom passe par la carte`() = runTest {
        val b = banc(); val touches = ArrayList<String>(); b.p.surNom = { touches += it.nom }
        val n = b.p.noms.single(); b.p.boite(n, 100.0, 200.0, 180.0, 242.0)
        assertTrue(b.p.touche(140.0, 210.0)); assertTrue(b.p.touche(97.0, 200.0)); assertFalse(b.p.touche(80.0, 210.0)); assertEquals(listOf("Musée", "Musée"), touches)
    }

    @Test fun `au guidage, la fleche et la prochaine manoeuvre s'eclairent`() = runTest {
        val b = banc(); b.p.scene(SceneBloc.GUIDAGE); b.p.eclaireRoute(ici, musee.position)
        assertEquals(listOf(ici, musee.position), b.m.aspects.last().lieux)
    }

    /** La carte regarde ailleurs (une fiche ouverte) : la liste reste rangée comme les distances écrites, depuis soi. */
    @Test fun `une station de la carte prend le prix de celle qui est au meme endroit, sinon aucun`() {
        fun prix(lat: Double, p: Double?) = work.igor.commun.explorer.guidage.LigneStation(work.igor.commun.explorer.guidage.StationService("$lat", PointGeo(lat, 2.3), "", ""), null, null, p, null, false)
        val lieu = Lieu("s", PointGeo(48.9, 2.3), "", "fuel", "Station", 1)
        assertEquals(1.7, stationDe(listOf(prix(48.9006, 1.9), prix(48.9002, 1.7)), lieu)?.prix)
        assertEquals(null, stationDe(listOf(prix(48.9010, 1.9), prix(48.9, null)), lieu))
    }

    @Test fun `les plus proches sont ranges depuis soi`() = runTest {
        val a = musee.copy(id = "a", nom = "Loin", position = PointGeo(48.8590, 2.3520)); val c = musee.copy(id = "c", nom = "Près", position = PointGeo(48.8569, 2.3481))
        val b = banc(FauxMoteurBloc(tousLieux = listOf(a, c))); b.p.position(ici); b.p.va(a.position, null); passe(3_000)
        assertEquals(listOf("Près", "Loin"), b.p.proches.map { it.nom })
    }
}
