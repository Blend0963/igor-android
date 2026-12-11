package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.BinaryAnswer
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import work.igor.commun.SiteException
import work.igor.commun.coeur.PorteStt
import work.igor.commun.sport.PhotoSeance

/** Les photos de la sortie (conception du 11 décembre 2026, § 1 et § 3) : le choix, la réduction, l'adresse, le client. */
class PhotosSortieTest {
    private val debut = 1_796_000_000_000L
    private val minute = 60_000L

    // --- La fenêtre de temps et le choix des photos ---

    @Test fun `la fenetre va du debut a la fin de la seance, a 5 min pres`() {
        val f = PhotosSortie.fenetre(debut, 3600)
        assertEquals(debut - 5 * minute, f.first)
        assertEquals(debut + 3_600_000 + 5 * minute, f.last)
    }

    @Test fun `l'heure de prise, sinon l'heure d'ajout, sinon rien`() {
        assertEquals(debut, PhotosSortie.heure(debut, 1_700_000_000))
        assertEquals(1_700_000_000_000, PhotosSortie.heure(null, 1_700_000_000))
        assertEquals(1_700_000_000_000, PhotosSortie.heure(0, 1_700_000_000))
        assertNull(PhotosSortie.heure(null, null))
        assertNull(PhotosSortie.heure(-5, 0))
    }

    @Test fun `seules les photos de la fenetre sont proposees, dans l'ordre de prise, sans doublon`() {
        val l = listOf(
            PhotoTelephone(1, debut - 6 * minute), // trop tôt
            PhotoTelephone(2, debut - 5 * minute), // juste dans la marge
            PhotoTelephone(5, debut + 30 * minute),
            PhotoTelephone(3, debut + 10 * minute),
            PhotoTelephone(3, debut + 10 * minute), // doublon
            PhotoTelephone(4, debut + 60 * minute + 5 * minute), // fin + 5 min
            PhotoTelephone(6, debut + 60 * minute + 5 * minute + 1), // trop tard
            PhotoTelephone(-1, debut), // identifiant impossible
        )
        assertEquals(listOf(2L, 3L, 5L, 4L), PhotosSortie.choisir(l, debut, 3600).map { it.mediaId })
    }

    @Test fun `une seance sans duree garde sa marge`() {
        assertEquals(listOf(1L), PhotosSortie.choisir(listOf(PhotoTelephone(1, debut + 4 * minute)), debut, 0).map { it.mediaId })
        assertEquals(emptyList<PhotoTelephone>(), PhotosSortie.choisir(listOf(PhotoTelephone(1, debut + 4 * minute)), debut, -10))
    }

    // --- L'identifiant de la photo ---

    @Test fun `le pid vient de l'identifiant MediaStore, toujours le meme, et suit la regle du site`() {
        assertEquals("ms-42", PhotosSortie.pid(42))
        assertEquals(PhotosSortie.pid(42), PhotosSortie.pid(42))
        assertTrue(PhotosSortie.PID.matches(PhotosSortie.pid(Long.MAX_VALUE)!!))
        assertNull(PhotosSortie.pid(-1))
    }

    // --- La taille réduite ---

    @Test fun `1600 px de cote au plus, les proportions gardees, jamais agrandie`() {
        assertEquals(1600 to 1200, PhotosSortie.taille(4000, 3000))
        assertEquals(1200 to 1600, PhotosSortie.taille(3000, 4000))
        assertEquals(1600 to 900, PhotosSortie.taille(1920, 1080))
        assertEquals(800 to 600, PhotosSortie.taille(800, 600))
        assertEquals(1600 to 1600, PhotosSortie.taille(1600, 1600))
        assertEquals(1600 to 1, PhotosSortie.taille(10_000, 2)) // jamais zéro
        assertNull(PhotosSortie.taille(0, 100))
        assertNull(PhotosSortie.taille(100, -1))
    }

    @Test fun `l'echantillonnage du decodage ne descend jamais sous la taille voulue`() {
        assertEquals(2, PhotosSortie.echantillon(4000, 3000)) // 2000 × 1500 ≥ 1600 de côté
        assertEquals(4, PhotosSortie.echantillon(8000, 6000)) // 2000 × 1500
        assertEquals(1, PhotosSortie.echantillon(3000, 2000)) // 1500 < 1600 : on décode en entier
        assertEquals(1, PhotosSortie.echantillon(800, 600))
        assertEquals(1, PhotosSortie.echantillon(0, 0))
        assertEquals(8, PhotosSortie.echantillon(4000, 3000, 256)) // les vignettes : 500 × 375
    }

