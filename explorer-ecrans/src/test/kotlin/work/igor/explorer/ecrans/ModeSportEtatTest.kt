package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte

@OptIn(ExperimentalCoroutinesApi::class)
class ModeSportEtatTest {
    @Test fun `the switch is kept, and goes to the map with its layers, then back to Ville`() = runTest {
        val gardes = mutableListOf<ReglagesCarte>()
        val e = ExplorerEtat(ReglagesCarte(), garde = { gardes += it })
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, horloge = { 0L }, heureLocale = { 13 }).suis() }
        runCurrent()
        assertEquals(false, c.sport)
        assertEquals(ModeCarte.VILLE, e.carte.mode.value)

        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(ModeCarte.SPORT, e.carte.mode.value)
        assertEquals(ModeCarte.SPORT, gardes.last().mode)
        assertEquals(true, c.sport)
        assertTrue(Calque.SENTIERS !in c.calques && Calque.PISTES in c.calques && Calque.RELIEF in c.calques)
        assertFalse(Calque.TRAFIC in c.calques)
        // Les courbes de niveau : éteintes en Sport (croquis 178), remises discrètes par le réglage, gardé.
        assertEquals(false, c.randonnee?.courbes)
        e.carte.courbesSport(true); runCurrent()
        assertEquals(true, c.randonnee?.courbes); assertEquals(true, c.randonnee?.discretes); assertTrue(gardes.last().courbesSport)
        e.carte.courbesSport(false); runCurrent()
        assertEquals(false, c.randonnee?.courbes)

        // Le même mode deux fois : rien de plus pour la carte.
        val avant = c.journal.count { it.startsWith("sport") }
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(avant, c.journal.count { it.startsWith("sport") })

        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertEquals(false, c.sport)
        assertEquals(ReglagesCarte.PAR_DEFAUT, c.calques)
        assertEquals(false, c.randonnee?.courbes)
    }

    @Test fun `Explorer opened in Sport shows Sport at once`() = runTest {
        val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT))
        val c = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, c, horloge = { 0L }, heureLocale = { 13 }).suis() }
        runCurrent()
        assertEquals(true, c.sport)
        assertTrue(Calque.PISTES in c.calques)
    }

    /** Croquis 200 : la nuit seule pour Explorer sur le téléphone ; la carte Sport et les cartes sans bloc gardent le soleil. */
    @Test fun `avec le bloc, Explorer reste a la nuit en plein jour, pas la carte Sport`() = runTest {
        fun ouvre(avecBloc: Boolean, mode: ModeCarte) = ExplorerEtat(ReglagesCarte(mode = mode)).also { e ->
            val c = CarteFactice(); if (avecBloc) c.bloc = work.igor.explorer.ecrans.bloc.FauxMoteurBloc()
            backgroundScope.launch { LiaisonCarte(e, c, horloge = { 0L }, heureLocale = { 13 }).suis() }
            runCurrent()
        }.carte.lumiere.value
        assertEquals(work.igor.commun.explorer.Eclairage.NUIT, ouvre(true, ModeCarte.VILLE))
        assertEquals(work.igor.commun.explorer.Eclairage.JOUR, ouvre(true, ModeCarte.SPORT))
        assertEquals(work.igor.commun.explorer.Eclairage.JOUR, ouvre(false, ModeCarte.VILLE))
    }
}
