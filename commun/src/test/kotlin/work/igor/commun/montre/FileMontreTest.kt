package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.Answer
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.Wire

/** La file d'envoi des données de la montre au site (même règles que la file de la voiture). */
class FileMontreTest {
    @get:Rule val dossier = TemporaryFolder()
    private var heure = 1_765_000_000_000
    private val accuses = mutableListOf<String>()
    private fun jour(i: Int) = ElementsMontre.jour("j$i", Jour("2026-12-0$i", listOf(PointJour(t = 1L, bpm = 60))))!!
    private fun file(r: RangementFile = FauxRangement(), max: Int = 500, octets: Long = 200L * 1024 * 1024) = FileMontre(r, { heure }, max, octets)
    private suspend fun FileMontre.envoieA(p: FaussePorte) = envoie(ClientMontre(p)::envoie) { accuses += it }

    @Test fun `un element a la fois, dans l'ordre, efface et accuse apres 200`() = runTest {
        val f = file()
        (1..3).forEach { val (e, c) = jour(it); assertTrue(f.ajoute(e, c)) }
        val p = FaussePorte()
        val etat = f.envoieA(p)
        assertEquals(listOf("j1", "j2", "j3"), accuses)
        assertEquals(3, p.appels.size)
        assertTrue(p.appels.all { it.first == "POST" && it.second == "/site/app/montre/jour" })
        assertEquals(0, etat.enAttente)
        assertEquals(heure, etat.dernierEnvoi)
        assertNull(etat.arret)
        assertEquals("2026-12-01", Wire.decodeJour(String(p.appels[0].third!!))!!.date)
    }

    @Test fun `deja recu par le site, efface et accuse`() = runTest {
        val f = file(); val (e, c) = jour(1); f.ajoute(e, c)
        f.envoieA(FaussePorte(Answer(200, """{"ok":true,"deja":true}""")))
        assertEquals(listOf("j1"), accuses)
        assertFalse(f.contient("j1"))
    }

    @Test fun `hors ligne, 401, 403, 429, 502, 503 et 404 gardent tout et s'arretent, sans accuser`() = runTest {
        for ((r, arret) in listOf(
            null to ArretMontre.HorsLigne, Answer(401, "{}") to ArretMontre.NonAutorise, Answer(403, """{"ok":false,"error":"not allowed"}""") to ArretMontre.NonAutorise,
            Answer(429, "{}") to ArretMontre.TropTot, Answer(502, "{}") to ArretMontre.MaisonInjoignable, Answer(503, "{}") to ArretMontre.NonRegle,
            Answer(404, "{}") to ArretMontre.SiteTropAncien, Answer(500, "{}") to ArretMontre.Autre,
        )) {
            accuses.clear()
            val f = file(); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
            val p = FaussePorte(r)
            val etat = f.envoieA(p)
            assertEquals("$arret", 1, p.appels.size)
            assertEquals(2, etat.enAttente)
            assertEquals(arret, etat.arret)
            assertEquals(emptyList<String>(), accuses)
        }
    }

    @Test fun `400, 409 et 413 mettent de cote, accusent (Igor garde la donnee) et continuent`() = runTest {
        for (s in listOf(400, 409, 413)) {
            accuses.clear()
            val f = file(); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
            val etat = f.envoieA(FaussePorte(Answer(s, """{"ok":false,"error":"requête refusée"}""")))
            assertEquals(0, etat.enAttente)
            assertEquals(1, etat.misDeCote)
            assertTrue(f.misDeCote("j1"))
            assertEquals(listOf("j1", "j2"), accuses)
        }
    }

    @Test fun `un autre 4xx du site (corps JSON reconnu) met aussi de cote`() = runTest {
        val f = file(); val (e, c) = jour(1); f.ajoute(e, c)
        val etat = f.envoieA(FaussePorte(Answer(422, """{"error":"bad request"}""")))
        assertEquals(1, etat.misDeCote)
        assertEquals(listOf("j1"), accuses)
    }

