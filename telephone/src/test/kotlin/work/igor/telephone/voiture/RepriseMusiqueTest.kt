package work.igor.telephone.voiture

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.voiture.ecrans.MusiqueVue

/** La relance de la musique après « Parler » (conception du 6 décembre 2026, § 4) : le geste pur, et son moment. */
class RepriseMusiqueTest {
    private val joue = MusiqueVue("Deezer", "Le Phare", "Lune Rousse", joue = true)
    private val pause = joue.copy(joue = false)

    @Test fun `relancer seulement ce qui jouait et ne joue plus`() {
        assertEquals(Relance(CibleMusique.Locale), RepriseMusique.geste(joue, pause, CibleMusique.Locale, appelEnCours = false))
        assertEquals(Relance(CibleMusique.Telephone), RepriseMusique.geste(joue, null, CibleMusique.Telephone, appelEnCours = false))
        // Elle a repris seule : rien.
        assertNull(RepriseMusique.geste(joue, joue, CibleMusique.Locale, appelEnCours = false))
        // Elle ne jouait pas à l'appui sur « Parler » : on ne la lance jamais.
        assertNull(RepriseMusique.geste(pause, pause, CibleMusique.Locale, appelEnCours = false))
        assertNull(RepriseMusique.geste(null, null, CibleMusique.Locale, appelEnCours = false))
        // Pendant un appel : jamais.
        assertNull(RepriseMusique.geste(joue, pause, CibleMusique.Locale, appelEnCours = true))
        // Nulle part où l'envoyer.
        assertNull(RepriseMusique.geste(joue, pause, CibleMusique.Aucune, appelEnCours = false))
    }

    @Test fun `1,5 s apres, une fois, et la derniere demande remplace la precedente`() = runTest {
        var maintenant: MusiqueVue? = pause
        var appel = false
        val relances = mutableListOf<CibleMusique>()
        val r = RepriseMusique(this, { maintenant }, { appel }) { relances += it }
        val releve = ReleveMusique(joue, CibleMusique.Locale)

        r.apres(releve)
        advanceTimeBy(1_499); runCurrent()
        assertEquals(emptyList<CibleMusique>(), relances)
        advanceTimeBy(1); runCurrent()
        assertEquals(listOf(CibleMusique.Locale), relances)

        // Deux fins coup sur coup (« Arrêter » puis l'écran qui se ferme) : une seule relance.
        relances.clear()
        r.apres(releve); advanceTimeBy(1_000); runCurrent()
        r.apres(releve); advanceTimeBy(1_500); runCurrent()
        assertEquals(listOf(CibleMusique.Locale), relances)

        // Une nouvelle écoute avant l'heure : rien ne repart.
        relances.clear()
        r.apres(releve); advanceTimeBy(500); r.annule(); advanceTimeBy(5_000); runCurrent()
        assertEquals(emptyList<CibleMusique>(), relances)

        // Un appel arrivé entre-temps, ou la musique repartie seule : rien.
        appel = true
        r.apres(releve).join()
        appel = false; maintenant = joue
        r.apres(releve).join()
        assertEquals(emptyList<CibleMusique>(), relances)
    }

    @Test fun `une relance en panne ne casse rien`() = runTest {
        val r = RepriseMusique(this, { pause }, { false }) { throw IllegalStateException("lecteur parti") }
        r.apres(ReleveMusique(joue, CibleMusique.Locale)).join()
    }

    @Test fun `apres un ordre de pause ou un appel fait par Igor, la musique reste arretee`() {
        assertEquals(true, RepriseMusique.retenir("Igor, mets la musique en pause", listOf("Musique en pause")))
        assertEquals(true, RepriseMusique.retenir("Arrête la musique", listOf("Lecture arrêtée")))
        assertEquals(true, RepriseMusique.retenir("appelle Paul", listOf("Appel de Paul")))
        // Une autre action (la lumière) : la musique reprend.
        assertEquals(false, RepriseMusique.retenir("allume la lumière du salon", listOf("Lumière allumée")))
        // Une réponse sans action (« quelle heure est-il ? ») : la musique reprend.
        assertEquals(false, RepriseMusique.retenir("mets en pause", emptyList()))
        assertEquals(false, RepriseMusique.retenir(null, listOf("x")))
    }
}
