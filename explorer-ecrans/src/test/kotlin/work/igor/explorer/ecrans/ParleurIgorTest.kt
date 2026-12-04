package work.igor.explorer.ecrans

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Synthese
import work.igor.explorer.ecrans.etat.EssaiVoix
import work.igor.explorer.ecrans.etat.Lecteur
import work.igor.explorer.ecrans.etat.Parleur
import work.igor.explorer.ecrans.etat.ParleurIgor

/** La voix d'Igor et son repli sur celle du téléphone : la file, les phrases périmées, les refus du site, le cache. */
@OptIn(ExperimentalCoroutinesApi::class)
class ParleurIgorTest {
    private class Banc(val parleur: ParleurIgor) {
        /** Ce qui s'est fait entendre, dans l'ordre : « igor:phrase » ou « tel:phrase ». */
        val entendu = mutableListOf<String>()
        /** Les phrases demandées au site. */
        val demandes = mutableListOf<String>()
        var refus: RefusVoix? = null
        var choix = ChoixVoix.IGOR
        /** Ce que le site répond à une phrase (par défaut : son MP3, tout de suite). */
        var site: suspend (String) -> Synthese = { Synthese.Audio(it.toByteArray()) }
        /** Combien de temps dure une phrase (les deux voix). */
        var dureeMs = 1_000L
        var enCours = 0
        var chevauchement = false
        var lecteurEnPanne = false
        var muet = false
    }

    private fun TestScope.banc(): Banc {
        lateinit var b: Banc
        val lecteur = object : Lecteur {
            override suspend fun joue(mp3: ByteArray): Boolean {
                if (b.lecteurEnPanne) return false
                if (++b.enCours > 1) b.chevauchement = true
                b.entendu += "igor:" + mp3.decodeToString()
                delay(b.dureeMs)
                b.enCours--
                return true
            }
            override fun muet() = b.muet
        }
        // La voix du téléphone : elle dit qu'elle parle, puis qu'elle a fini, comme celle d'Android.
        val telephone = object : Parleur {
            override fun dis(texte: String) { b.entendu += "tel:$texte" }
            override fun essaie(texte: String, suite: (EssaiVoix) -> Unit) {
                if (++b.enCours > 1) b.chevauchement = true
                b.entendu += "tel:$texte"
                suite(EssaiVoix.Parle)
                backgroundScope.launchApres(b.dureeMs) { b.enCours--; suite(EssaiVoix.Dit) }
            }
        }
        b = Banc(ParleurIgor(
            backgroundScope, synthese = { t -> b.demandes += t; b.site(t) }, lecteur = lecteur, telephone = telephone,
            choix = { b.choix }, horloge = { testScheduler.currentTime }, surRefus = { b.refus = it },
        ))
        runCurrent()
        return b
    }

    private fun CoroutineScope.launchApres(ms: Long, quoi: () -> Unit) { launch { delay(ms); quoi() } }

    @Test fun `Igor's voice says the phrase, asked to the site once then kept`() = runTest {
        val b = banc()
        b.parleur.dis("Tournez à droite"); advanceTimeBy(1_500)
        assertEquals(listOf("igor:Tournez à droite"), b.entendu)
        assertNull(b.refus)
        b.parleur.dis("Tournez à droite"); advanceTimeBy(1_500)
        assertEquals(listOf("igor:Tournez à droite", "igor:Tournez à droite"), b.entendu)
        assertEquals(listOf("Tournez à droite"), b.demandes)                 // la deuxième fois : du cache
    }

    @Test fun `phrases wait their turn, never two at once`() = runTest {
        val b = banc()
        b.parleur.dis("Un"); b.parleur.dis("Deux"); b.parleur.dis("Trois")
        advanceTimeBy(500); assertEquals(listOf("igor:Un"), b.entendu)
        advanceTimeBy(1_000); assertEquals(listOf("igor:Un", "igor:Deux"), b.entendu)
        advanceTimeBy(1_000); assertEquals(listOf("igor:Un", "igor:Deux", "igor:Trois"), b.entendu)
        assertTrue(!b.chevauchement)
    }

    @Test fun `a phrase that waited too long is dropped, the next fresh one is said`() = runTest {
        val b = banc()
        b.dureeMs = 7_000
        b.parleur.dis("Longue annonce"); b.parleur.dis("Tournez à droite")    // la seconde attend 7 s : le virage est passé
        advanceTimeBy(7_500)
        assertEquals(listOf("igor:Longue annonce"), b.entendu)
        b.dureeMs = 1_000
        b.parleur.dis("Continuez tout droit"); advanceTimeBy(1_500)
        assertEquals(listOf("igor:Longue annonce", "igor:Continuez tout droit"), b.entendu)
        assertEquals(listOf("Longue annonce", "Continuez tout droit"), b.demandes) // la phrase périmée n'a même pas été demandée
    }

