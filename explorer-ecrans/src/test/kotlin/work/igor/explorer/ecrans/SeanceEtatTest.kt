package work.igor.explorer.ecrans

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.TraceSeance
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.LiaisonSeance
import work.igor.explorer.ecrans.etat.Panneau

/** Demande 10 : une séance de la montre ouverte dans Explorer (tracé coloré selon l'effort, relief allumé). Lieu inventé. */
class SeanceEtatTest {
    companion object {
        val TRACE = TraceSeance(
            id = "s-1-1000", titre = "Bords du lac", sousTitre = "10,4 km · 52:40 · coloré selon l'effort",
            points = (0..40).map { PointGeo(45.0 + it * 0.0004, 5.0 + 0.002 * kotlin.math.sin(it / 4.0)) },
            degrade = listOf(0.0 to "#59D0E0", 0.4 to "#D9C548", 0.8 to "#E2A94A", 1.0 to "#E0372F"),
            mode = ModeCouleur.Effort,
        )
    }

    @Test fun `la seance est dessinee en degrade, cadree, en 3D, le relief allume sans toucher aux reglages gardes`() = runTest {
        val gardes = mutableListOf<ReglagesCarte>()
        val e = ExplorerEtat(ReglagesCarte(calques = setOf(Calque.TRAFIC)), garde = { gardes += it })
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        backgroundScope.launch { LiaisonSeance(e, c).suis() }
        runCurrent()
        assertFalse(Calque.RELIEF in c.calques)

        e.seance.montre(TRACE); runCurrent()
        val l = c.lignes[Couche.SEANCE]!!.single()
        assertEquals(TRACE.points, l.points)
        assertEquals(TRACE.degrade, l.degrade)
        assertTrue(l.halo)
        assertEquals(TRACE.points, c.cadre)
        assertEquals(true, c.vue3d)
        assertEquals(setOf(Calque.TRAFIC, Calque.RELIEF), c.calques)
        assertFalse(c.suivi)
        // Le relief de la séance n'est pas un choix de la personne : rien n'est gardé.
        assertTrue(gardes.isEmpty())
        assertEquals(setOf(Calque.TRAFIC), e.carte.reglages.value.calques)

        e.seance.ferme(); runCurrent()
        assertEquals(emptyList<Any>(), c.lignes[Couche.SEANCE])
        assertEquals(setOf(Calque.TRAFIC), c.calques)
    }

    @Test fun `la seance est cadree sous les panneaux, en 3D, et la carte ne repart pas suivre la position`() = runTest {
        // Défaut du 11 décembre 2026 : la séance posée avant que la carte ne soit liée (l'ordre des LaunchedEffect) ;
        // la carte reprenait ensuite le suivi de la position, loin du tracé.
        val e = ExplorerEtat()
        val c = CarteFactice()
        e.seance.montre(TRACE)
        backgroundScope.launch { LiaisonSeance(e, c).suis() }
        runCurrent()
        backgroundScope.launch { LiaisonCarte(e, c, { 0L }, { 12 }).suis() }
        runCurrent()
        assertEquals(TRACE.points, c.cadre)
        assertEquals(LiaisonSeance.MARGES, c.margesCadre)
        assertEquals(true, c.cadreEn3d)
        assertFalse(e.carte.suivi.value)
        assertFalse(c.suivi)
        assertFalse(c.journal.contains("suivi true ROUTE"))
        // Le bandeau de la séance est en bas : plus de place réservée en bas qu'en haut.
        assertTrue(LiaisonSeance.MARGES.bas > LiaisonSeance.MARGES.haut)
    }

    @Test fun `Retour ferme d'abord un panneau, puis la seance`() {
        val e = ExplorerEtat()
        e.seance.montre(TRACE)
        e.panneaux.ouvre(Panneau.CALQUES)
        assertTrue(e.retour())
        assertEquals(TRACE, e.seance.vue.value)
        assertTrue(e.retour())
        assertNull(e.seance.vue.value)
        assertFalse(e.retour())
    }
}
