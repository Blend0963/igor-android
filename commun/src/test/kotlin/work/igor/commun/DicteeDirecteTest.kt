package work.igor.commun

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** La dictée en direct (demande 13) : l'ordre des morceaux, le texte provisoire, la fin, le repli, l'annulation. */
@OptIn(ExperimentalCoroutinesApi::class)
class DicteeDirecteTest {
    /** Une fausse voie : rend les textes donnés, morceau après morceau, et retient ce qu'on lui a demandé. */
    private class FausseVoie(
        private val id: String? = "a1b2",
        private val textes: List<TexteDirect> = emptyList(),
        /** Le morceau n° [panneA] échoue (comme un 502 du site). */
        private val panneA: Int = -1,
        private val final: String = "Bonjour à tous.",
    ) : VoieDirecte {
        val morceaux = mutableListOf<Pair<Int, Int>>()
        var fins = 0
        val annules = mutableListOf<String>()
        override suspend fun ouvre() = id
        override suspend fun morceau(id: String, n: Int, pcm: ByteArray): TexteDirect {
            morceaux += n to pcm.size
            if (n == panneA) throw SiteException(502, "Transcription indisponible.")
            return textes.getOrElse(n) { textes.lastOrNull() ?: TexteDirect("", "") }
        }
        override suspend fun fin(id: String): String { fins++; return final }
        override suspend fun annule(id: String) { annules += id }
    }

    private class Secours {
        val appels = mutableListOf<Pair<Int, String>>()
        val f: suspend (ByteArray, String) -> String = { a, m -> appels += a.size to m; "texte du secours" }
    }

    /** [n] échantillons : 2 × [n] octets. */
    private fun voix(n: Int) = ShortArray(n) { (it % 200).toShort() }

