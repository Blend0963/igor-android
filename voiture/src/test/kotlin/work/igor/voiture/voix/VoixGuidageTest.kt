package work.igor.voiture.voix

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Synthese

/** La voix de la route sur l'autoradio : Igor par défaut, Android en relais, la file, le cache, les clés rendues. */
@OptIn(ExperimentalCoroutinesApi::class)
class VoixGuidageTest {
    private class Banc {
        lateinit var voix: VoixGuidage
        /** Ce qui s'est fait entendre, dans l'ordre : « igor:phrase » ou « android:phrase ». */
        val entendu = mutableListOf<String>()
        val demandes = mutableListOf<String>()
        val finies = mutableListOf<String>()
        var refus: RefusVoix? = null
        var choix = ChoixVoix.IGOR
        var site: suspend (String) -> Synthese = { Synthese.Audio(it.toByteArray()) }
        var dureeMs = 1_000L
        var enCours = 0
        var chevauchement = false
        var lecteurEnPanne = false
        var focus = 0
        var rendu = 0
        var android: (suspend (String) -> Unit)? = null
    }

    private fun TestScope.banc(): Banc {
        val b = Banc()
        val sortie = object : SortieVoix {
            override suspend fun joue(mp3: ByteArray): Boolean {
                if (b.lecteurEnPanne) return false
                if (++b.enCours > 1) b.chevauchement = true
                b.entendu += "igor:" + mp3.decodeToString()
                try { delay(b.dureeMs) } finally { b.enCours-- }
                return true
            }
            override suspend fun ditAndroid(texte: String) {
                b.android?.let { return it(texte) }
                if (++b.enCours > 1) b.chevauchement = true
                b.entendu += "android:$texte"
                try { delay(b.dureeMs) } finally { b.enCours-- }
            }
            override fun prend() { b.focus++ }
            override fun rend() { b.rendu++ }
        }
        b.voix = VoixGuidage(
            backgroundScope, synthese = { t -> b.demandes += t; b.site(t) }, sortie = sortie, choix = { b.choix },
            fini = { b.finies += it }, horloge = { testScheduler.currentTime }, surRefus = { b.refus = it },
        )
        runCurrent()
        return b
    }

    @Test fun `by default Igor's voice says the guidance, asked to the site once then kept`() = runTest {
        val b = banc()
        b.voix.dit("Tournez à droite", "guidage:1"); advanceTimeBy(1_500)
        b.voix.dit("Tournez à droite", "guidage:2"); advanceTimeBy(1_500)
        assertEquals(listOf("igor:Tournez à droite", "igor:Tournez à droite"), b.entendu)
        assertEquals(listOf("Tournez à droite"), b.demandes)
        assertEquals(listOf("guidage:1", "guidage:2"), b.finies)
        assertNull(b.refus)
        // La musique baissée avant chaque phrase, rendue quand plus rien n'attend.
        assertEquals(2, b.focus)
        assertEquals(2, b.rendu)
    }

    @Test fun `the Android choice never asks the site`() = runTest {
        val b = banc()
        b.choix = ChoixVoix.TELEPHONE
        b.voix.dit("Restez à gauche", "guidage:1"); advanceTimeBy(1_500)
        assertEquals(listOf("android:Restez à gauche"), b.entendu)
        assertTrue(b.demandes.isEmpty())
        assertEquals(listOf("guidage:1"), b.finies)
    }

    @Test fun `a slow site - Android says it at 2,5 s, the late sound is kept for next time`() = runTest {
        val b = banc()
        b.site = { delay(4_000); Synthese.Audio(it.toByteArray()) }
        b.voix.dit("Au rond-point, deuxième sortie", "guidage:1")
        advanceTimeBy(2_400); assertTrue(b.entendu.isEmpty())
        advanceTimeBy(200); assertEquals(listOf("android:Au rond-point, deuxième sortie"), b.entendu)
        assertEquals(RefusVoix.LENTE, b.refus)
        advanceTimeBy(5_000)
        // Le site n'est plus sollicité pendant deux minutes, mais le son arrivé en retard est dans le cache.
        b.voix.dit("Au rond-point, deuxième sortie", "guidage:2"); advanceTimeBy(1_500)
        assertEquals("igor:Au rond-point, deuxième sortie", b.entendu.last())
        assertEquals(1, b.demandes.size)
    }