    @Test fun `a 404 or a 503 - the phone speaks at once, and the site is left alone for the session`() = runTest {
        for (r in listOf(RefusVoix.SITE_ANCIEN, RefusVoix.SANS_VOIX, RefusVoix.INTERDIT)) {
            val b = banc()
            b.site = { Synthese.Refus(r) }
            b.parleur.dis("Tournez à droite"); advanceTimeBy(1_500)
            assertEquals(listOf("tel:Tournez à droite"), b.entendu)
            assertEquals(r, b.refus)
            advanceTimeBy(3 * 3_600_000L)
            b.parleur.dis("Tournez à gauche"); advanceTimeBy(1_500)
            assertEquals(listOf("tel:Tournez à droite", "tel:Tournez à gauche"), b.entendu)
            assertEquals(1, b.demandes.size)
            // « Voix d'Igor » choisie de nouveau (elle vient d'être réglée) : le site est redemandé.
            b.site = { Synthese.Audio(it.toByteArray()) }
            b.parleur.oublie(); assertNull(b.refus)
            b.parleur.dis("Faites demi-tour"); advanceTimeBy(1_500)
            assertEquals("igor:Faites demi-tour", b.entendu.last())
        }
    }

    @Test fun `a network error - the phone speaks, Igor's voice is tried again ten minutes later`() = runTest {
        val b = banc()
        b.site = { throw java.io.IOException("pas de réseau") }
        b.parleur.dis("Un"); advanceTimeBy(1_500)
        assertEquals(listOf("tel:Un"), b.entendu); assertEquals(RefusVoix.RESEAU, b.refus)
        b.site = { Synthese.Audio(it.toByteArray()) }
        advanceTimeBy(5 * 60_000L)
        b.parleur.dis("Deux"); advanceTimeBy(1_500)
        assertEquals("tel:Deux", b.entendu.last()); assertEquals(1, b.demandes.size)
        advanceTimeBy(5 * 60_000L)
        b.parleur.dis("Trois"); advanceTimeBy(1_500)
        assertEquals("igor:Trois", b.entendu.last()); assertNull(b.refus)
    }

    @Test fun `a site slower than two and a half seconds - the phone says the phrase, the late sound is kept`() = runTest {
        val b = banc()
        b.site = { delay(4_000); Synthese.Audio(it.toByteArray()) }
        b.parleur.dis("Tournez à droite")
        advanceTimeBy(2_400); assertEquals(emptyList<String>(), b.entendu)
        advanceTimeBy(200); assertEquals(listOf("tel:Tournez à droite"), b.entendu)
        assertEquals(RefusVoix.LENTE, b.refus)
        advanceTimeBy(3_000)                                                   // la réponse en retard est arrivée
        b.parleur.dis("Tournez à droite"); advanceTimeBy(1_500)
        assertEquals("igor:Tournez à droite", b.entendu.last())               // du cache, sans redemander
        b.parleur.dis("Tournez à gauche"); advanceTimeBy(1_500)
        assertEquals("tel:Tournez à gauche", b.entendu.last())                // pas de nouvelle demande avant deux minutes
        assertEquals(1, b.demandes.size)
        advanceTimeBy(2 * 60_000L)
        b.site = { Synthese.Audio(it.toByteArray()) }
        b.parleur.dis("Faites demi-tour"); advanceTimeBy(1_500)
        assertEquals("igor:Faites demi-tour", b.entendu.last()); assertNull(b.refus)
    }

    @Test fun `a late refusal of a slow site is remembered`() = runTest {
        val b = banc()
        b.site = { delay(4_000); Synthese.Refus(RefusVoix.SANS_VOIX) }
        b.parleur.dis("Un"); advanceTimeBy(5_000)
        assertEquals(RefusVoix.SANS_VOIX, b.refus)
        advanceTimeBy(3_600_000L)
        b.parleur.dis("Deux"); advanceTimeBy(1_500)
        assertEquals(listOf("tel:Un", "tel:Deux"), b.entendu); assertEquals(1, b.demandes.size)
    }

    @Test fun `the phone's voice chosen - the site is never asked`() = runTest {
        val b = banc()
        b.choix = ChoixVoix.TELEPHONE
        b.parleur.dis("Un"); b.parleur.dis("Deux"); advanceTimeBy(2_500)
        assertEquals(listOf("tel:Un", "tel:Deux"), b.entendu)
        assertEquals(emptyList<String>(), b.demandes); assertTrue(!b.chevauchement)
    }