    @Test fun `un refus d'un intermediaire (corps qui n'est pas celui du site), sur tous, arrete la file sans rien accuser ni mettre de cote`() = runTest {
        val nginx = "<html><head><title>413 Request Entity Too Large</title></head><body><center><h1>413 Request Entity Too Large</h1></center><hr><center>nginx</center></body></html>"
        for (r in listOf(Answer(413, nginx), Answer(400, nginx), Answer(409, ""), Answer(413, "{}"), Answer(408, "délai"), Answer(422, """{"ok":false}"""),
            Answer(413, """{"error":"Payload Too Large"}"""), Answer(400, """{"error":"invalid"}"""))) {
            accuses.clear()
            val f = file(); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
            val p = FaussePorte(r).also { it.ensuite = r }
            val etat = f.envoieA(p)
            assertEquals("${r.status} ${r.body}", 2, p.appels.size)
            assertEquals(2, etat.enAttente)
            assertEquals(0, etat.misDeCote)
            assertFalse(f.misDeCote("j1"))
            assertEquals(ArretMontre.Intermediaire, etat.arret)
            assertEquals(emptyList<String>(), accuses)
        }
        assertEquals("le serveur intermédiaire refuse les gros envois", ArretMontre.Intermediaire.phrase)
    }

    @Test fun `un element bloque par l'intermediaire n'arrete pas les suivants`() = runTest {
        val f = file(); (1..3).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        val p = FaussePorte(Answer(413, "<html>413</html>"))
        val etat = f.envoieA(p)
        assertEquals(3, p.appels.size)
        assertEquals(listOf("j2", "j3"), accuses)
        assertTrue(f.contient("j1"))
        assertEquals(1, etat.enAttente)
        assertEquals(0, etat.misDeCote)
        assertEquals(ArretMontre.Intermediaire, etat.arret)
        // Le passage suivant le réessaie ; le relais l'accepte : tout est parti.
        assertNull(f.envoieA(FaussePorte()).arret)
        assertEquals(listOf("j2", "j3", "j1"), accuses)
    }

    @Test fun `seuls les mots fermes du site le reconnaissent`() {
        for (m in listOf("requête refusée", "too large", "bad request")) assertEquals(m, ClientMontre.motDuSite("""{"ok":false,"error":"$m"}"""))
        for (b in listOf("""{"error":"Payload Too Large"}""", """{"error":"invalid"}""", "{}", "<html></html>", "")) assertNull(b, ClientMontre.motDuSite(b))
    }

    @Test fun `un element mis de cote puis renvoye avec succes n'est plus de cote`() = runTest {
        val f = file(); val (e, c) = jour(1); f.ajoute(e, c)
        f.envoieA(FaussePorte(Answer(400, REFUS_SITE)))
        assertTrue(f.misDeCote("j1"))
        assertTrue(f.ajoute(e, c))
        val etat = f.envoieA(FaussePorte())
        assertFalse(f.misDeCote("j1"))
        assertEquals(0, etat.misDeCote)
        assertEquals(0, etat.enAttente)
    }

    @Test fun `remettre en attente ce qui est de cote le renvoie, sans rien perdre`() = runTest {
        val r = RangementDossier(dossier.newFolder("remet"))
        val f = file(r); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        f.envoieA(FaussePorte(Answer(400, REFUS_SITE), null))
        assertEquals(1, f.etat().misDeCote); assertEquals(1, f.etat().enAttente)
        assertEquals(1, f.remetEnAttente())
        assertEquals(0, f.etat().misDeCote)
        assertFalse(f.misDeCote("j1"))
        assertTrue(f.contient("j1"))
        assertEquals(2, f.etat().enAttente)
        assertEquals(2, file(r).etat().enAttente) // relu après un redémarrage
        assertEquals(0, file(r).etat().misDeCote)
        val p = FaussePorte()
        f.envoieA(p)
        assertEquals(2, p.appels.size)
        assertEquals("2026-12-01", Wire.decodeJour(String(p.appels.last().third!!))!!.date)
    }

    @Test fun `remettre en attente respecte les bornes de la file, le reste reste de cote`() = runTest {
        val f = file(max = 2); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        f.envoieA(FaussePorte(Answer(400, REFUS_SITE), Answer(400, REFUS_SITE)))
        assertEquals(2, f.etat().misDeCote)
        val (e, c) = jour(3); f.ajoute(e, c)
        assertEquals(1, f.remetEnAttente())
        assertEquals(2, f.etat().enAttente)
        assertEquals(1, f.etat().misDeCote)
        assertTrue(f.contient("j1"))
        assertTrue(f.misDeCote("j2"))
    }

    @Test fun `la file a de la place quand elle est a moitie vide au plus`() = runTest {
        val f = file(max = 4)
        assertTrue(f.aDeLaPlace())
        (1..3).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        assertFalse(f.aDeLaPlace())
        f.envoieA(FaussePorte(Answer(200, "{}"), null))
        assertTrue(f.aDeLaPlace())
    }

