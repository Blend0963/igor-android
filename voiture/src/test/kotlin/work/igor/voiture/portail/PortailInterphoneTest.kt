package work.igor.voiture.portail

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte

/** Le portail de l'interphone sur une fausse porte du site : quand le bouton existe, et un ordre qui ne part qu'une fois. */
@OptIn(ExperimentalCoroutinesApi::class)
class PortailInterphoneTest {
    private val dits = mutableListOf<String>()
    private val appels = mutableListOf<String>()
    private var lu: Answer? = Answer(200, """{"ok":true,"regle":true,"nom":"La cour"}""")
    private var fait: suspend () -> Answer = { Answer(200, """{"ok":true}""") }
    private val porte = Porte { m, p, _ -> appels += "$m $p"; if (m == "GET") lu ?: error("hors ligne") else fait() }
    private val i = PortailInterphone({ porte }, { porte }) { dits += it }
    private val pret = PortailVu(PortailVu.INTERPHONE, "La cour", EtatPortail.Pret)

    @Test fun `le bouton suit ce que dit le site, et reste hors ligne`() = runTest {
        assertNull(i.vu.value)
        i.relit(); assertEquals(pret, i.vu.value)
        lu = null; i.relit(); assertEquals(pret, i.vu.value)
        lu = Answer(500, ""); i.relit(); assertEquals(pret, i.vu.value)
        lu = Answer(200, "pas du json"); i.relit(); assertEquals(pret, i.vu.value)
        lu = Answer(200, """{"ok":true,"regle":false,"nom":"La cour"}"""); i.relit(); assertNull(i.vu.value)
        lu = Answer(200, """{"ok":true,"regle":true}"""); i.relit(); assertEquals(pret.copy(nom = null), i.vu.value)
        for (s in listOf(403, 404)) { lu = Answer(200, """{"regle":true}"""); i.relit(); lu = Answer(s, "{}"); i.relit(); assertNull(i.vu.value) }
        lu = Answer(200, """{"regle":true,"nom":"${"x".repeat(60)}"}"""); i.relit(); assertEquals(20, i.vu.value?.nom?.length)
    }

    @Test fun `un seul ordre a la fois, puis le bouton revient`() = runTest {
        i.relit()
        val reponse = CompletableDeferred<Answer>(); fait = { reponse.await() }
        launch { i.ouvre() }; runCurrent()
        assertEquals(EtatPortail.Envoi, i.vu.value?.etat)
        launch { i.ouvre() }; runCurrent()
        // Une relecture pendant l'ordre ne rend pas le bouton.
        i.relit(); assertEquals(EtatPortail.Envoi, i.vu.value?.etat)
        reponse.complete(Answer(200, """{"ok":true}""")); runCurrent()
        assertEquals(EtatPortail.Emis, i.vu.value?.etat)
        advanceTimeBy(PortailInterphone.MONTRE_MS + 1); runCurrent()
        assertEquals(pret, i.vu.value)
        assertEquals(1, appels.count { it == "POST /site/app/interphone/ouvrir" })
        assertTrue(dits.isEmpty())
    }

    @Test fun `sans reponse ou refus, jamais de second essai, et la raison est dite`() = runTest {
        for ((reponse, etat) in listOf<Pair<suspend () -> Answer, EtatPortail>>(
            suspend { throw java.net.SocketTimeoutException() } to EtatPortail.SansReponse,
            suspend { throw java.net.UnknownHostException() } to EtatPortail.Echec,
            suspend { throw work.igor.commun.SiteException(503, "redémarre") } to EtatPortail.Echec,
            suspend { Answer(502, """{"ok":false,"error":"delai"}""") } to EtatPortail.SansReponse,
            suspend { Answer(502, """{"ok":false,"error":"expiree"}""") } to EtatPortail.Echec,
            suspend { Answer(403, "") } to EtatPortail.Echec,
        )) {
            i.relit(); appels.clear(); dits.clear(); fait = reponse
            launch { i.ouvre() }; runCurrent()
            assertEquals(etat, i.vu.value?.etat)
            advanceTimeBy(PortailInterphone.MONTRE_MS + 1); runCurrent()
            assertEquals(1, appels.size); assertEquals(1, dits.size)
        }
        fait = { Answer(429, "") }; dits.clear()
        launch { i.ouvre() }; runCurrent()
        assertEquals(EtatPortail.Attendre, i.vu.value?.etat); assertTrue(dits.isEmpty())
    }

    @Test fun `un mot inconnu n'est jamais recopie`() {
        assertEquals("L'impulsion a échoué.", PortailInterphone.phrase(502, "<b>x</b>"))
    }

    @Test fun `oublier l'appareil retire le bouton, meme pendant un ordre`() = runTest {
        i.relit()
        val reponse = CompletableDeferred<Answer>(); fait = { reponse.await() }
        launch { i.ouvre() }; runCurrent()
        i.oublie(); reponse.complete(Answer(200, "{}")); runCurrent()
        assertNull(i.vu.value)
    }

    @Test fun `rien ne part sans bouton`() = runTest { i.ouvre(); assertTrue(appels.isEmpty()) }

    @Test fun `l'interphone prend la place du portail en attente`() {
        val un = PortailVu(1, "Nord", EtatPortail.Pret); val deux = PortailVu(2, "Sud", EtatPortail.EnAttente)
        assertEquals(listOf(un, deux), PortailVu.ensemble(listOf(un, deux), null))
        assertEquals(listOf(un, pret), PortailVu.ensemble(listOf(un, deux), pret))
        assertEquals(listOf(un, pret.copy(nom = "Sud")), PortailVu.ensemble(listOf(un, deux), pret.copy(nom = null)))
        assertEquals(listOf(un, pret), PortailVu.ensemble(listOf(un), pret))
        assertEquals(listOf(pret), PortailVu.ensemble(emptyList(), pret))
    }

    @Test fun `le nom choisi sur l'autoradio passe avant les autres, et se garde`() {
        val l = listOf(PortailVu(1, null, EtatPortail.Pret), pret)
        val noms = mapOf(1 to "Nord", PortailVu.INTERPHONE to "Sud = est")
        assertEquals(listOf("Nord", "Sud = est"), PortailVu.nommes(l, noms).map { it.nom })
        assertEquals(l, PortailVu.nommes(l, emptyMap()))
        assertEquals(noms, PortailVu.litNoms(PortailVu.ecritNoms(noms)))
        assertEquals(null, PortailVu.ecritNoms(emptyMap())); assertEquals(emptyMap<Int, String>(), PortailVu.litNoms("abc\t=x\t3="))
        assertEquals("Nord", PortailVu.nomPropre(" No\trd\u200e ")); assertEquals(null, PortailVu.nomPropre("  ")); assertEquals(20, PortailVu.nomPropre("x".repeat(40))!!.length)
    }
}