    @Test fun `the two voices never overlap when one takes over from the other`() = runTest {
        val b = banc()
        b.site = { if (it == "Deux") Synthese.Refus(RefusVoix.PHRASE) else Synthese.Audio(it.toByteArray()) }
        b.parleur.dis("Un"); b.parleur.dis("Deux"); b.parleur.dis("Trois")
        advanceTimeBy(3_500)
        assertEquals(listOf("igor:Un", "tel:Deux", "igor:Trois"), b.entendu)   // une phrase refusée n'arrête pas la voix d'Igor
        assertTrue(!b.chevauchement); assertNull(b.refus)
    }

    @Test fun `a phrase too long for the site, or a sound that cannot be played, goes to the phone`() = runTest {
        val b = banc()
        val longue = "a".repeat(601)
        b.parleur.dis(longue); advanceTimeBy(1_500)
        assertEquals(listOf("tel:$longue"), b.entendu); assertEquals(emptyList<String>(), b.demandes)
        b.lecteurEnPanne = true
        b.parleur.dis("Tournez à droite"); advanceTimeBy(1_500)
        assertEquals("tel:Tournez à droite", b.entendu.last()); assertEquals(RefusVoix.PANNE, b.refus)
    }

    @Test fun `Try the voice - prepares, speaks, has spoken, with Igor's voice`() = runTest {
        val b = banc()
        val vu = mutableListOf<EssaiVoix>()
        b.parleur.essaie("Dans 300 mètres, tournez à droite.") { vu += it }
        assertEquals(listOf<EssaiVoix>(EssaiVoix.Prepare), vu)
        advanceTimeBy(500); assertEquals(EssaiVoix.Parle, vu.last())
        advanceTimeBy(1_000); assertEquals(listOf(EssaiVoix.Prepare, EssaiVoix.Parle, EssaiVoix.Dit), vu)
        assertEquals(listOf("igor:Dans 300 mètres, tournez à droite."), b.entendu)
    }

    @Test fun `Try the voice asks the site again even after a refusal, and falls back on the phone`() = runTest {
        val b = banc()
        b.site = { Synthese.Refus(RefusVoix.SANS_VOIX) }
        b.parleur.dis("Un"); advanceTimeBy(1_500)
        val vu = mutableListOf<EssaiVoix>()
        b.parleur.essaie("Essai") { vu += it }; advanceTimeBy(1_500)
        assertEquals(2, b.demandes.size)
        assertEquals(listOf(EssaiVoix.Prepare, EssaiVoix.Parle, EssaiVoix.Dit), vu)
        assertEquals("tel:Essai", b.entendu.last()); assertEquals(RefusVoix.SANS_VOIX, b.refus)
        // La voix d'Igor réglée entre-temps : l'essai suivant la trouve.
        b.site = { Synthese.Audio(it.toByteArray()) }
        b.parleur.essaie("Essai") { vu += it }; advanceTimeBy(1_500)
        assertEquals("igor:Essai", b.entendu.last()); assertNull(b.refus)
    }

    @Test fun `Try the voice is never dropped as stale, and says when the volume is at zero`() = runTest {
        val b = banc()
        b.dureeMs = 7_000
        val vu = mutableListOf<EssaiVoix>()
        b.parleur.dis("Longue annonce"); b.parleur.essaie("Essai") { vu += it }
        advanceTimeBy(15_000)
        assertEquals(listOf("igor:Longue annonce", "igor:Essai"), b.entendu); assertEquals(EssaiVoix.Dit, vu.last())
        b.muet = true
        b.parleur.essaie("Essai") { vu += it }; advanceTimeBy(1_000)
        assertEquals(EssaiVoix.Echec(ParleurIgor.SANS_VOLUME), vu.last())
    }

    @Test fun `a phone voice that never ends does not hold the queue for ever`() = runTest {
        val entendu = mutableListOf<String>()
        val muette = object : Parleur {
            override fun dis(texte: String) {}
            override fun essaie(texte: String, suite: (EssaiVoix) -> Unit) { entendu += texte; suite(EssaiVoix.Prepare) }
        }
        val attend = CompletableDeferred<Unit>()
        val p = ParleurIgor(backgroundScope, { attend.await(); Synthese.Refus(RefusVoix.RESEAU) }, Lecteur { true }, muette,
            choix = { ChoixVoix.TELEPHONE }, horloge = { testScheduler.currentTime })
        val vu = mutableListOf<EssaiVoix>()
        p.essaie("Un") { vu += it }; p.essaie("Deux") { vu += it }
        advanceTimeBy(1_000); assertEquals(listOf("Un"), entendu)
        advanceTimeBy(ParleurIgor.TELEPHONE_MS); assertEquals(listOf("Un", "Deux"), entendu)
    }

    @Test fun `closed, it says nothing more`() = runTest {
        val b = banc()
        b.parleur.dis("Un"); advanceTimeBy(1_500)
        b.parleur.ferme()
        b.parleur.dis("Deux"); advanceTimeBy(1_500)
        assertEquals(listOf("igor:Un"), b.entendu)
    }
}
