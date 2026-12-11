package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.OublierPosition
import work.igor.connect.contrat.PointJour

/** « Oublier cet appareil » : ce que la montre a laissé sur le téléphone s'en va (la montre reste appairée à Connect). */
class OubliMontreTest {
    @get:Rule val dossier = TemporaryFolder()
    private val heure = 1_765_000_000_000

    private fun fichiers() = dossier.root.walkTopDown().filter { it.isFile }.toList()

    @Test fun `oublier l'appareil vide la file, le cache et la recolte, sur le disque aussi`() {
        val montre = dossier.newFolder("montre")
        val f = FileMontre(RangementDossier(montre.resolve("file")), { heure })
        val (e, c) = ElementsMontre.jour("j1", Jour("2026-12-01", listOf(PointJour(t = 1L, bpm = 60))))!!
        assertTrue(f.ajoute(e, c))
        val cache = CacheMontre(RangementDossier(montre.resolve("cache")))
        cache.garde("resume", "{}", heure)
        val recolte = Recolte({}, f, { heure })
        assertTrue(fichiers().isNotEmpty())

        OubliMontre.appareil(montre, f, cache, recolte)

        assertEquals(0, f.etat().enAttente)
        assertNull(cache.lit("resume"))
        assertEquals(emptyList<java.io.File>(), fichiers())
        // Relue depuis le disque (un autre processus), la file est vide.
        assertEquals(0, FileMontre(RangementDossier(montre.resolve("file")), { heure }).etat().enAttente)
    }

    @Test fun `sans rien de branche, les fichiers laisses sur le disque s'en vont aussi`() {
        val montre = dossier.newFolder("montre")
        val f = FileMontre(RangementDossier(montre.resolve("file")), { heure })
        val (e, c) = ElementsMontre.jour("j1", Jour("2026-12-01", listOf(PointJour(t = 1L, bpm = 60))))!!
        f.ajoute(e, c)
        OubliMontre.appareil(montre, null, null, null)
        assertEquals(emptyList<java.io.File>(), fichiers())
    }

    @Test fun `oublier l'appareil dit a Connect d'oublier l'agenda et la position`() {
        assertEquals(listOf(AgendaMontre(heure, emptyList()), OublierPosition), OubliMontre.versConnect(heure))
    }

    @Test fun `oublier l'appareil efface les reglages des fonctions (lieux, alarmes, profil)`() {
        assertTrue("fonctions" in OubliMontre.CLES_PREFERENCES)
        assertTrue("diagnostic" in OubliMontre.CLES_PREFERENCES)
    }
}