    @Test fun `l'orientation EXIF devient un quart de tour, la taille suit`() {
        assertEquals(0, PhotosSortie.rotation(1))
        assertEquals(0, PhotosSortie.rotation(0))
        assertEquals(90, PhotosSortie.rotation(6))
        assertEquals(180, PhotosSortie.rotation(3))
        assertEquals(270, PhotosSortie.rotation(8))
        assertEquals(0, PhotosSortie.rotation(99))
    }

    // --- La position et l'adresse ---

    @Test fun `la position n'est gardee que si elle est sure, et (0, 0) compte comme absente`() {
        assertEquals(45.1 to 6.2, PhotosSortie.position(45.1, 6.2))
        assertNull(PhotosSortie.position(null, 6.2))
        assertNull(PhotosSortie.position(0.0, 0.0))
        assertNull(PhotosSortie.position(91.0, 6.0))
        assertNull(PhotosSortie.position(45.0, -181.0))
        assertNull(PhotosSortie.position(Double.NaN, 6.0))
    }

    @Test fun `cinq decimales, point decimal, jamais moins zero`() {
        assertEquals("45.12346", PhotosSortie.cinq(45.123456))
        assertEquals("-1.50000", PhotosSortie.cinq(-1.5))
        assertEquals("0.00000", PhotosSortie.cinq(-0.000001))
    }

    @Test fun `l'adresse de l'envoi porte l'heure et la position, sinon rien`() {
        assertEquals("/site/app/montre/seance/s-1/photo/ms-42?t=1796000000000&lat=45.12346&lon=6.00000",
            PhotosSortie.chemin("s-1", "ms-42", debut, 45.123456, 6.0))
        assertEquals("/site/app/montre/seance/s-1/photo/ms-42?t=1796000000000", PhotosSortie.chemin("s-1", "ms-42", debut, null, null))
        assertEquals("/site/app/montre/seance/s-1/photo/ms-42?lat=45.10000&lon=6.20000", PhotosSortie.chemin("s-1", "ms-42", null, 45.1, 6.2))
        assertEquals("/site/app/montre/seance/s-1/photo/ms-42", PhotosSortie.chemin("s-1", "ms-42", 0, 0.0, 0.0))
        assertNull(PhotosSortie.chemin("S 1", "ms-42", debut, null, null))
        assertNull(PhotosSortie.chemin("s-1", "MS/42", debut, null, null))
        assertNull(PhotosSortie.chemin("s-1", "a".repeat(41), debut, null, null))
    }

