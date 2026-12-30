package work.igor.voiture.musique

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun `une longue playlist - le total, et la suite demandee la ou l'on en est`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"titre":"Longue route","total":450,"elements":[{"uri":"library://track/1","type":"track","nom":"Un"},{"uri":"x","type":"inconnu","nom":"Deux"}]}"""))
        val c = (ClientMusique { p }.contenu(liste, 200) as ReponseMusique.Ok).valeur
        assertTrue(p.demandes.single().endsWith("&type=playlist&depuis=200")); assertEquals(450, c.total); assertEquals("les éléments illisibles comptent dans la place", 2, c.recus); assertFalse(c.encours)
        p.reponse = Answer(200, """{"titre":"","elements":[],"total":0,"encours":true}""")
        assertTrue((ClientMusique { p }.contenu(liste) as ReponseMusique.Ok).valeur.encours)
        // Un Igor d'avant ne dit pas le total : tout est là.
        p.reponse = Answer(200, """{"titre":"A","elements":[{"uri":"library://track/1","type":"track","nom":"Un"}]}"""); assertEquals(1, (ClientMusique { p }.contenu(liste) as ReponseMusique.Ok).valeur.total)
    }

    @Test fun `les episodes d'un podcast - leur date, et un seul se joue`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"titre":"Nuits","total":1,"elements":[{"uri":"deezer://podcast_episode/9","type":"podcast_episode","nom":"Le premier","duree":2520,"date":"2026-12-28"}]}"""))
        val e = (ClientMusique { p }.contenu(ElementMusique("deezer://podcast/3", TypeMusique.Podcast, "Nuits")) as ReponseMusique.Ok).valeur.elements.single()
        assertEquals(TypeMusique.Episode, e.type); assertEquals("2026-12-28", e.date); assertEquals(2520, e.dureeS)
        p.reponse = Answer(200, """{"ok":true}"""); assertEquals(false, (ClientMusique { p }.joue(e, ModeJouer.Maintenant) as ReponseMusique.Ok).valeur); assertTrue("\"type\":\"podcast_episode\"" in p.demandes.last())
        p.reponse = Answer(404, """{"error":"sans_episodes"}"""); assertEquals("Liste des épisodes indisponible pour ce podcast.", (ClientMusique { p }.contenu(e) as ReponseMusique.Refus).phrase)
    }

    @Test fun `une liste qui se prepare n'est pas une erreur`() = runBlocking {
        val p = FaussePorte(Answer(200, """{"ok":true,"encours":true}""")); assertEquals(true, (ClientMusique { p }.joue(liste, ModeJouer.Remplacer) as ReponseMusique.Ok).valeur)
        p.reponse = Answer(409, """{"error":"encours"}"""); assertEquals("Music Assistant prépare déjà une liste.", (ClientMusique { p }.joue(liste, ModeJouer.Remplacer) as ReponseMusique.Refus).phrase)
    }

    @Test fun `une image a l'identifiant du coeur (32 signes hexadecimaux) se lit et se conserve, illisible elle s'efface`() = runBlocking {
        val id = "0123456789abcdef0123456789abcdef"
        val p = FaussePorte(); val g = ImagesGardees(dossier.newFolder()); val c = ClientMusique(g) { p }
        c.image(id); c.image(id); assertEquals(1, p.demandes.size); c.oublieImage(id); c.image(id); assertEquals(2, p.demandes.size)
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

    @Test fun `la recherche groupee, l'artiste et sa presentation`() = runBlocking {
        fun x(t: String, plus: String = "") = """{"uri":"x://$t/1","type":"$t","nom":"$t"$plus}"""
        val p = FaussePorte(Answer(200, """{"titres":[],"premier":${x("artist")},"meilleurs":[${List(7) { x("track") }.joinToString(",")}]}""")); val c = ClientMusique(lecteur = { "mp.a" }) { p }
        val r = (c.cherche("a b") as ReponseMusique.Ok).valeur; assertEquals(TypeMusique.Artiste, r.premier!!.type); assertEquals(5, r.meilleurs.size); assertTrue(p.demandes.last().endsWith("/chercher?q=a%20b"))
        assertNull((ClientMusique { FaussePorte(Answer(200, "{}")) }.cherche("ab") as ReponseMusique.Ok).valeur.premier)
        val a = FaussePorte(Answer(200, """{"uri":"x","nom":"N","image":"../x","meilleurs":[],"albums":[${x("album", ",\"annee\":\"2023\"")},${x("album", ",\"annee\":\"20233\"")}]}""")); val d = ClientMusique(lecteur = { "mp.a" }) { a }
        val v = (d.artiste(r.premier!!) as ReponseMusique.Ok).valeur
        assertEquals(listOf("2023", null), v.albums.map { it.annee }); assertNull(v.image); assertTrue(v.proches.isEmpty()); assertTrue(a.demandes.last().endsWith("/artiste?uri=x%3A%2F%2Fartist%2F1&nom=artist&lecteur=mp.a"))
        assertNull((ClientMusique { FaussePorte(Answer(200, "{}")) }.apropos(r.premier!!) as ReponseMusique.Ok).valeur.texte)
        assertEquals("La page d'artiste demande un Igor plus récent.", (ClientMusique { FaussePorte(Answer(404, "{}")) }.artiste(r.premier!!) as ReponseMusique.Refus).phrase)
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