    @Test fun `a refusal or an unreachable site - Android speaks, and the site rests`() = runTest {
        val b = banc()
        b.site = { Synthese.Refus(RefusVoix.SANS_VOIX) }
        b.voix.dit("Tournez à gauche", "g1"); advanceTimeBy(1_500)
        b.voix.dit("Continuez", "g2"); advanceTimeBy(1_500)
        assertEquals(listOf("android:Tournez à gauche", "android:Continuez"), b.entendu)
        assertEquals(1, b.demandes.size)
        assertEquals(RefusVoix.SANS_VOIX, b.refus)
        assertTrue(QuiParle.texte(ChoixVoix.IGOR, b.refus).contains("Igor n'a pas de voix réglée"))
        // Choisir de nouveau la voix d'Igor la redemande.
        b.voix.oublie(); assertNull(b.refus)
        val c = banc()
        c.site = { throw java.io.IOException("réseau") }
        c.voix.dit("Tournez à gauche", "g1"); advanceTimeBy(1_500)
        assertEquals(listOf("android:Tournez à gauche"), c.entendu)
        assertEquals(RefusVoix.RESEAU, c.refus)
    }

    @Test fun `a sound that cannot be played is said by Android`() = runTest {
        val b = banc()
        b.lecteurEnPanne = true
        b.voix.dit("Serrez à droite", "g1"); advanceTimeBy(1_500)
        assertEquals(listOf("android:Serrez à droite"), b.entendu)
        assertEquals(RefusVoix.PANNE, b.refus)
    }

    @Test fun `one sentence at a time, in order, and a stale turn is dropped`() = runTest {
        val b = banc()
        b.dureeMs = 4_000
        b.voix.dit("Un", "g1"); b.voix.dit("Deux", "g2"); b.voix.dit("Trois", "g3")
        b.voix.dit("Réponse d'Igor", "reponse:1", perissable = false)
        advanceTimeBy(30_000)
        assertFalse(b.chevauchement)
        // « Trois » attendait depuis 8 s (> 6 s) : le virage est passé. La réponse, elle, n'est jamais abandonnée.
        assertEquals(listOf("igor:Un", "igor:Deux", "igor:Réponse d'Igor"), b.entendu)
        assertEquals(listOf("g1", "g2", "g3", "reponse:1"), b.finies)
    }

    @Test fun `cutting silences the current sentence and gives back every key`() = runTest {
        val b = banc()
        b.dureeMs = 5_000
        b.voix.dit("Un", "g1"); b.voix.dit("Deux", "g2")
        advanceTimeBy(1_000)
        b.voix.coupe(); runCurrent()
        assertEquals(listOf("g2", "g1"), b.finies)
        assertEquals(0, b.enCours)
        advanceTimeBy(10_000)
        assertEquals(listOf("igor:Un"), b.entendu)
        // Après la coupure, la suivante est dite normalement.
        b.voix.dit("Trois", "g3"); advanceTimeBy(6_000)
        assertEquals("igor:Trois", b.entendu.last())
    }

    @Test fun `an Android voice that hangs is cut too`() = runTest {
        val b = banc()
        b.choix = ChoixVoix.TELEPHONE
        val commence = CompletableDeferred<Unit>()
        b.android = { commence.complete(Unit); awaitCancellation() }
        b.voix.dit("Un", "g1"); runCurrent()
        assertTrue(commence.isCompleted)
        b.voix.coupe(); runCurrent()
        assertEquals(listOf("g1"), b.finies)
    }

    @Test fun `who speaks, for the settings`() {
        assertEquals("La voix d'Android parle.", QuiParle.texte(ChoixVoix.TELEPHONE, null))
        assertTrue(QuiParle.texte(ChoixVoix.IGOR, null).startsWith("La voix d'Igor parle"))
        assertTrue(QuiParle.texte(ChoixVoix.IGOR, RefusVoix.PHRASE).startsWith("La voix d'Igor parle"))
        assertTrue(QuiParle.texte(ChoixVoix.IGOR, RefusVoix.INTERDIT).contains("cet autoradio"))
    }
}
