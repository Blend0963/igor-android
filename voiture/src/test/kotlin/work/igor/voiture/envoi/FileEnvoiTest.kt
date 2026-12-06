package work.igor.voiture.envoi

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.Answer

/** La file de ce qui ne doit pas se perdre, face à une fausse porte. */
class FileEnvoiTest {
    @get:Rule val dossier = TemporaryFolder()
    private val horloge = FausseHorloge()
    private val t0 = 1_765_000_000_000
    private fun geste(n: Int, g: Geste = Geste.Plein) = Elements.geste(g, t0 + n, id = "%032x".format(n))
    private fun trajet(n: Long) = Elements.trajet(trajetFini(n), "Car", t0)!!
    private fun ids(p: FaussePorte) = p.appels.map { Charges.lisElement(it.third!!)!!.id }

    @Test fun `sent in order, one at a time, erased on 200`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        val e = listOf(trajet(1), geste(2), Elements.defauts(DEFAUTS, "Car", t0))
        e.forEach { assertTrue(f.ajoute(it)) }
        assertEquals(3, f.etat().enAttente)
        assertNull(f.etat().dernierEnvoi)
        val p = FaussePorte()
        horloge.heure = t0 + 5_000
        val etat = f.envoie(ClientVoiture(p)::element)
        assertEquals(e.map { it.id }, ids(p))
        assertTrue(p.appels.all { it.first == "POST" && it.second == "/site/app/voiture/file" })
        assertEquals(0, etat.enAttente)
        assertEquals(0, etat.refuses)
        assertEquals(t0 + 5_000, etat.dernierEnvoi)
        assertFalse(etat.horsLigne)
        assertNull(f.arret)
    }

    @Test fun `offline, everything is kept, then replayed when the network returns`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1)); f.ajoute(geste(2))
        val p = FaussePorte(null)
        val coupe = f.envoie(ClientVoiture(p)::element)
        assertEquals(2, coupe.enAttente)
        assertTrue(coupe.horsLigne)
        assertEquals(ArretFile.HorsLigne, f.arret)
        assertEquals(ArretFile.HorsLigne, coupe.arret)
        assertEquals(1, p.appels.size)
        val revenu = f.envoie(ClientVoiture(p)::element)
        assertEquals(0, revenu.enAttente)
        assertFalse(revenu.horsLigne)
        assertNull(revenu.arret)
        // Le premier est renvoyé à l'identique (même identifiant : le site ne le fait qu'une fois).
        assertEquals(p.appels[0].third, p.appels[1].third)
    }

    @Test fun `502, 503, 429 and an unknown status keep the element and stop`() = runTest {
        for ((reponse, arret) in listOf(
            refus(502, "maison injoignable") to ArretFile.MaisonInjoignable, refus(503, "non réglé") to ArretFile.NonRegle,
            refus(429, "too soon") to ArretFile.TropTot, Answer(500, "") to ArretFile.Autre, Answer(302, "") to ArretFile.Autre,
        )) {
            val f = FileEnvoi(FausseMemoire(), horloge)
            f.ajoute(geste(1)); f.ajoute(geste(2))
            val p = FaussePorte(reponse)
            val etat = f.envoie(ClientVoiture(p)::element)
            assertEquals(2, etat.enAttente)
            assertEquals(0, etat.refuses)
            assertFalse(etat.horsLigne)
            assertEquals(arret, f.arret)
            // La raison suit l'état de la file jusqu'aux écrans
            assertEquals(arret, etat.arret)
            assertEquals(1, p.appels.size)
        }
    }

    @Test fun `la raison d'un refus se dit en clair, sans adresse ni jeton`() {
        assertEquals(ArretFile.NonRegle, ArretFile.deStatut(503))
        assertEquals(ArretFile.NonAutorise, ArretFile.deStatut(403))
        assertEquals(ArretFile.NonAutorise, ArretFile.deStatut(401))
        assertEquals(ArretFile.MaisonInjoignable, ArretFile.deStatut(502))
        assertEquals(ArretFile.SiteTropAncien, ArretFile.deStatut(404))
        assertEquals(ArretFile.TropTot, ArretFile.deStatut(429))
        assertEquals(ArretFile.Autre, ArretFile.deStatut(500))
        // Le carnet : un refus du site garde son statut, tout le reste est « hors ligne »
        assertEquals(ArretFile.NonRegle, ArretFile.de(work.igor.commun.SiteException(503, "Le carnet n'est pas réglé sur le site.")))
        assertEquals(ArretFile.HorsLigne, ArretFile.de(java.io.IOException("connexion refusée par 192.0.2.7")))
        assertEquals(ArretFile.Autre, ArretFile.de(work.igor.commun.SiteException(200, "Le carnet reçu est illisible.")))
        assertEquals("non réglé sur la VM d'Igor (503)", ArretFile.NonRegle.phrase)
        assertEquals("pas autorisé (403)", ArretFile.NonAutorise.phrase)
        assertEquals("maison injoignable (502)", ArretFile.MaisonInjoignable.phrase)
        assertEquals("hors ligne", ArretFile.HorsLigne.phrase)
        assertEquals("site d'Igor trop ancien (404)", ArretFile.SiteTropAncien.phrase)
        for (a in ArretFile.entries) assertFalse(a.phrase, Regex("[0-9]+\\.[0-9]+\\.|https?:|/").containsMatchIn(a.phrase))
    }

    @Test fun `401 and 403 stop without losing anything`() = runTest {
        for (reponse in listOf(refus(401, "refused"), refus(403, "not allowed"), refus(403, "no role"))) {
            val f = FileEnvoi(FausseMemoire(), horloge)
            f.ajoute(trajet(1)); f.ajoute(geste(2))
            val p = FaussePorte(reponse)
            assertEquals(2, f.envoie(ClientVoiture(p)::element).enAttente)
            assertEquals(ArretFile.NonAutorise, f.arret)
            assertEquals(1, p.appels.size)
            assertTrue(f.refuses().isEmpty())
        }
    }

    @Test fun `400, 413, 409 too late and an unknown gesture are set aside and counted, the queue goes on`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        (1..5).forEach { f.ajoute(geste(it)) }
        val p = FaussePorte(refus(400, "requête refusée"), refus(409, "trop tard"), refus(404, "geste inconnu"), Answer(413, ""))
        val etat = f.envoie(ClientVoiture(p)::element)
        assertEquals(5, p.appels.size)
        assertEquals(0, etat.enAttente)
        assertEquals(4, etat.refuses)
        assertEquals((1..4).map { "%032x".format(it) }, f.refuses().map { it.id })
        assertEquals("trop tard", f.misDeCote()[1].raison)
        assertNull(f.arret)
        f.oublieRefuses()
        assertEquals(0, f.etat().refuses)
        assertTrue(f.refuses().isEmpty())
    }

    private fun km(n: Int, km: Int = 123_456) = Elements.kilometrage(km, t0 + n, douteuse = false, id = "%032x".format(1000 + n))!!

    @Test fun `un recalage refuse 400 non regle est mis de cote avec une raison lisible, les trajets passent`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(km(1)); f.ajoute(trajet(2))
        val p = FaussePorte(refus(400, "non réglé"))
        val etat = f.envoie(ClientVoiture(p)::element)
        assertEquals(listOf(km(1).id, trajet(2).id), ids(p))
        assertEquals(0, etat.enAttente)
        assertEquals("recalage non réglé chez la maison", f.misDeCote().single().raison)
        assertEquals(EtatElement.MisDeCote, f.etatDe(km(1).id))
        assertNull(f.arret)
    }

    @Test fun `un recalage en 503 plus de 3 fois est mis de cote, les trajets ne restent jamais bloques`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(km(1)); f.ajoute(trajet(2))
        val p = FaussePorte(refus(503, "non réglé"), refus(503, "non réglé"), refus(503, "non réglé"), refus(503, "non réglé"))
        repeat(3) {
            val etat = f.envoie(ClientVoiture(p)::element)
            assertEquals(2, etat.enAttente)
            assertEquals(ArretFile.NonRegle, f.arret)
        }
        val etat = f.envoie(ClientVoiture(p)::element)
        assertEquals(0, etat.enAttente)
        assertEquals("recalage non réglé chez la maison", f.misDeCote().single().raison)
        assertEquals(trajet(2).id, ids(p).last())
        assertNull(f.arret)
    }

    @Test fun `un recalage en 429 plus de 3 fois est mis de cote, un trajet en 503 garde tout`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(km(1)); f.ajoute(trajet(2))
        val p = FaussePorte(*Array(4) { refus(429, "too soon") })
        repeat(3) { assertEquals(ArretFile.TropTot, f.envoie(ClientVoiture(p)::element).arret) }
        assertEquals(0, f.envoie(ClientVoiture(p)::element).enAttente)
        assertEquals("recalage refusé trop souvent par le site (429)", f.misDeCote().single().raison)
        // Un trajet, lui, n'est jamais mis de côté pour un 503.
        val g = FileEnvoi(FausseMemoire(), horloge)
        g.ajoute(trajet(3))
        val q = FaussePorte(*Array(6) { refus(503, "non réglé") })
        repeat(6) { g.envoie(ClientVoiture(q)::element) }
        assertEquals(1, g.etat().enAttente)
        assertEquals(0, g.etat().refuses)
    }

    @Test fun `un recalage n'est jamais sorti de la file pleine, le nouveau remplace l'ancien`() {
        val f = FileEnvoi(FausseMemoire(), horloge, maxElements = 3)
        assertTrue(f.ajoute(km(1)))
        assertTrue(f.ajoute(geste(2))); assertTrue(f.ajoute(geste(3)))
        assertTrue(f.ajoute(geste(4)))
        assertEquals(EtatElement.EnAttente, f.etatDe(km(1).id))
        assertEquals(EtatElement.Parti, f.etatDe(geste(2).id))
        // Un nouveau recalage remplace l'ancien encore en attente (un seul est utile).
        assertTrue(f.ajoute(km(5, 123_460)))
        assertEquals(EtatElement.Parti, f.etatDe(km(1).id))
        assertEquals(EtatElement.EnAttente, f.etatDe(km(5).id))
        assertEquals(3, f.etat().enAttente)
        // Une file pleine de trajets prend encore le recalage.
        val g = FileEnvoi(FausseMemoire(), horloge, maxElements = 2)
        g.ajoute(trajet(1)); g.ajoute(trajet(2))
        assertTrue(g.ajoute(km(3)))
        assertEquals(EtatElement.EnAttente, g.etatDe(km(3).id))
    }

    @Test fun `a 404 that is not an unknown gesture is an old site, nothing is thrown away`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1))
        val etat = f.envoie(ClientVoiture(FaussePorte(Answer(404, "Not found")))::element)
        assertEquals(1, etat.enAttente)
        assertEquals(0, etat.refuses)
        assertEquals(ArretFile.SiteTropAncien, f.arret)
    }

    @Test fun `already done on the site, the element is erased`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1))
        val etat = f.envoie(ClientVoiture(FaussePorte(ok(deja = true)))::element)
        assertEquals(0, etat.enAttente)
        assertEquals(0, etat.refuses)
    }

    @Test fun `a lost answer gives a duplicate with the same id`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1))
        // Le site l'a fait, mais la réponse s'est perdue : pour l'application, c'est une panne.
        val p = FaussePorte(null, ok(deja = true))
        f.envoie(ClientVoiture(p)::element)
        assertEquals(0, f.envoie(ClientVoiture(p)::element).enAttente)
        assertEquals(ids(p)[0], ids(p)[1])
    }

    @Test fun `the same element added twice is queued once`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1)); f.ajoute(geste(2)); f.ajoute(trajet(1))
        assertEquals(2, f.etat().enAttente)
        val p = FaussePorte()
        f.envoie(ClientVoiture(p)::element)
        assertEquals(listOf(trajet(1).id, geste(2).id), ids(p))
    }

    @Test fun `only the latest reading of the faults waits`() {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(Elements.defauts(DEFAUTS, "Car", t0)); f.ajoute(geste(1))
        f.ajoute(Elements.defauts(DEFAUTS.copy(a = 43), "Car", t0 + 60_000))
        assertEquals(2, f.etat().enAttente)
    }

    @Test fun `restarted, the queue is as it was`() = runTest {
        val d = dossier.newFolder("file")
        val f = FileEnvoi(d, horloge)
        f.ajoute(trajet(1)); f.ajoute(geste(2)); f.ajoute(geste(3))
        horloge.heure = t0 + 9
        f.envoie(ClientVoiture(FaussePorte(ok(), refus(400, "requête refusée"), null))::element)
        val apres = FileEnvoi(d, horloge)
        assertEquals(1, apres.etat().enAttente)
        assertEquals(1, apres.etat().refuses)
        assertEquals(t0 + 9, apres.etat().dernierEnvoi)
        assertEquals(listOf(geste(2)), apres.refuses())
        val p = FaussePorte()
        apres.envoie(ClientVoiture(p)::element)
        assertEquals(listOf(geste(3).id), ids(p))
        assertEquals(0, FileEnvoi(d, horloge).etat().enAttente)
    }

    @Test fun `a damaged file on disk is forgotten, the rest stays`() {
        val m = FausseMemoire()
        val f = FileEnvoi(m, horloge)
        f.ajoute(trajet(1)); f.ajoute(geste(2))
        m.cles["file.e." + geste(2).id] = "{abîmé"
        m.cles["file.index"] = m.cles["file.index"] + "\n../../etc\n" + "f".repeat(32)
        val apres = FileEnvoi(m, horloge)
        assertEquals(1, apres.etat().enAttente)
    }

    @Test fun `bounded to 500 elements, the oldest that is not a trip leaves, a trip never`() {
        val f = FileEnvoi(FausseMemoire(), horloge)
        f.ajoute(trajet(1))
        (1..499).forEach { assertTrue(f.ajoute(geste(it))) }
        assertEquals(500, f.etat().enAttente)
        assertTrue(f.ajoute(geste(500)))
        assertEquals(500, f.etat().enAttente)
        assertEquals(1, f.perdus)
        assertTrue(f.ajoute(trajet(2)))
        assertEquals(500, f.etat().enAttente)
        assertEquals(2, f.perdus)
    }

    @Test fun `a queue full of trips still takes a trip, not a gesture`() = runTest {
        val f = FileEnvoi(FausseMemoire(), horloge, maxElements = 3)
        (1L..3L).forEach { f.ajoute(trajet(it)) }
        assertFalse(f.ajoute(geste(1)))
        assertTrue(f.ajoute(trajet(4)))
        assertEquals(4, f.etat().enAttente)
        val p = FaussePorte()
        f.envoie(ClientVoiture(p)::element)
        assertEquals((1L..4L).map { trajet(it).id }, ids(p))
    }

    @Test fun `bounded in bytes`() {
        val taille = Charges.element(geste(1)).size
        val f = FileEnvoi(FausseMemoire(), horloge, maxOctets = taille * 3L + 1)
        (1..5).forEach { f.ajoute(geste(it)) }
        assertEquals(3, f.etat().enAttente)
        assertEquals(2, f.perdus)
    }

    @Test fun `an element too big for the site does not enter`() {
        val f = FileEnvoi(FausseMemoire(), horloge)
        val gros = geste(1).copy(donnees = Charges.objet("{\"geste\":\"${"x".repeat(13_000)}\"}"))
        assertFalse(f.ajoute(gros))
        assertFalse(f.ajoute(geste(2).copy(id = "pas-un-identifiant")))
        assertEquals(0, f.etat().enAttente)
    }

    @Test fun `the folder memory keeps keys as files and erases them`() {
        val d = dossier.newFolder("memoire")
        val m = MemoireDossier(d)
        m.ecrit("file.index", "a\nb")
        m.ecrit("Clé/../bizarre", "x")
        assertEquals("a\nb", MemoireDossier(d).lit("file.index"))
        assertEquals("x", m.lit("Clé/../bizarre"))
        assertTrue(d.listFiles()!!.all { it.parentFile == d && !it.name.endsWith(".tmp") })
        m.ecrit("file.index", null)
        assertNull(m.lit("file.index"))
    }

    @Test fun `videe, la file ne garde rien, ni en attente, ni mis de cote, ni compteurs`() = runTest {
        val m = FausseMemoire()
        val f = FileEnvoi(m, horloge, maxElements = 2)
        f.ajoute(geste(1)); f.ajoute(geste(2)); f.ajoute(geste(3))            // un perdu : la file est pleine
        f.envoie(ClientVoiture(FaussePorte(refus(400, "requête refusée"), ok(), null))::element)
        f.ajoute(trajet(4)); f.ajoute(Elements.defauts(DEFAUTS, "Car", t0))
        f.envoie(ClientVoiture(FaussePorte(null))::element)
        assertTrue(f.etat().enAttente > 0 && f.etat().refuses == 1 && f.perdus == 1 && f.etat().horsLigne)
        f.vide()
        assertEquals(work.igor.voiture.EtatFile(enAttente = 0, refuses = 0, dernierEnvoi = null, horsLigne = false), f.etat())
        assertTrue(f.misDeCote().isEmpty())
        assertEquals(0, f.perdus)
        assertNull(f.arret)
        assertTrue("rien ne reste dans la mémoire : ${m.cles.keys}", m.cles.isEmpty())
        // Plus rien ne part, et la file sert de nouveau
        val p = FaussePorte()
        f.envoie(ClientVoiture(p)::element)
        assertTrue(p.appels.isEmpty())
        assertTrue(f.ajoute(geste(5)))
        assertEquals(1, f.etat().enAttente)
    }

    @Test fun `videe, le dossier de la file est vide, meme d'un fichier orphelin`() = runTest {
        val d = dossier.newFolder("oubli")
        val f = FileEnvoi(d, horloge)
        f.ajoute(trajet(1)); f.ajoute(geste(2))
        f.envoie(ClientVoiture(FaussePorte(ok(), refus(400, "requête refusée")))::element)
        // Un élément écrit juste avant un arrêt brutal : il n'est pas dans l'index
        java.io.File(d, "file.e." + "%032x".format(9)).writeText(String(Charges.element(geste(9))))
        java.io.File(d, "file.index.tmp").writeText("x")
        f.vide()
        assertEquals(emptyList<String>(), d.listFiles()!!.map { it.name })
        val apres = FileEnvoi(d, horloge)
        assertEquals(0, apres.etat().enAttente)
        assertEquals(0, apres.etat().refuses)
        assertNull(apres.etat().dernierEnvoi)
    }
}
