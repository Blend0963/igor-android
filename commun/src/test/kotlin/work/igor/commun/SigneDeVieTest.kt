package work.igor.commun

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Le signe de vie de l'autoradio : le site le tient hors ligne après 90 s sans demande signée ; allumé sans lecture OBD,
 * il n'enverrait rien. Toutes les 60 s tant que son flux est ouvert, jamais flux fermé, jamais pour un autre appareil.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SigneDeVieTest {
    @Test fun `a head unit with its stream open - one sign every 60 s, none before`() = runTest {
        val statut = MutableStateFlow(LinkStatus.Connecting)
        var envois = 0
        backgroundScope.launch { SigneDeVie(envoie = { envois++ }).suis(statut) { true } }
        runCurrent()
        advanceTimeBy(120_000); runCurrent()
        assertEquals("flux pas encore ouvert : rien", 0, envois)
        statut.value = LinkStatus.Connected; runCurrent()
        // L'ouverture du flux est déjà un signe de vie pour le site : le premier part 60 s après.
        advanceTimeBy(59_999); runCurrent()
        assertEquals(0, envois)
        advanceTimeBy(2); runCurrent()
        assertEquals(1, envois)
        advanceTimeBy(60_000); runCurrent()
        assertEquals(2, envois)
    }

    @Test fun `the stream closes - nothing more is sent, reopened - 60 s again`() = runTest {
        val statut = MutableStateFlow(LinkStatus.Connected)
        var envois = 0
        backgroundScope.launch { SigneDeVie(envoie = { envois++ }).suis(statut) { true } }
        runCurrent()
        advanceTimeBy(60_001); runCurrent()
        assertEquals(1, envois)
        statut.value = LinkStatus.Waiting; runCurrent()
        advanceTimeBy(600_000); runCurrent()
        assertEquals(1, envois)
        statut.value = LinkStatus.Connecting; runCurrent()
        statut.value = LinkStatus.Connected; runCurrent()
        advanceTimeBy(59_000); runCurrent()
        assertEquals(1, envois)
        advanceTimeBy(1_001); runCurrent()
        assertEquals(2, envois)
        statut.value = LinkStatus.Refused; runCurrent()
        advanceTimeBy(600_000); runCurrent()
        assertEquals(2, envois)
    }

    @Test fun `any other device (phone, tablet) never sends it`() = runTest {
        val statut = MutableStateFlow(LinkStatus.Connected)
        var envois = 0
        backgroundScope.launch { SigneDeVie(envoie = { envois++ }).suis(statut) { false } }
        advanceTimeBy(600_000); runCurrent()
        assertEquals(0, envois)
    }

    @Test fun `a failed sign (network, 429) does not stop the next ones`() = runTest {
        val statut = MutableStateFlow(LinkStatus.Connected)
        var essais = 0
        backgroundScope.launch { SigneDeVie(envoie = { essais++; throw SiteException(429, "too soon") }).suis(statut) { true } }
        advanceTimeBy(180_001); runCurrent()
        assertEquals(3, essais)
    }

    @Test fun `the period stays under the site's 90 s`() {
        assert(SigneDeVie.PERIODE_MS in 2_001L until 90_000L)
    }
}