    @Test fun `un JPEG commence par FF D8 FF`() {
        assertTrue(PhotosSortie.estJpeg(jpeg(10)))
        assertFalse(PhotosSortie.estJpeg(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertFalse(PhotosSortie.estJpeg("GIF89a".toByteArray()))
    }

    @Test fun `la permission demandee suit la version reelle d'Android, pas celle affichee`() {
        assertEquals(listOf("android.permission.READ_EXTERNAL_STORAGE"), PhotosSortie.permissions(26))
        assertEquals(listOf("android.permission.READ_EXTERNAL_STORAGE", "android.permission.ACCESS_MEDIA_LOCATION"), PhotosSortie.permissions(29))
        // L'autoradio : un « Android 13 » affiché sur Android 10 ou 11 ; c'est SDK_INT (29, 30) qui compte.
        assertEquals(listOf("android.permission.READ_EXTERNAL_STORAGE", "android.permission.ACCESS_MEDIA_LOCATION"), PhotosSortie.permissions(30))
        assertEquals(listOf("android.permission.READ_MEDIA_IMAGES", "android.permission.ACCESS_MEDIA_LOCATION"), PhotosSortie.permissions(33))
        // La lecture seule est indispensable ; la position des photos ne l'est pas.
        assertEquals("android.permission.READ_MEDIA_IMAGES", PhotosSortie.permissionLecture(34))
        assertEquals("android.permission.READ_EXTERNAL_STORAGE", PhotosSortie.permissionLecture(32))
    }

    // --- Le client du site ---

    @Test fun `l'envoi part en PUT image jpeg, par la porte brute quand elle existe`() = runTest {
        val p = PorteComplete(Answer(200, """{"ok":true}"""))
        val a = ClientPhotos(p).envoie("/site/app/montre/seance/s-1/photo/ms-1?t=1", jpeg(20))
        assertEquals(200, a.status)
        assertEquals(listOf("PUT /site/app/montre/seance/s-1/photo/ms-1?t=1 image/jpeg"), p.appels)
        // Une porte sans corps brut : l'envoi passe quand même (le site lit les octets quel que soit le type).
        val simple = FaussePorte(Answer(200, """{"ok":true}"""))
        ClientPhotos(simple).envoie("/site/app/montre/seance/s-1/photo/ms-1", jpeg(20))
        assertEquals("PUT", simple.appels.single().first)
    }

    @Test fun `les reponses de l'envoi, mots fermes du contrat`() {
        assertEquals(IssuePhoto.Faite, ClientPhotos.issue(Answer(200, """{"ok":true}""")))
        assertEquals(IssuePhoto.Deja, ClientPhotos.issue(Answer(200, """{"ok":true,"deja":true}""")))
        assertEquals(IssuePhoto.SeanceInconnue, ClientPhotos.issue(Answer(404, """{"ok":false,"error":"séance inconnue"}""")))
        assertEquals(IssuePhoto.TropDePhotos, ClientPhotos.issue(Answer(409, """{"ok":false,"error":"trop de photos"}""")))
        assertEquals(IssuePhoto.TropGrosse, ClientPhotos.issue(Answer(413, "")))
        assertEquals(IssuePhoto.Refusee, ClientPhotos.issue(Answer(400, """{"ok":false,"error":"pas un jpeg"}""")))
        // Une route absente (site d'avant), un quota, une panne : on attend.
        assertEquals(IssuePhoto.Attendre, ClientPhotos.issue(Answer(404, """{"ok":false,"error":"not found"}""")))
        assertEquals(IssuePhoto.Attendre, ClientPhotos.issue(Answer(429, "{}")))
        assertEquals(IssuePhoto.Attendre, ClientPhotos.issue(Answer(502, "{}")))
        assertEquals(IssuePhoto.Attendre, ClientPhotos.issue(Answer(409, """{"ok":false,"error":"autre"}""")))
    }

    @Test fun `la liste des photos est lue strictement`() = runTest {
        val p = FaussePorte(Answer(200, """{"photos":[
            {"id":"ms-1","t":1796000000000,"lat":45.12345,"lon":6.5,"octets":123456},
            {"id":"ms-2","t":null,"lat":null,"lon":null,"octets":99},
            {"id":"MAUVAIS ID","t":1,"lat":1,"lon":1,"octets":1},
            {"id":"ms-3","t":"hier","lat":200,"lon":6,"octets":5},
            "pas un objet"
        ],"autre":true}"""))
        val l = ClientPhotos(p).liste("s-1")
        assertEquals("GET" to "/site/app/montre/seance/s-1/photos", p.appels.single().let { it.first to it.second })
        assertEquals(listOf(
            PhotoSite("ms-1", 1_796_000_000_000, 45.12345, 6.5, 123_456),
            PhotoSite("ms-2", null, null, null, 99),
            PhotoSite("ms-3", null, null, null, 5),
        ), l)
    }

    @Test fun `la liste d'un site d'avant ou d'une seance inconnue est vide, un refus leve`() = runTest {
        assertEquals(emptyList<PhotoSite>(), ClientPhotos(FaussePorte(Answer(404, """{"ok":false,"error":"séance inconnue"}"""))).liste("s-1"))
        try { ClientPhotos(FaussePorte(Answer(403, "{}"))).liste("s-1"); fail() } catch (e: SiteException) { assertEquals(403, e.status) }
        try { ClientPhotos(FaussePorte(Answer(200, "pas du json"))).liste("s-1"); fail() } catch (e: SiteException) { assertEquals(200, e.status) }
        try { ClientPhotos(FaussePorte()).liste("S 1"); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
    }

    @Test fun `les octets d'une photo, seulement un JPEG, 404 rend null`() = runTest {
        val p = PorteComplete(octets = BinaryAnswer(200, "image/jpeg", jpeg(50)))
        assertArrayEquals(jpeg(50), ClientPhotos(p).octets("s-1", "ms-1"))
        assertEquals(listOf("GET /site/app/montre/seance/s-1/photo/ms-1"), p.appels)
        assertNull(ClientPhotos(PorteComplete(octets = BinaryAnswer(404, "application/json", "{}".toByteArray()))).octets("s-1", "ms-1"))
        assertNull(ClientPhotos(PorteComplete(octets = BinaryAnswer(200, "text/html", jpeg(50)))).octets("s-1", "ms-1"))
        assertNull(ClientPhotos(PorteComplete(octets = BinaryAnswer(200, "image/jpeg", "<html>".toByteArray()))).octets("s-1", "ms-1"))
        try { ClientPhotos(PorteComplete(octets = BinaryAnswer(403, "", ByteArray(0)))).octets("s-1", "ms-1"); fail() } catch (e: SiteException) { assertEquals(403, e.status) }
        // Une porte qui ne sait pas lire d'octets : rien.
        assertNull(ClientPhotos(FaussePorte()).octets("s-1", "ms-1"))
    }

    @Test fun `retirer une photo, DELETE, deja partie, c'est fait, un refus leve`() = runTest {
        val p = FaussePorte(Answer(200, """{"ok":true}"""), Answer(404, """{"ok":false,"error":"introuvable"}"""), Answer(403, "{}"))
        val c = ClientPhotos(p)
        c.retire("s-1", "ms-1")
        c.retire("s-1", "ms-1")
        try { c.retire("s-1", "ms-1"); fail() } catch (e: SiteException) { assertEquals(403, e.status) }
        assertTrue(p.appels.all { it.first == "DELETE" && it.second == "/site/app/montre/seance/s-1/photo/ms-1" })
        try { c.retire("s-1", "../x"); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
    }

    @Test fun `PhotosSeance pour la carte, la liste, puis les octets de chaque photo`() = runTest {
        val p = PorteComplete(Answer(200, """{"photos":[{"id":"ms-7","t":5,"lat":45.0,"lon":6.0,"octets":10}]}"""),
            octets = BinaryAnswer(200, "image/jpeg", jpeg(10)))
        val s = PhotosSeanceSite(ClientPhotos(p))
        assertEquals(listOf(PhotoSeance("ms-7", 5, 45.0, 6.0)), s.liste("s-9"))
        assertArrayEquals(jpeg(10), s.octets("ms-7"))
        assertEquals("GET /site/app/montre/seance/s-9/photo/ms-7", p.appels.last())
        // Une photo d'une liste jamais lue : rien.
        assertNull(s.octets("ms-8"))
    }

    // --- La file d'envoi ---

    private fun element(i: Int, seance: String = "s-1") = Triple(seance, "ms-$i", jpeg(100 + i))

    private fun FilePhotos.met(i: Int, seance: String = "s-1"): Boolean {
        val (s, pid, o) = element(i, seance)
        return ajoute(s, pid, debut + i, 45.0, 6.0, o)
    }

    @Test fun `la file envoie dans l'ordre, une a la fois, et efface ce qui est fait`() = runTest {
        val r = FauxRangement()
        val f = FilePhotos(r)
        assertTrue(f.met(1)); assertTrue(f.met(2)); assertTrue(f.met(3, "s-2"))
        assertEquals(2, f.enAttente("s-1"))
        val envoyes = mutableListOf<String>()
        val e = f.envoie { chemin, o -> envoyes += chemin; assertTrue(PhotosSortie.estJpeg(o)); if (envoyes.size == 2) Answer(200, """{"ok":true,"deja":true}""") else Answer(200, """{"ok":true}""") }
        assertEquals(listOf(
            "/site/app/montre/seance/s-1/photo/ms-1?t=${debut + 1}&lat=45.00000&lon=6.00000",
            "/site/app/montre/seance/s-1/photo/ms-2?t=${debut + 2}&lat=45.00000&lon=6.00000",
            "/site/app/montre/seance/s-2/photo/ms-3?t=${debut + 3}&lat=45.00000&lon=6.00000",
        ), envoyes)
        assertEquals(EtatFilePhotos(0, 0, null), e)
        assertTrue(r.fichiers.isEmpty())
    }

    @Test fun `hors ligne ou site en panne, tout reste, dans l'ordre, et repart ensuite`() = runTest {
        val r = FauxRangement()
        val f = FilePhotos(r)
        f.met(1); f.met(2)
        assertEquals(ArretMontre.HorsLigne, f.envoie { _, _ -> throw SiteException(0, "Pas de réseau.") }.arret)
        assertEquals(ArretMontre.TropTot, f.envoie { _, _ -> Answer(429, "{}") }.arret)
        assertEquals(ArretMontre.SiteTropAncien, f.envoie { _, _ -> Answer(404, """{"ok":false,"error":"not found"}""") }.arret)
        assertEquals(2, f.etat().enAttente)
        // Le téléphone redémarre : la file est relue sur le disque.
        val relue = FilePhotos(r)
        assertEquals(2, relue.enAttente("s-1"))
        val envoyes = mutableListOf<String>()
        relue.envoie { c, _ -> envoyes += c.substringAfter("photo/").substringBefore("?"); Answer(200, """{"ok":true}""") }
        assertEquals(listOf("ms-1", "ms-2"), envoyes)
    }

    @Test fun `seance inconnue, trop de photos, trop grosse, refusee, abandonnee et comptee, la file continue`() = runTest {
        val f = FilePhotos(FauxRangement())
        (1..5).forEach { f.met(it) }
        val reponses = ArrayDeque(listOf(
            Answer(404, """{"ok":false,"error":"séance inconnue"}"""), Answer(409, """{"ok":false,"error":"trop de photos"}"""),
            Answer(413, ""), Answer(400, """{"ok":false,"error":"pas un jpeg"}"""), Answer(200, """{"ok":true}"""),
        ))
        val e = f.envoie { _, _ -> reponses.removeFirst() }
        assertEquals(EtatFilePhotos(0, 4, null), e)
        assertEquals(IssuePhoto.Refusee, f.derniereRefus)
    }

    @Test fun `la file refuse ce qui n'est pas un JPEG, trop gros, ou des identifiants illisibles`() {
        val f = FilePhotos(FauxRangement())
        assertFalse(f.ajoute("s-1", "ms-1", null, null, null, "pas un jpeg".toByteArray()))
        assertFalse(f.ajoute("s-1", "ms-1", null, null, null, jpeg(PhotosSortie.OCTETS_MAX + 1)))
        assertFalse(f.ajoute("S 1", "ms-1", null, null, null, jpeg(10)))
        assertFalse(f.ajoute("s-1", "ms 1", null, null, null, jpeg(10)))
        assertEquals(0, f.etat().enAttente)
    }

    @Test fun `la meme photo ajoutee deux fois ne part qu'une fois, la file a ses bornes`() = runTest {
        val f = FilePhotos(FauxRangement(), maxElements = 2, maxOctets = 1_000)
        assertTrue(f.met(1)); assertTrue(f.met(1))
        assertEquals(1, f.etat().enAttente)
        assertTrue(f.met(2))
        assertFalse(f.met(3)) // pleine en nombre
        val petite = FilePhotos(FauxRangement(), maxOctets = 150)
        assertTrue(petite.met(1)); assertTrue(petite.met(2) == false)
    }

    @Test fun `oublier une seance ou tout vider retire ses photos de la file`() = runTest {
        val r = FauxRangement()
        val f = FilePhotos(r)
        f.met(1); f.met(2, "s-2")
        f.oublieSeance("s-1")
        assertEquals(0, f.enAttente("s-1"))
        assertEquals(1, f.enAttente("s-2"))
        f.vide()
        assertEquals(0, f.etat().enAttente)
        assertTrue(r.fichiers.isEmpty())
    }

    @Test fun `une file videe pendant un envoi ne remet rien`() = runTest {
        val r = FauxRangement()
        val f = FilePhotos(r)
        f.met(1); f.met(2)
        val e = f.envoie { _, _ -> f.vide(); Answer(200, """{"ok":true}""") }
        assertEquals(0, e.enAttente)
        assertTrue(r.fichiers.isEmpty())
    }

    @Test fun `un fichier abime sur le disque est oublie a la relecture`() {
        val r = FauxRangement()
        FilePhotos(r).met(1)
        val nom = r.fichiers.keys.first { it.endsWith(".json") }
        r.fichiers[nom] = """{"seance":"s-1","pid":"ms-1","chemin":"/ailleurs"}""".toByteArray()
        assertEquals(0, FilePhotos(r).etat().enAttente)
        assertTrue(r.fichiers.isEmpty())
    }

    companion object {
        fun jpeg(n: Int) = ByteArray(n) { i -> when (i) { 0 -> 0xFF.toByte(); 1 -> 0xD8.toByte(); 2 -> 0xFF.toByte(); else -> (i % 7).toByte() } }
    }
}

/** Une porte qui sait aussi envoyer un corps brut (avec son type) et lire des octets, comme celle du téléphone. */
private class PorteComplete(vararg reponses: Answer, private val octets: BinaryAnswer? = null) : Porte, PorteStt, PorteOctets {
    val appels = mutableListOf<String>()
    private val script = ArrayDeque(reponses.toList())
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { appels += "$method $path"; return script.removeFirst() }
    override suspend fun appelBrut(method: String, path: String, body: ByteArray, contentType: String): Answer {
        appels += "$method $path $contentType"; return script.removeFirst()
    }
    override suspend fun octets(path: String): BinaryAnswer { appels += "GET $path"; return octets ?: throw SiteException(0, "Pas de réseau.") }
}
