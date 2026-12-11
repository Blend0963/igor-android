package work.igor.commun.montre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Annoncer
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire

/** Ce que l'application fait de ce que Connect annonce : lire, ranger dans la file, accuser après le site. */
class RecolteTest {
    private var heure = 1_765_000_000_000
    private val ordres = mutableListOf<VersConnect>()
    private val recus = mutableListOf<RecuMontre>()
    private val file = FileMontre(FauxRangement(), { heure })
    private val r = Recolte({ ordres += it }, file, { heure }) { recus += it }
    private val jour = Jour("2026-12-06", listOf(PointJour(t = 1, bpm = 60)))

    @Test fun `disponible, lire, ranger, envoyer, accuser`() = runTest {
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(listOf<VersConnect>(Lire("j1")), ordres)
        // Annoncé encore pendant la lecture : pas de deuxième demande.
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(1, ordres.size)
        r.fichier(Fichier("j1", Sorte.Jour), Wire.encode(jour).toByteArray())
        assertEquals(listOf<RecuMontre>(RecuMontre.UnJour(jour)), recus)
        assertTrue(file.contient("j1"))
        // Dans la file : annoncé de nouveau, rien à faire.
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(1, ordres.size)
        file.envoie(ClientMontre(FaussePorte())::envoie, r::accuse)
        assertEquals(listOf(Lire("j1"), Accuser("j1")), ordres)
    }

    @Test fun `une lecture sans reponse est redemandee apres deux minutes`() {
        r.message(Disponible("j1", Sorte.Jour, 100))
        heure += 3 * 60_000
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(listOf<VersConnect>(Lire("j1"), Lire("j1")), ordres)
    }

    @Test fun `mis de cote par le site, puis annonce encore (un nouvel import), relu pour un nouvel essai`() = runTest {
        r.message(Disponible("j1", Sorte.Jour, 100))
        r.fichier(Fichier("j1", Sorte.Jour), Wire.encode(jour).toByteArray())
        file.envoie(ClientMontre(FaussePorte(Answer(400, """{"ok":false,"error":"requête refusée"}""")))::envoie) { }
        assertTrue(file.misDeCote("j1"))
        ordres.clear()
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(listOf<VersConnect>(Lire("j1")), ordres)
        r.fichier(Fichier("j1", Sorte.Jour), Wire.encode(jour).toByteArray())
        assertTrue(file.contient("j1"))
        file.envoie(ClientMontre(FaussePorte())::envoie, r::accuse)
        assertEquals(listOf(Lire("j1"), Accuser("j1")), ordres)
        assertFalse(file.misDeCote("j1"))
    }

    @Test fun `une file pleine qui retrouve de la place redemande l'annonce a Connect, une fois`() = runTest {
        val petite = FileMontre(FauxRangement(), { heure }, maxElements = 2)
        val rp = Recolte({ ordres += it }, petite, { heure })
        (1..3).forEach { i -> rp.fichier(Fichier("j$i", Sorte.Jour), Wire.encode(jour.copy(date = "2026-12-0$i")).toByteArray()) }
        assertEquals(2, petite.etat().enAttente)
        // Pleine : une annonce n'est même pas lue (rien à transférer pour le jeter).
        rp.message(Disponible("j4", Sorte.Jour, 100))
        assertTrue(ordres.isEmpty())
        rp.placeRetrouvee()
        assertTrue("encore pleine : rien", ordres.isEmpty())
        petite.envoie(ClientMontre(FaussePorte())::envoie, rp::accuse)
        ordres.clear()
        rp.placeRetrouvee()
        assertEquals(listOf<VersConnect>(Annoncer), ordres)
        rp.placeRetrouvee()
        assertEquals("une seule fois", 1, ordres.size)
    }

    @Test fun `seule une annonce pleine leve le drapeau, sans lecture`() = runTest {
        val petite = FileMontre(FauxRangement(), { heure }, maxElements = 1)
        val rp = Recolte({ ordres += it }, petite, { heure })
        rp.fichier(Fichier("j1", Sorte.Jour), Wire.encode(jour).toByteArray())
        rp.message(Disponible("j2", Sorte.Jour, 100))
        assertTrue(ordres.isEmpty())
        petite.envoie(ClientMontre(FaussePorte())::envoie, rp::accuse)
        ordres.clear()
        rp.placeRetrouvee()
        assertEquals(listOf<VersConnect>(Annoncer), ordres)
    }

