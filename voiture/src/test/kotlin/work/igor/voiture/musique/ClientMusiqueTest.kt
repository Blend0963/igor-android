package work.igor.voiture.musique

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.Answer
import work.igor.commun.BinaryAnswer
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import java.io.File

class ClientMusiqueTest {
    @get:Rule val dossier = TemporaryFolder()

    private class FaussePorte(var reponse: Answer = Answer(200, "{}"), var image: BinaryAnswer = BinaryAnswer(200, "image/jpeg", byteArrayOf(1, 2, 3))) : Porte, PorteOctets {
        val demandes = mutableListOf<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { demandes += "$method $path ${body?.decodeToString().orEmpty()}".trim(); return reponse }
        override suspend fun octets(path: String): BinaryAnswer { demandes += path; return image }
    }
    private val liste = ElementMusique("library://playlist/7", TypeMusique.Playlist, "Longue route")

    @Test fun `le contenu d'une playlist, avec l'enceinte choisie`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"titre":"Longue route","elements":[{"uri":"library://track/1","type":"track","nom":"Un"},{"uri":"x","type":"inconnu","nom":"Deux"}]}"""))
        val r = ClientMusique(lecteur = { "media_player.cour" }) { p }.contenu(liste) as ReponseMusique.Ok
        assertEquals("Longue route", r.valeur.titre); assertEquals(listOf("Un"), r.valeur.elements.map { it.nom })
        assertEquals("GET /site/app/musique/lecteur/contenu?uri=library%3A%2F%2Fplaylist%2F7&type=playlist&lecteur=media_player.cour", p.demandes.single())
    }

    @Test fun `deux cents titres au plus`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"elements":[${(1..300).joinToString(",") { """{"uri":"library://track/$it","type":"track","nom":"T$it"}""" }}]}"""))
        assertEquals(200, (ClientMusique { p }.contenu(liste) as ReponseMusique.Ok).valeur.elements.size)
    }

    @Test fun `un Igor d'avant le dit, sans rien casser`() = runBlocking {
        val r = ClientMusique { FaussePorte(Answer(404, "{}")) }.contenu(liste) as ReponseMusique.Refus
        assertEquals(404, r.code); assertEquals("Le détail demande un Igor plus récent.", r.phrase)
    }

    @Test fun `sans enceinte choisie, rien n'est nomme`() = runBlocking {
        val p = FaussePorte(); val c = ClientMusique { p }
        c.commande("volume", 30.0); c.joue(liste, ModeJouer.Remplacer); c.favori()
        assertTrue(p.demandes.none { "lecteur\"" in it }); assertTrue(p.demandes[0].endsWith("""{"commande":"volume","valeur":30.0}"""))
    }

    @Test fun `les enceintes et leur groupe`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"lecteur":"media_player.a","etat":{"etat":"lecture"},"lecteurs":[{"lecteur":"media_player.a","nom":"Nord","etat":"lecture","groupe":["media_player.a","media_player.b"]},{"lecteur":"media_player.b","nom":"Sud","etat":"arret"},{"nom":"Sans numéro"}]}"""))
        val c = ClientMusique(lecteur = { "media_player.a" }) { p }
        val l = (c.lecture() as ReponseMusique.Ok).valeur
        assertEquals(listOf("Nord", "Sud"), l.lecteurs.map { it.nom }); assertEquals(2, l.enceinte!!.groupe.size)
        c.groupe("media_player.a", "media_player.b", false)
        assertTrue(p.demandes.last().endsWith("""{"lecteur":"media_player.a","avec":["media_player.b"],"action":"quitter"}"""))
    }

    @Test fun `une image recue n'est plus redemandee, un echec l'est`() = runBlocking {
        val p = FaussePorte(image = BinaryAnswer(502, null, ByteArray(0))); val g = ImagesGardees(dossier.newFolder())
        assertNull(ClientMusique(g) { p }.image("abc")); p.image = BinaryAnswer(200, "image/png", byteArrayOf(4, 5))
        assertArrayEquals(byteArrayOf(4, 5), ClientMusique(g) { p }.image("abc")); assertArrayEquals(byteArrayOf(4, 5), ClientMusique(g) { null }.image("abc"))
        assertEquals(2, p.demandes.size)
    }

    @Test fun `la place des images est bornee, les plus anciennes partent`() {
        val d = File(dossier.root, "p"); val g = ImagesGardees(d, 1_000)
        for (i in 1..12) { g.ecrit("i$i", ByteArray(100)); File(d, "i$i").setLastModified(i * 10_000L) }
        assertTrue(d.listFiles()!!.sumOf { it.length() } <= 1_000); assertNull(g.lit("i1")); assertEquals(100, g.lit("i12")!!.size)
        g.ecrit("../dehors", ByteArray(10)); assertNull(g.lit("../dehors")); assertTrue(!File(dossier.root, "dehors").exists())
        g.ecrit("grosse", ByteArray(500)); assertNull(g.lit("grosse"))
    }
}
