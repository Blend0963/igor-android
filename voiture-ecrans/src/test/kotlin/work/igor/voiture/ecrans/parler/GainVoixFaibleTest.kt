package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le gain de l'autoradio (retour d'essai : la jauge ne monte jamais, crêtes de 30 à 240) : appris sur le bruit des
 * 400 premières millisecondes, il ne touche que ce que voient la jauge et la fin de phrase. Crêtes inventées.
 */
class GainVoixFaibleTest {
    /** Lit chaque morceau (amplitude brute, durée) toutes les 100 ms ; [bruit] fait varier un peu le son. */
    private fun ecoute(gain: GainVoixFaible?, vararg morceaux: Pair<Int, Long>, chaque: (LectureMicro) -> Unit = {}): LectureMicro {
        val e = EcouteMicro()
        var t = 0L
        var l = LectureMicro.REPOS
        var i = 0
        for ((amp, ms) in morceaux) {
            val fin = t + ms
            while (t < fin) {
                t += 100
                // Le premier appel de getMaxAmplitude rend souvent 0 ; ensuite, ±5 autour de l'amplitude.
                val brut = if (t == 100L) 0 else amp + listOf(-5, 0, 5)[i++ % 3]
                l = e.lit(gain?.applique(brut, t) ?: brut, t)
                chaque(l)
                if (l.verdict != Verdict.Continue) return l
            }
        }
        return l
    }

    @Test fun `sans gain, une voix faible (bruit 20, voix 150) n'est jamais entendue - le defaut constate`() {
        assertEquals(Verdict.Rien, ecoute(null, 20 to 1_000L, 150 to 2_000L, 20 to 5_000L).verdict)
    }

    @Test fun `avec le gain, la voix faible est entendue, la jauge monte, et la phrase finit`() {
        var auDessus = false
        val l = ecoute(GainVoixFaible(), 20 to 1_000L, 150 to 2_000L, 20 to 5_000L) { if (it.niveau > 0.2f && it.niveau >= it.seuil) auDessus = true }
        assertEquals(Verdict.Fini, l.verdict)
        assertTrue("la jauge doit monter au-dessus du seuil", auDessus)
    }

    @Test fun `avec le gain, le silence (bruit 20) n'est pas pris pour une voix`() {
        assertEquals(Verdict.Rien, ecoute(GainVoixFaible(), 20 to 8_000L).verdict)
        // Même un bruit qui remonte un peu après l'apprentissage (20 puis 35).
        assertEquals(Verdict.Rien, ecoute(GainVoixFaible(), 20 to 500L, 35 to 8_000L).verdict)
    }

    @Test fun `le gain - borne, et nul pour un micro normal`() {
        fun apprend(bruit: Int): GainVoixFaible = GainVoixFaible().also { g -> for (t in 100L..500L step 100) g.applique(bruit, t) }
        assertEquals(6.0, apprend(20).gain!!, 0.001)
        assertEquals(6.0, apprend(0).gain!!, 0.001)
        assertEquals(3.0, apprend(50).gain!!, 0.001)
        assertEquals(1.0, apprend(400).gain!!, 0.001)
        // Un micro normal : rien ne change.
        val g = apprend(400)
        assertEquals(3_000, g.applique(3_000, 600))
        // Jamais au-delà de 32 767.
        assertEquals(32_767, apprend(0).applique(20_000, 600))
    }

    @Test fun `pendant l'apprentissage, le son passe tel quel`() {
        val g = GainVoixFaible()
        assertEquals(20, g.applique(20, 100))
        assertEquals(25, g.applique(25, 300))
        assertEquals(null, g.gain)
        assertEquals(150, g.applique(25, 500))
    }
}
