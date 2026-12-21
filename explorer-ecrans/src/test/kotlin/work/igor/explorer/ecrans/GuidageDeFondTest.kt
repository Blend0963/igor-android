package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.guidage.GuidageEnCours
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.CarteRelais
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.OrdreGuidage
import work.igor.explorer.ecrans.etat.SessionGuidage

/** Le guidage hors de l'écran : la carte relais, et la session tenue par le processus (un seul moteur). */
@OptIn(ExperimentalCoroutinesApi::class)
class GuidageDeFondTest {
    @After fun nettoie() { GuidageEnCours.publie(null); GuidageEnCours.arrete = null }

    private val p = PointGeo(48.85, 2.35)
    private fun ligne(id: String) = LigneCarte(id, listOf(p, PointGeo(48.86, 2.35)), "#2E9BD6")

    // --- la carte relais ---

    @Test fun sansCarteLeRelaisGardeCeQueLeGuidageDessine() {
        val r = CarteRelais()
        r.lignes(Couche.ITINERAIRE, listOf(ligne("route")))
        r.points(Couche.DESTINATION, listOf(PointCarte("destination", p, "#E5484D")))
        r.repere(true)
        r.zoomSuivi(16.3)
        r.cadre(listOf(p))   // sans carte : perdu, sans erreur

        val c = CarteFactice()
        r.attache(c)
        assertEquals(listOf("route"), c.lignes[Couche.ITINERAIRE]?.map { it.id })
        assertEquals(listOf("destination"), c.points[Couche.DESTINATION]?.map { it.id })
        assertTrue(c.fleche)
        assertEquals(16.3, c.zoomSuivi!!, 0.0)
        assertTrue("un cadre d'avant n'est pas rejoué", c.cadre.isEmpty())
    }

    @Test fun lesCouchesVidesNeSontPasRejouees() {
        val r = CarteRelais()
        r.lignes(Couche.ITINERAIRE, listOf(ligne("route")))
        r.lignes(Couche.ITINERAIRE, emptyList())
        val c = CarteFactice()
        r.attache(c)
        assertFalse(c.journal.any { it.startsWith("lignes") })
    }

    @Test fun attacheeLeRelaisTransmetEtDetacheIlSeTait() {
        val r = CarteRelais()
        val c = CarteFactice()
        r.attache(c)
        r.lignes(Couche.ITINERAIRE, listOf(ligne("a")))
        r.cadre(listOf(p, p))
        assertEquals(listOf("a"), c.lignes[Couche.ITINERAIRE]?.map { it.id })
        assertEquals(2, c.cadre.size)
        r.detache(c)
        r.lignes(Couche.ITINERAIRE, listOf(ligne("b")))
        assertEquals(listOf("a"), c.lignes[Couche.ITINERAIRE]?.map { it.id })
        // Une nouvelle carte (l'écran rouvert) reçoit le dernier état.
        val d = CarteFactice()
        r.attache(d)
        assertEquals(listOf("b"), d.lignes[Couche.ITINERAIRE]?.map { it.id })
    }

    @Test fun uneAncienneCarteNeDetachePasLaNouvelle() {
        val r = CarteRelais()
        val a = CarteFactice(); val b = CarteFactice()
        r.attache(a); r.attache(b)
        r.detache(a)
        r.lignes(Couche.ITINERAIRE, listOf(ligne("x")))
        assertEquals(listOf("x"), b.lignes[Couche.ITINERAIRE]?.map { it.id })
        assertNull(a.lignes[Couche.ITINERAIRE])
    }

    // --- la session : le moteur tenu par le processus ---

    /** Un moteur factice : il note sa carte et tourne jusqu'à être arrêté. */
    private class Moteur {
        var lances = 0
        var arretes = 0
        var carte: Carte? = null
        val lance: suspend (Carte) -> Unit = { c ->
            lances++; carte = c
            try { awaitCancellation() } finally { arretes++ }
        }
    }

    private fun TestScope.session(etat: ExplorerEtat, m: Moteur, positions: MutableList<Boolean>, fins: IntArray) =
        SessionGuidage(etat, backgroundScope, m.lance, positionDeFond = { positions += it }, surFin = { fins[0]++ })

    @Test fun uneSessionIgorSportNeTouchePasAuGuidageDExplorer() = runTest {
        // Explorer guide : son résumé est publié, son arrêt branché.
        val r = GuidageEnCours.resume("Le bureau", null)
        GuidageEnCours.publie(r)
        val arretExplorer: () -> Unit = {}
        GuidageEnCours.arrete = arretExplorer
        // Igor Sport s'ouvre (pas de guidage) puis se ferme : ni « pas de guidage », ni arrêt pris, ni effacé.
        val s = SessionGuidage(ExplorerEtat(), backgroundScope, Moteur().lance, publieGuidage = false)
        val c = CarteFactice()
        s.attache(c); s.demarre(); runCurrent()
        assertSame(r, GuidageEnCours.resume.value)
        assertSame(arretExplorer, GuidageEnCours.arrete)
        s.detache(c); runCurrent()
        assertTrue(s.finie)
        assertSame(r, GuidageEnCours.resume.value)
        assertSame(arretExplorer, GuidageEnCours.arrete)
    }

