package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EcouteMicroTest {
    /** Donne `amp` toutes les 100 ms pendant `ms`, morceau après morceau ; rend la dernière lecture et son heure. */
    private fun ecoute(e: EcouteMicro, vararg morceaux: Pair<Int, Long>, chaque: (LectureMicro) -> Unit = {}): Pair<LectureMicro, Long> {
        var t = 0L
        var l = LectureMicro.REPOS
        for ((amp, ms) in morceaux) {
            val fin = t + ms
            while (t < fin) {
                t += 100
                l = e.lit(amp, t)
                chaque(l)
                if (l.verdict != Verdict.Continue) return l to t
            }
        }
        return l to t
    }

    @Test fun `une piece calme, une voix, puis le calme - fini apres la pause, comme le telephone`() {
        val (l, t) = ecoute(EcouteMicro(), 300 to 600L, 4000 to 1500L, 300 to 3000L)
        assertEquals(Verdict.Fini, l.verdict)
        assertEquals(600L + 1500 + 100 + 1200, t)
    }

    @Test fun `une voiture bruyante est apprise, la voix au-dessus reste entendue`() {
        assertEquals(Verdict.Fini, ecoute(EcouteMicro(), 2500 to 600L, 9000 to 1500L, 2500 to 3000L).first.verdict)
    }

    @Test fun `un claquement n'est pas une voix`() {
        assertEquals(Verdict.Rien, ecoute(EcouteMicro(), 300 to 600L, 9000 to 100L, 300 to 8000L).first.verdict)
    }

    @Test fun `parler sans fin s'arrete a 20 s`() {
        val (l, t) = ecoute(EcouteMicro(), 300 to 600L, 5000 to 30_000L)
        assertEquals(Verdict.Fini, l.verdict)
        assertEquals(20_100L, t)
    }

    @Test fun `micro faible - sous le seuil plus d'une seconde, c'est dit (ambre)`() {
        val vus = mutableListOf<Pair<Long, Boolean>>()
        var t = 0L
        val e = EcouteMicro(Sensibilite.MoinsSensible)
        ecoute(e, 300 to 600L, 600 to 2000L) { t += 100; vus += t to it.faible }
        assertFalse(vus.first { it.first == 1_300L }.second)
        assertTrue(vus.first { it.first == 1_700L }.second)
    }

    @Test fun `une voix bien entendue n'est jamais faible`() {
        ecoute(EcouteMicro(), 300 to 600L, 4000 to 1500L) { assertFalse(it.faible) }
    }

    @Test fun `automatique - une voix faible fait baisser le seuil jusqu'a l'entendre`() {
        val (l, _) = ecoute(EcouteMicro(Sensibilite.Automatique), 300 to 600L, 600 to 3000L, 300 to 3000L)
        assertEquals(Verdict.Fini, l.verdict)
    }

    @Test fun `moins sensible - la meme voix faible n'est pas prise`() {
        assertEquals(Verdict.Rien, ecoute(EcouteMicro(Sensibilite.MoinsSensible), 300 to 600L, 600 to 3000L, 300 to 3000L).first.verdict)
    }

    @Test fun `plus sensible - la voix faible est prise tout de suite`() {
        var premier = -1L
        var t = 0L
        val (l, _) = ecoute(EcouteMicro(Sensibilite.PlusSensible), 300 to 600L, 600 to 3000L, 300 to 3000L) { t += 100; if (it.entendu && premier < 0) premier = t }
        assertEquals(Verdict.Fini, l.verdict)
        assertTrue("entendue à $premier ms", premier in 600L..1_100L)
    }

    @Test fun `le seuil montre suit la sensibilite, le niveau suit la voix`() {
        fun seuil(s: Sensibilite) = ecoute(EcouteMicro(s), 300 to 600L).first.seuil
        assertTrue(seuil(Sensibilite.PlusSensible) < seuil(Sensibilite.Automatique))
        assertTrue(seuil(Sensibilite.Automatique) < seuil(Sensibilite.MoinsSensible))
        for (s in Sensibilite.entries) assertTrue(seuil(s) in 0f..1f)
        assertEquals(0f, ecoute(EcouteMicro(), 200 to 600L).first.niveau)
        assertTrue(ecoute(EcouteMicro(), 300 to 300L, 20_000 to 300L).first.niveau > 0.9f)
    }

    @Test fun `la sensibilite se garde en un mot`() {
        for (s in Sensibilite.entries) assertEquals(s, Sensibilite.de(s.mot))
        assertEquals(Sensibilite.Automatique, Sensibilite.de(null))
        assertEquals(Sensibilite.Automatique, Sensibilite.de("n'importe"))
    }

    // Croquis 158, C : en voiture, 0,9 s de calme finit la phrase, 12 s au plus.
    @Test fun `en voiture - fini apres 0,9 s de calme, 12 s au plus`() {
        val (l, t) = ecoute(EcouteMicro.voiture(), 300 to 600L, 4000 to 1500L, 300 to 3000L)
        assertEquals(Verdict.Fini, l.verdict)
        assertEquals(600L + 1500 + 100 + 900, t)
        val (l2, t2) = ecoute(EcouteMicro.voiture(), 300 to 600L, 5000 to 30_000L)
        assertEquals(Verdict.Fini, l2.verdict)
        assertEquals(12_100L, t2) // 12 s après la première lecture (100 ms)
    }

    @Test fun `en voiture - le texte du direct immobile 1 s apres une voix finit la phrase`() {
        val f = FinParTexte()
        assertFalse(f.lit("Trouve", entendu = true, aMs = 1_000))
        assertFalse(f.lit("Trouve-moi une station", entendu = true, aMs = 1_500))
        assertFalse(f.lit("Trouve-moi une station", entendu = true, aMs = 2_400))
        assertTrue(f.lit("Trouve-moi une station", entendu = true, aMs = 2_500))
        // Sans voix entendue, ou sans texte : jamais.
        val g = FinParTexte()
        assertFalse(g.lit("bruit", entendu = false, aMs = 0)); assertFalse(g.lit("bruit", entendu = false, aMs = 5_000))
        val h = FinParTexte()
        assertFalse(h.lit(null, entendu = true, aMs = 0)); assertFalse(h.lit(" ", entendu = true, aMs = 5_000))
    }

    @Test fun `Envoyer ne fait rien tant que rien n'est entendu`() {
        assertFalse(ReglesParler.envoiPossible(EtatParler.Ecoute(LectureMicro.REPOS)))
        assertTrue(ReglesParler.envoiPossible(EtatParler.Ecoute(LectureMicro.REPOS, phrase = "quel temps")))
        assertTrue(ReglesParler.envoiPossible(EtatParler.Ecoute(LectureMicro.REPOS.copy(entendu = true))))
    }
}
