package work.igor.telephone.musique

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.Reconnue

/** La copie hors ligne des musiques reconnues, et ce que le désappairage en efface. */
@OptIn(ExperimentalCoroutinesApi::class)
class CopieReconnuesTest {
    @get:Rule val dossier = TemporaryFolder()
    private val id = "0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f21"
    private val r = Reconnue(id, 5, "T", "A", null, null, null, AppareilReconnu.TELEPHONE, 1)

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun fin() = Dispatchers.resetMain()

    @Test fun `la copie se range, se relit et s'efface, son fichier temporaire compris`() {
        val c = CopieReconnues(dossier.root)
        assertNull(c.lis())
        assertTrue(c.sauve(listOf(r)))
        assertEquals(listOf(r), c.lis())
        c.tmp.writeText("reste d'une écriture coupée")
        c.efface()
        assertFalse(c.fichier.exists()); assertFalse(c.tmp.exists())
        assertNull(c.lis())
    }

    @Test fun `une sauvegarde qui n'a plus lieu d'etre n'ecrit rien`() {
        val c = CopieReconnues(dossier.root)
        assertFalse(c.sauve(listOf(r)) { false })
        assertFalse(c.fichier.exists())
    }

    @Test fun `oublier l'appareil efface la copie et tout l'etat des reconnues`() {
        val c = CopieReconnues(dossier.root)
        c.sauve(listOf(r))
        c.tmp.writeText("x")
        ReconnuesTel.pose(EtatReconnues(liste = listOf(r), masques = setOf(id), horsLigne = true))
        ReconnuesTel.reconnue(id)
        ReconnuesTel.ouvre(r)
        ReconnuesTel.dit("Un mot")
        ReconnuesTel.lecteur = "media_player.salon"
        val attente = Job()
        ReconnuesTel.suppression = r to attente
        val avant = ReconnuesTel.etat.value.generation

        ReconnuesTel.oublie(dossier.root)

        assertTrue(attente.isCancelled)
        assertNull(ReconnuesTel.suppression)
        val e = ReconnuesTel.etat.value
        assertEquals(EtatReconnues(generation = e.generation), e)
        assertTrue(e.generation > avant)
        assertNull(ReconnuesTel.nouvelle.value); assertNull(ReconnuesTel.fiche.value); assertNull(ReconnuesTel.bandeau.value)
        assertNull(ReconnuesTel.lecteur)
        assertFalse(ReconnuesTel.copieLue)
        assertFalse(c.fichier.exists()); assertFalse(c.tmp.exists())
        // Une sauvegarde d'avant l'oubli (lecture en route) ne réécrit pas la copie.
        assertFalse(ReconnuesTel.sauveSi(dossier.root, avant, listOf(r)))
        assertFalse(c.fichier.exists())
    }
}
