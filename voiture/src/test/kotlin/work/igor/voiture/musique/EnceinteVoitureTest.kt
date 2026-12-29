package work.igor.voiture.musique

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.musique.OrdreEnceinte.Jouer
import work.igor.voiture.musique.OrdreEnceinte.Reprise

class EnceinteVoitureTest {
    private class Fausse : Platine {
        override var ids = listOf<String>()
        override var lance = false
        override var finie = false
        var v = -1f
        override fun position() = 4_000L
        override fun remplace(id: String, lance: Boolean) { ids = listOf(id); this.lance = lance; finie = false }
        override fun enfile(id: String) { ids = listOf(ids.first(), id) }
        override fun lance() { lance = true }
        override fun pause() { lance = false }
        override fun vide() { ids = emptyList(); lance = false }
        override fun volume(v: Float) { this.v = v }
    }
    private val p = Fausse()
    private val dits = mutableListOf<String>()
    private val e = EnceinteVoiture(p) { id, q, ms -> dits += "$id ${q.mot}" + (ms?.let { " $it" } ?: "") }

    @Test fun `les lignes du flux`() {
        assertEquals(Jouer("abc-1", auto = true, suite = false), OrdreEnceinte.lit("""data: {"t":"jouer","id":"abc-1","auto":true,"suite":false}"""))
        assertEquals(Reprise(listOf("a-1", "a-2"), true, 0.4f, true), OrdreEnceinte.lit("""data: {"t":"reprise","ids":["a-1","a-2","../x"],"lecture":true,"ms":3,"volume":0.4,"relie":true}"""))
        assertEquals(OrdreEnceinte.Volume(1f), OrdreEnceinte.lit("""data: {"t":"volume","v":7}"""))
        for (l in listOf(": ", "", "data: x", """data: {"t":"jouer","id":"../../etat"}""", """data: {"t":"autre"}""")) assertNull(OrdreEnceinte.lit(l))
    }

    @Test fun `un morceau part seul, le suivant s'enchaine, chacun est dit`() {
        e.ordre(Jouer("a-1", true, false)); assertTrue(p.lance)
        e.pret("a-1"); e.debute("a-1"); e.charge("a-1"); e.charge("a-1")
        e.ordre(Jouer("a-2", true, true)); assertEquals(listOf("a-1", "a-2"), p.ids)
        e.debute("a-2"); p.ids = listOf("a-2"); e.fini()
        assertEquals(listOf("a-1 joue 0", "a-1 charge", "a-2 joue 0", "a-2 fin"), dits)
    }

    @Test fun `un morceau qui attend dit pret et part a l'ordre`() {
        e.ordre(Jouer("a-1", false, false)); e.enPause(); e.pret("a-1")
        assertEquals(listOf("a-1 pret"), dits)
        e.ordre(OrdreEnceinte.Lecture); assertTrue(p.lance)
    }

    @Test fun `apres une coupure, tout ce qui n'a pas ete dit l'est`() {
        e.ordre(Jouer("a-1", true, false)); e.ordre(Jouer("a-2", true, true)); e.charge("a-1"); e.charge("a-2")
        p.ids = listOf("a-2"); dits.clear()
        e.ordre(Reprise(listOf("a-1", "a-2"), true, 0.5f, true))
        assertEquals(listOf("a-2 joue 4000", "a-2 charge", "a-2 position 4000"), dits)
        assertEquals(0.5f, p.v)
        // Fini pendant la coupure.
        p.finie = true; dits.clear(); e.ordre(Reprise(listOf("a-2"), true, 0.5f, true)); assertEquals("a-2 fin", dits.last())
    }

    @Test fun `le morceau suivant arrive pendant la coupure est pris`() {
        e.ordre(Jouer("a-1", true, false))
        e.ordre(Reprise(listOf("a-1", "a-2"), true, 1f, true)); assertEquals(listOf("a-1", "a-2"), p.ids)
    }

    @Test fun `le coeur a oublie - ce qui joue finit, ce qui dort s'efface`() {
        e.ordre(Jouer("a-1", true, false)); e.ordre(Reprise(emptyList(), false, 1f, false)); assertEquals(listOf("a-1"), p.ids)
        e.pause(); e.ordre(Reprise(emptyList(), false, 1f, false)); assertTrue(p.ids.isEmpty())
    }

    @Test fun `l'application relancee recharge ce qui jouait`() {
        e.ordre(Reprise(listOf("a-3"), true, 1f, true)); assertEquals(listOf("a-3"), p.ids); assertTrue(p.lance)
    }

    @Test fun `le client lit la page et dit les refus`() = runTest {
        var r = Answer(200, """{"lecteur":"media_player.auto","etat":{"etat":"pause","titre":"Un titre","duree":200,"position":12,"volume":40,"aleatoire":true,"repetition":"all","pochette":"abc"},"file":{"suivants":[{"uri":"x://track/1","type":"track","nom":"Deux","image":"i1"},{"nom":"sans uri"}]}}""")
        val vus = mutableListOf<String>()
        val c = ClientMusique { Porte { m, chemin, corps -> vus += "$m $chemin ${corps?.decodeToString() ?: ""}".trim(); r } }
        val l = (c.lecture() as ReponseMusique.Ok).valeur
        assertEquals(EtatLecture.Pause, l.etat); assertEquals(40, l.volume); assertEquals(Repetition.Tout, l.repetition); assertEquals("Deux", l.suivants.single().nom)
        r = Answer(200, """{"ok":true}""")
        c.commande("volume", 30.0); c.joue(l.suivants[0], ModeJouer.Ensuite)
        assertEquals("""POST /site/app/musique/lecteur/commande {"commande":"volume","valeur":30.0}""", vus[1])
        assertEquals("""POST /site/app/musique/lecteur/jouer {"uri":"x://track/1","type":"track","mode":"next"}""", vus[2])
        c.cherche("l'été & moi"); assertEquals("GET /site/app/musique/lecteur/chercher?q=l%27%C3%A9t%C3%A9%20%26%20moi", vus[3])
        r = Answer(409, """{"ok":false,"error":"absente"}""")
        assertTrue("Music Assistant" in (c.lecture() as ReponseMusique.Refus).phrase)
        assertEquals("Cet autoradio n'est pas appairé à Igor.", (ClientMusique { null }.lecture() as ReponseMusique.Refus).phrase)
    }
}