    @Test fun lEcranPartiSansGuidageLaSessionSeTermine() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        val c = CarteFactice()
        s.attache(c); s.demarre(); runCurrent()
        assertEquals(1, m.lances)
        assertTrue("le moteur dessine sur le relais", m.carte is CarteRelais)
        s.detache(c); runCurrent()
        assertTrue(s.finie)
        assertEquals(1, m.arretes)
        assertEquals(1, fins[0])
        assertFalse("jamais de position de fond sans guidage", pos.contains(true))
    }

    @Test fun lEcranPartiPendantLeGuidageLeMoteurContinueAvecLaPositionDeFond() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        val c = CarteFactice()
        s.attache(c); s.visible(true); s.demarre(); runCurrent()
        etat.guidage.actif.value = true; runCurrent()
        assertFalse("écran visible : la position vient de la carte", pos.lastOrNull() ?: false)
        // L'utilisateur passe à une autre application : l'activité s'arrête…
        s.visible(false); runCurrent()
        assertTrue("…la position de fond prend le relais", pos.last())
        // … puis Android la ferme.
        s.detache(c); runCurrent()
        assertFalse(s.finie)
        assertEquals(0, m.arretes)
        assertTrue(pos.last())
        // L'écran revient (le socle) : la même session, la position de la carte de nouveau.
        val d = CarteFactice()
        s.attache(d); s.visible(true); runCurrent()
        assertFalse(pos.last())
        assertEquals(1, m.lances)
        // Le guidage s'arrête écran parti : la session se termine.
        s.visible(false); s.detache(d); runCurrent()
        assertFalse(s.finie)
        etat.guidage.actif.value = false; runCurrent()
        assertTrue(s.finie)
        assertFalse(pos.last())
        assertEquals(1, m.arretes)
    }

    @Test fun lEcranRouvertRetrouveLeTraceDuGuidage() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        val c = CarteFactice()
        s.attache(c); s.demarre(); runCurrent()
        etat.guidage.actif.value = true; runCurrent()
        s.detache(c); runCurrent()
        m.carte!!.lignes(Couche.ITINERAIRE, listOf(ligne("route")))
        assertNull("l'ancienne carte ne reçoit plus rien", c.lignes[Couche.ITINERAIRE])
        val d = CarteFactice()
        s.attache(d)
        assertEquals(listOf("route"), d.lignes[Couche.ITINERAIRE]?.map { it.id })
    }

    @Test fun laSessionPublieLeGuidageEtLeFaitArreter() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        s.attache(CarteFactice()); s.demarre(); runCurrent()
        assertNull(GuidageEnCours.resume.value)
        etat.guidage.nomDestination.value = "Le bureau"
        etat.guidage.actif.value = true; runCurrent()
        assertEquals("Vers Le bureau", GuidageEnCours.resume.value?.texte)
        etat.guidage.bandeau.value = Bandeau("arrow-right", "300 m", "Tournez à droite"); runCurrent()
        assertEquals("300 m · Tournez à droite", GuidageEnCours.resume.value?.texte)
        assertNull("distance pas encore connue", GuidageEnCours.resume.value?.restantM)
        // La distance qui reste (pour le plafond du guidage à pied), arrondie à 10 m.
        etat.guidage.restant.value = Restant(1_234.0, 900.0, 0L, 0, null); runCurrent()
        assertEquals(1_230.0, GuidageEnCours.resume.value?.restantM)
        // « Arrêter » de la notification : l'ordre arrive au moteur comme celui de la carte.
        val ordre = backgroundScope.async { etat.itineraires.ordres.first() }
        runCurrent()
        assertTrue(GuidageEnCours.arreter())
        runCurrent()
        assertEquals(OrdreGuidage.Arreter, ordre.await())
        etat.guidage.actif.value = false; runCurrent()
        assertNull(GuidageEnCours.resume.value)
    }

    @Test fun retourConfirmeArreteCommeLeBoutonEtLaNotificationSEnVa() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        s.attache(CarteFactice()); s.demarre(); runCurrent()
        etat.guidage.nomDestination.value = "Le bureau"
        etat.guidage.actif.value = true; runCurrent()
        assertTrue(etat.retour())
        val ordre = backgroundScope.async { etat.itineraires.ordres.first() }
        runCurrent()
        etat.arreteLeGuidage(); runCurrent()
        assertEquals(OrdreGuidage.Arreter, ordre.await())
        assertFalse(etat.guidage.confirmeArret.value)
        // Le moteur arrête le guidage : la notification (et la trame de fin, par la même voie que le bouton) suivent.
        etat.guidage.actif.value = false; runCurrent()
        assertNull(GuidageEnCours.resume.value)
    }

    @Test fun laSessionTermineeRendLePont() = runTest {
        val etat = ExplorerEtat(); val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val s = session(etat, m, pos, fins)
        s.attache(CarteFactice()); s.demarre(); runCurrent()
        etat.guidage.actif.value = true; runCurrent()
        s.termine(); runCurrent()
        assertNull(GuidageEnCours.resume.value)
        assertNull(GuidageEnCours.arrete)
        assertFalse(GuidageEnCours.arreter())
        // Terminer deux fois ne refait rien.
        s.termine(); runCurrent()
        assertEquals(1, fins[0])
    }

    @Test fun uneAutreSessionNEffacePasLePontDeLaNouvelle() = runTest {
        val m = Moteur(); val pos = mutableListOf<Boolean>(); val fins = intArrayOf(0)
        val a = session(ExplorerEtat(), m, pos, fins)
        a.attache(CarteFactice()); a.demarre(); runCurrent()
        val etat = ExplorerEtat()
        val b = session(etat, Moteur(), pos, fins)
        b.attache(CarteFactice()); b.demarre(); runCurrent()
        val hook = GuidageEnCours.arrete
        a.termine(); runCurrent()
        assertSame(hook, GuidageEnCours.arrete)
    }
}