    @Test fun `les morceaux partent dans l'ordre, de la taille voulue, le dernier a la fin`() = runTest {
        val v = FausseVoie()
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 100)
        d.demarre(this)
        repeat(7) { d.nourrit(voix(25)); advanceUntilIdle() } // 7 × 50 octets = 350 : trois morceaux de 100, puis 50 à la fin
        assertEquals(listOf(0 to 100, 1 to 100, 2 to 100), v.morceaux)
        assertEquals("Bonjour à tous.", d.termine())
        assertEquals(listOf(0 to 100, 1 to 100, 2 to 100, 3 to 50), v.morceaux)
        assertEquals(1, v.fins)
    }

    @Test fun `le morceau par defaut fait 400 ms de PCM 16 kHz`() {
        assertEquals(12_800, DicteeDirecte.MORCEAU)
    }

    @Test fun `le texte provisoire est remplace, jamais double`() = runTest {
        val v = FausseVoie(textes = listOf(TexteDirect("Bonjour", ""), TexteDirect("Bonjour à", "Bonjour"), TexteDirect("Bonjour à tous", "Bonjour à")))
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5)); advanceUntilIdle()
        assertEquals(EtatDictee.Ecoute("Bonjour", "", direct = true), d.etat.value)
        d.nourrit(voix(5)); advanceUntilIdle()
        assertEquals(EtatDictee.Ecoute("Bonjour à", "Bonjour", direct = true), d.etat.value)
        d.nourrit(voix(5)); advanceUntilIdle()
        assertEquals("Bonjour à tous", (d.etat.value as EtatDictee.Ecoute).texte)
        d.annule()
    }

    @Test fun `la partie confirmee ne recule jamais`() = runTest {
        val v = FausseVoie(textes = listOf(TexteDirect("Mets du lait", "Mets du"), TexteDirect("Mets du lait et", ""), TexteDirect("Mets", "")))
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 10)
        d.demarre(this)
        repeat(2) { d.nourrit(voix(5)); runCurrent() }
        assertEquals(EtatDictee.Ecoute("Mets du lait et", "Mets du", direct = true), d.etat.value)
        // Un texte plus court que la partie confirmée : la partie confirmée reste montrée.
        d.nourrit(voix(5)); advanceUntilIdle()
        val e = d.etat.value as EtatDictee.Ecoute
        assertEquals("Mets du", e.sur)
        assertTrue(e.texte.startsWith("Mets du"))
        d.annule()
    }

    @Test fun `fini donne le texte final du direct, sans secours`() = runTest {
        val v = FausseVoie(textes = listOf(TexteDirect("bonjour", "")))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        assertEquals("Bonjour à tous.", d.termine())
        assertEquals(EtatDictee.Pret("Bonjour à tous."), d.etat.value)
        assertTrue(s.appels.isEmpty())
    }

    @Test fun `un echec en route fait un seul repli, avec tout l'audio`() = runTest {
        val v = FausseVoie(textes = listOf(TexteDirect("un", "")), panneA = 1)
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(6) { d.nourrit(voix(5)); advanceUntilIdle() }
        // Après la panne, plus rien ne part au direct.
        assertEquals(listOf(0 to 10, 1 to 10), v.morceaux)
        assertEquals(false, (d.etat.value as EtatDictee.Ecoute).direct)
        assertEquals("texte du secours", d.termine())
        assertEquals(listOf(DicteeDirecte.ENTETE_WAV + 60 to "audio/wav"), s.appels)
        assertEquals(0, v.fins)
    }

    @Test fun `sans temps reel, tout l'enregistrement part au secours a la fin`() = runTest {
        val v = FausseVoie(id = null)
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(3) { d.nourrit(voix(5)) }
        advanceUntilIdle()
        assertEquals(false, (d.etat.value as EtatDictee.Ecoute).direct)
        assertEquals("texte du secours", d.termine())
        assertTrue(v.morceaux.isEmpty())
        assertEquals(listOf(DicteeDirecte.ENTETE_WAV + 30 to "audio/wav"), s.appels)
    }

    @Test fun `la fin du direct en panne passe au secours`() = runTest {
        val v = object : VoieDirecte {
            override suspend fun ouvre() = "x1"
            override suspend fun morceau(id: String, n: Int, pcm: ByteArray) = TexteDirect("a", "")
            override suspend fun fin(id: String): String = throw SiteException(502, "indisponible")
            override suspend fun annule(id: String) {}
        }
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        assertEquals("texte du secours", d.termine())
        assertEquals(1, s.appels.size)
    }

    @Test fun `annuler n'envoie rien`() = runTest {
        val v = FausseVoie(textes = listOf(TexteDirect("a", "")))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5)); advanceUntilIdle()
        d.annule()
        d.nourrit(voix(50)); advanceUntilIdle()
        assertEquals(listOf(0 to 10), v.morceaux)
        assertEquals(0, v.fins)
        assertTrue(s.appels.isEmpty())
        assertEquals(listOf("a1b2"), v.annules)
        assertEquals(EtatDictee.Annulee, d.etat.value)
    }

    @Test fun `rien d'enregistre, rien ne part`() = runTest {
        val s = Secours()
        val d = DicteeDirecte(null, s.f)
        assertEquals("", d.termine())
        assertTrue(s.appels.isEmpty())
    }

    @Test fun `le WAV du secours a l'en-tete 16 kHz mono 16 bits`() {
        val w = DicteeDirecte.wav(ByteArray(8))
        assertEquals(44 + 8, w.size)
        assertEquals("RIFF", String(w, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(w, 8, 4, Charsets.US_ASCII))
        // La fréquence, en petit-boutiste à l'octet 24.
        assertEquals(16_000, (w[24].toInt() and 0xFF) or ((w[25].toInt() and 0xFF) shl 8) or ((w[26].toInt() and 0xFF) shl 16))
    }

    // Précisions du contrat (relecture du site, 11 décembre) : rejouer un morceau perdu, 413, relancer la fin.

    /** Une voie scriptée : chaque appel de morceau prend la réponse suivante (un texte, ou une erreur à lever). */
    private class VoieScriptee(private val morceauxRendus: List<Any>, private val fins: List<Any> = listOf("Final.")) : VoieDirecte {
        val morceaux = mutableListOf<Pair<Int, Int>>()
        var nFins = 0
        private var k = 0
        override suspend fun ouvre() = "s1"
        override suspend fun morceau(id: String, n: Int, pcm: ByteArray): TexteDirect {
            morceaux += n to pcm.size
            val r = morceauxRendus.getOrElse(k++) { TexteDirect("", "") }
            if (r is Exception) throw r
            return r as TexteDirect
        }
        override suspend fun fin(id: String): String {
            val r = fins.getOrElse(nFins++) { fins.last() }
            if (r is Exception) throw r
            return r as String
        }
        override suspend fun annule(id: String) {}
    }

    @Test fun `un morceau perdu en route (reseau) est rejoue une fois, meme numero, meme taille`() = runTest {
        val v = VoieScriptee(listOf(TexteDirect("un", ""), java.io.IOException("coupé"), TexteDirect("un deux", "un"), TexteDirect("un deux trois", "un deux")))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(3) { d.nourrit(voix(5)); runCurrent() }
        assertEquals("Final.", d.termine())
        assertEquals(listOf(0 to 10, 1 to 10, 1 to 10, 2 to 10), v.morceaux)
        assertTrue(s.appels.isEmpty())
    }

    @Test fun `deux pertes de suite sur le meme morceau, le repli`() = runTest {
        val v = VoieScriptee(listOf(java.io.IOException("a"), java.io.IOException("b")))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(2) { d.nourrit(voix(5)); runCurrent() }
        assertEquals("texte du secours", d.termine())
        assertEquals(listOf(0 to 10, 0 to 10), v.morceaux)
        assertEquals(1, s.appels.size)
        assertEquals(0, v.nFins)
    }

    @Test fun `un refus du site (502) n'est pas rejoue, le repli`() = runTest {
        val v = VoieScriptee(listOf(SiteException(502, "indisponible", "indisponible")))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(2) { d.nourrit(voix(5)); runCurrent() }
        assertEquals("texte du secours", d.termine())
        assertEquals(listOf(0 to 10), v.morceaux)
    }

    @Test fun `trop long (413) - plus rien ne part, la fin rend le texte deja entendu, sans secours`() = runTest {
        val v = VoieScriptee(listOf(TexteDirect("un", ""), SiteException(413, "trop", "trop")), fins = listOf("un deux"))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(4) { d.nourrit(voix(5)); advanceUntilIdle() }
        assertEquals(listOf(0 to 10, 1 to 10), v.morceaux)
        // Le texte déjà entendu reste montré, comme en direct.
        assertEquals(true, (d.etat.value as EtatDictee.Ecoute).direct)
        assertEquals("un deux", d.termine())
        assertEquals(1, v.nFins)
        assertTrue(s.appels.isEmpty())
    }

    @Test fun `la fin perdue en route (reseau) est relancee une fois`() = runTest {
        val v = VoieScriptee(listOf(TexteDirect("un", "")), fins = listOf(java.io.IOException("coupé"), "Un."))
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        assertEquals("Un.", d.termine())
        assertEquals(2, v.nFins)
        assertTrue(s.appels.isEmpty())
    }

    // Relecture indépendante (11 décembre) : direct muet, annulation, bornes et délais, dernières réponses, DELETE.

    /** Une voie dont chaque appel peut attendre une barrière (une réponse lente), ou ne jamais répondre. */
    private class VoieLente(
        val ouvreAttend: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
        val morceauAttend: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
        val morceauJamais: Boolean = false,
        val finAttend: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
        val finJamais: Boolean = false,
        val finPanne: Boolean = false,
        val textes: List<TexteDirect> = emptyList(),
        val final: String = "",
    ) : VoieDirecte {
        val morceaux = mutableListOf<Pair<Int, Int>>()
        val annules = mutableListOf<String>()
        var fins = 0
        override suspend fun ouvre(): String { ouvreAttend?.await(); return "s9" }
        override suspend fun morceau(id: String, n: Int, pcm: ByteArray): TexteDirect {
            morceaux += n to pcm.size
            if (morceauJamais) kotlinx.coroutines.awaitCancellation()
            if (morceaux.size == 1) morceauAttend?.await()
            return textes.getOrElse(morceaux.size - 1) { textes.lastOrNull() ?: TexteDirect("", "") }
        }
        override suspend fun fin(id: String): String {
            fins++
            finAttend?.await()
            if (finJamais) kotlinx.coroutines.awaitCancellation()
            if (finPanne) throw java.io.IOException("coupé")
            return final
        }
        override suspend fun annule(id: String) { annules += id }
    }

    @Test fun `un direct qui rend un texte vide apres plus d'une seconde d'audio passe au secours`() = runTest {
        val v = VoieLente(final = "")
        val s = Secours()
        val d = DicteeDirecte(v, s.f)
        d.demarre(this)
        repeat(10) { d.nourrit(voix(1_600)) } // 1 s
        assertEquals("texte du secours", d.termine())
        assertEquals(listOf(DicteeDirecte.ENTETE_WAV + 32_000 to "audio/wav"), s.appels)
    }

    @Test fun `un direct vide sur une voix entendue passe au secours, sur un bruit court non`() = runTest {
        val s = Secours()
        val d = DicteeDirecte(VoieLente(final = ""), s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        assertEquals("texte du secours", d.termine(voixEntendue = true))
        val s2 = Secours()
        val d2 = DicteeDirecte(VoieLente(final = ""), s2.f, morceauOctets = 10)
        d2.demarre(this)
        d2.nourrit(voix(5))
        assertEquals("", d2.termine())
        assertTrue(s2.appels.isEmpty())
    }

    @Test fun `apres annuler, la fin ne passe jamais au secours`() = runTest {
        val barriere = kotlinx.coroutines.CompletableDeferred<Unit>()
        val v = VoieLente(finAttend = barriere, finPanne = true)
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        repeat(4) { d.nourrit(voix(5)) }
        val fin = async { d.termine() }
        runCurrent()
        d.annule()
        barriere.complete(Unit)
        assertEquals("", fin.await())
        assertTrue(s.appels.isEmpty())
        assertEquals(EtatDictee.Annulee, d.etat.value)
    }

    @Test fun `ce qui attend part en un seul envoi, borne et de longueur paire`() = runTest {
        val barriere = kotlinx.coroutines.CompletableDeferred<Unit>()
        val v = VoieLente(morceauAttend = barriere, final = "ok")
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 10, envoiMax = 31)
        d.demarre(this)
        d.nourrit(voix(5)); runCurrent() // le morceau 0 attend sa réponse
        repeat(5) { d.nourrit(voix(5)) }
        barriere.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(0 to 10, 1 to 30, 2 to 20), v.morceaux)
        d.annule()
    }

    @Test fun `un morceau sans reponse en 10 s est rejoue une fois, puis le secours`() = runTest {
        val v = VoieLente(morceauJamais = true)
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        advanceUntilIdle()
        assertEquals(listOf(0 to 10, 0 to 10), v.morceaux)
        assertEquals("texte du secours", d.termine())
        assertEquals(listOf("s9"), v.annules) // la session perdue est fermée
    }

    @Test fun `une fin sans reponse passe au secours apres le delai global`() = runTest {
        val v = VoieLente(finJamais = true)
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5))
        val t0 = testScheduler.currentTime
        assertEquals("texte du secours", d.termine())
        assertTrue(testScheduler.currentTime - t0 <= DicteeDirecte.DELAI_FIN_MS + 1)
    }

    @Test fun `un secours sans reponse leve une erreur a son delai`() = runTest {
        val d = DicteeDirecte(null, { _, _ -> kotlinx.coroutines.awaitCancellation() })
        d.nourrit(voix(5))
        try { d.termine(); fail("pas d'erreur") } catch (e: SiteException) { assertEquals(0, e.status) }
        assertTrue(testScheduler.currentTime >= DicteeDirecte.DELAI_SECOURS_MS)
    }

    @Test fun `les reponses arrivees apres Fini sont gardees`() = runTest {
        val barriere = kotlinx.coroutines.CompletableDeferred<Unit>()
        val v = VoieLente(morceauAttend = barriere, textes = listOf(TexteDirect("bonjour", "")), final = "")
        val s = Secours()
        val d = DicteeDirecte(v, s.f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5)); runCurrent()
        val fin = async { d.termine() }
        runCurrent()
        barriere.complete(Unit)
        assertEquals("bonjour", fin.await())
        assertTrue(s.appels.isEmpty())
    }

    @Test fun `le repli ferme la session du site`() = runTest {
        val v = FausseVoie(panneA = 0)
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5)); advanceUntilIdle()
        assertEquals(listOf("a1b2"), v.annules)
        d.termine()
    }

    @Test fun `un identifiant arrive apres l'annulation, la session est fermee`() = runTest {
        val barriere = kotlinx.coroutines.CompletableDeferred<Unit>()
        val v = VoieLente(ouvreAttend = barriere)
        val d = DicteeDirecte(v, Secours().f, morceauOctets = 10)
        d.demarre(this)
        d.nourrit(voix(5)); runCurrent()
        val a = async { d.annule() }
        runCurrent()
        barriere.complete(Unit)
        a.await()
        assertEquals(listOf("s9"), v.annules)
        assertTrue(v.morceaux.isEmpty())
    }
}