    @Test fun `sans file pleine, la place retrouvee ne demande rien`() {
        r.placeRetrouvee()
        assertTrue(ordres.isEmpty())
    }

    @Test fun `un fichier illisible n'est ni range, ni accuse, ni redemande`() {
        r.message(Disponible("j1", Sorte.Jour, 100))
        r.fichier(Fichier("j1", Sorte.Jour), "pas du json".toByteArray())
        r.fichier(Fichier("j2", Sorte.Seance), null)
        assertEquals(0, file.etat().enAttente)
        r.message(Disponible("j1", Sorte.Jour, 100))
        assertEquals(listOf<VersConnect>(Lire("j1")), ordres)
        assertTrue(recus.isEmpty())
    }

    @Test fun `un FIT est range tel quel, une seance aussi, l'etat est ignore`() {
        r.message(Etat(connectee = true))
        r.fichier(Fichier("f-1", Sorte.Fit), byteArrayOf(9, 8))
        val s = Fabrique.seance(Fabrique.flux(10))
        r.fichier(Fichier("s1", Sorte.Seance), Wire.encode(s).toByteArray())
        assertEquals(2, file.etat().enAttente)
        assertEquals(listOf(RecuMontre.UnFit("f-1"), RecuMontre.UneSeance(s)), recus)
        assertTrue(ordres.isEmpty())
    }

    @Test fun `une annonce trop grosse n'est pas lue`() {
        r.message(Disponible("x", Sorte.Fit, 500L * 1024 * 1024))
        assertTrue(ordres.isEmpty())
    }
}

/** Le cache des 30 derniers jours, pour lire les pages sans réseau. */
class CacheMontreTest {
    private val jour = 24 * 3_600_000L
    private val t0 = 1_765_000_000_000

    @Test fun `garde, relit, et oublie au-dela de 30 jours`() {
        val r = FauxRangement()
        val c = CacheMontre(r)
        c.garde("resume", "{\"a\":1}", t0)
        c.garde("seance-s1", "{\"b\":2}", t0 - 40 * jour)
        assertEquals("{\"a\":1}", c.lit("resume"))
        c.purge(t0)
        assertEquals(null, c.lit("seance-s1"))
        assertEquals("{\"a\":1}", CacheMontre(r).lit("resume"))
        c.vide()
        assertEquals(null, c.lit("resume"))
    }

    @Test fun `une seance effacee sur le site sort du cache, pas les autres`() {
        val c = CacheMontre(FauxRangement())
        c.garde("seance-s1", "{}", t0)
        c.garde("seance-s2", "{}", t0)
        c.efface("seance-s1")
        assertEquals(null, c.lit("seance-s1"))
        assertEquals("{}", c.lit("seance-s2"))
    }

    @Test fun `une cle bizarre n'ecrit rien`() {
        val r = FauxRangement()
        CacheMontre(r).garde("../x", "1", t0)
        assertTrue(r.fichiers.isEmpty())
    }
}

/** Les écritures des chiffres (durées, allures, distances), en français. */
class FormatsTest {
    @Test fun `durees, allures, distances`() {
        assertEquals("52:40", Formats.duree(3160))
        assertEquals("1:48:10", Formats.duree(6490))
        assertEquals("7 h 12", Formats.heures(7 * 3600 + 12 * 60))
        assertEquals("35 min", Formats.heures(35 * 60))
        assertEquals("5:04", Formats.allure(10_000.0, 3040))
        assertEquals(null, Formats.allure(0.0, 3040))
        assertEquals("10,4", Formats.km(10_400.0))
        assertEquals("8 412", Formats.entier(8412))
        assertEquals("Course", Formats.sport("course"))
        assertEquals("Randonnée", Formats.sport("randonnee"))
    }
}