    @Test fun `les elements mis de cote sont gardes au plus 30 jours`() = runTest {
        val r = RangementDossier(dossier.newFolder("cote"))
        val f = file(r); val (e, c) = jour(1); f.ajoute(e, c)
        f.envoieA(FaussePorte(Answer(400, REFUS_SITE)))
        assertTrue(f.misDeCote("j1"))
        heure += 29L * 24 * 3_600_000
        assertEquals(1, f.envoieA(FaussePorte()).misDeCote)
        assertEquals(1, file(r).etat().misDeCote)
        heure += 2L * 24 * 3_600_000
        assertEquals(0, f.envoieA(FaussePorte()).misDeCote)
        assertFalse(f.misDeCote("j1"))
        assertEquals(0, file(r).etat().misDeCote)
        assertTrue(r.noms().isEmpty())
    }

    @Test fun `un element mis de cote relu apres un redemarrage expire aussi`() = runTest {
        val r = RangementDossier(dossier.newFolder("cote2"))
        val f = file(r); val (e, c) = jour(1); f.ajoute(e, c)
        f.envoieA(FaussePorte(Answer(409, REFUS_SITE)))
        heure += 31L * 24 * 3_600_000
        assertEquals(0, file(r).etat().misDeCote)
        assertTrue(r.noms().isEmpty())
    }

    @Test fun `la file garde ce qu'elle a apres un redemarrage, dans l'ordre`() = runTest {
        val r = RangementDossier(dossier.newFolder("montre"))
        val f = file(r); (1..3).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        f.envoieA(FaussePorte(Answer(200, "{}"), null))
        val g = file(RangementDossier(dossier.root.resolve("montre")))
        assertEquals(2, g.etat().enAttente)
        val p = FaussePorte()
        g.envoieA(p)
        assertEquals(listOf("j1", "j2", "j3"), accuses)
    }

    @Test fun `le meme identifiant remis remplace l'ancien`() = runTest {
        val f = file(); val (e, c) = jour(1); f.ajoute(e, c); f.ajoute(e, c)
        assertEquals(1, f.etat().enAttente)
    }

    @Test fun `pleine, la file refuse sans rien perdre (la donnee reste chez Connect)`() = runTest {
        val f = file(max = 2)
        (1..2).forEach { val (e, c) = jour(it); assertTrue(f.ajoute(e, c)) }
        val (e, c) = jour(3)
        assertFalse(f.ajoute(e, c))
        assertEquals(2, f.etat().enAttente)
        val petite = file(octets = 10)
        assertFalse(petite.ajoute(e, c))
    }

    @Test fun `vider efface tout, une reponse en route ne remet rien`() = runTest {
        val r = FauxRangement()
        val f = file(r); (1..2).forEach { val (e, c) = jour(it); f.ajoute(e, c) }
        f.vide()
        assertEquals(0, f.etat().enAttente)
        assertTrue(r.fichiers.isEmpty())
    }

    @Test fun `une nuit, une seance reduite et un FIT vont a leur route`() = runTest {
        val f = file()
        ElementsMontre.nuit("n1", Nuit("n1", 1, 2, emptyList()))!!.let { (e, c) -> f.ajoute(e, c) }
        val s = Fabrique.seance(Fabrique.flux(9_000))
        ElementsMontre.seance("s1", s)!!.let { (e, c) -> f.ajoute(e, c) }
        ElementsMontre.fit("f-1-1000", byteArrayOf(1, 2, 3))!!.let { (e, c) -> f.ajoute(e, c) }
        val p = FaussePorte()
        f.envoieA(p)
        assertEquals(listOf("POST /site/app/montre/nuit", "POST /site/app/montre/seance", "PUT /site/app/montre/fit/f-1-1000"), p.appels.map { "${it.first} ${it.second}" })
        assertTrue(Wire.decodeSeance(String(p.appels[1].third!!))!!.flux.t.size <= 5_000)
        assertEquals(listOf<Byte>(1, 2, 3), p.appels[2].third!!.toList())
        assertEquals(Sorte.Fit, ElementsMontre.fit("f-1", byteArrayOf(1))!!.first.sorte)
    }

    @Test fun `un identifiant de FIT qui sortirait de la route est refuse`() {
        assertNull(ElementsMontre.fit("../x", byteArrayOf(1)))
        assertNull(ElementsMontre.fit("a/b", byteArrayOf(1)))
        assertNull(ElementsMontre.fit("", byteArrayOf(1)))
        assertNull(ElementsMontre.fit("a?b=c", byteArrayOf(1)))
    }

    private companion object { const val REFUS_SITE = """{"ok":false,"error":"requête refusée"}""" }
}
