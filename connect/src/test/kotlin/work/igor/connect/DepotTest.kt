// Igor Connect (AGPL-3.0, voir LICENSE) : les essais du dépôt (ce que Connect garde jusqu'à l'accusé d'Igor).
package work.igor.connect

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.Temps

class DepotTest {
    @get:Rule val dossier = TemporaryFolder()

    private var maintenant = 1_796_500_000_000L
    private val jour = 24 * 3600 * 1000L

    private fun depot() = Depot(dossier.root, { maintenant })

    @Test
    fun `garder range le fichier et retient sa cle`() {
        val d = depot()
        val octets = byteArrayOf(1, 2, 3)
        assertEquals("4-12-1796003600", d.garder("4-12-1796003600", 4, octets))
        assertTrue(d.dejaRecu("4-12-1796003600"))
        assertFalse(d.dejaRecu("4-13-1796003600"))
        val e = d.entrants().single()
        assertEquals("4-12-1796003600", e.cle)
        assertEquals(4, e.type)
        assertArrayEquals(octets, d.lireEntrant(e))
    }

    @Test
    fun `les fichiers recus et les cles survivent a un redemarrage`() {
        depot().garder("32-3-1796003600", 32, byteArrayOf(9))
        val d = depot()
        assertTrue(d.dejaRecu("32-3-1796003600"))
        assertEquals(32, d.entrants().single().type)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `garder refuse un nom qui sort du dossier`() {
        depot().garder("../4-1-2", 4, byteArrayOf(1))
    }

    @Test
    fun `ecrire annonce la donnee, Lire la rend, Accuser l efface`() {
        val d = depot()
        val dispo = d.ecrire("s-39-1796003600", Sorte.Seance, "{}".toByteArray())
        assertEquals(Disponible("s-39-1796003600", Sorte.Seance, 2), dispo)
        assertEquals(listOf(dispo), d.disponibles())
        val (sorte, fichier) = d.fichier("s-39-1796003600")!!
        assertEquals(Sorte.Seance, sorte)
        assertEquals("{}", fichier.readText())
        assertTrue(d.accuser("s-39-1796003600"))
        assertNull(d.fichier("s-39-1796003600"))
        assertTrue(d.disponibles().isEmpty())
        assertFalse(d.accuser("s-39-1796003600"))
    }

    @Test
    fun `un identifiant douteux n ouvre rien`() {
        val d = depot()
        d.ecrire("f-1-2", Sorte.Fit, byteArrayOf(1))
        assertNull(d.fichier("../f-1-2"))
        assertNull(d.fichier("F-1-2"))
        assertNull(d.fichier(""))
        assertFalse(d.accuser("../../cles"))
        assertEquals(1, d.disponibles().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `ecrire refuse un identifiant douteux`() {
        depot().ecrire("s/../x", Sorte.Seance, byteArrayOf(1))
    }

    @Test
    fun `un fichier abime va de cote puis disparait apres 7 jours`() {
        val d = depot()
        d.garder("4-5-1796003600", 4, byteArrayOf(1, 2))
        d.mettreDeCote(d.entrants().single())
        assertTrue(d.entrants().isEmpty())
        assertEquals(listOf("4-5-1796003600"), d.misDeCote())
        assertTrue(d.disponibles().isEmpty())
        maintenant += 6 * jour
        d.purger()
        assertEquals(1, d.misDeCote().size)
        maintenant += 2 * jour
        d.purger()
        assertTrue(d.misDeCote().isEmpty())
    }

    @Test
    fun `les cles sont gardees 90 jours`() {
        val d = depot()
        d.garder("4-6-1796003600", 4, byteArrayOf(1))
        d.oublierEntrant(d.entrants().single())
        maintenant += 89 * jour
        d.purger()
        assertTrue(depot().dejaRecu("4-6-1796003600"))
        maintenant += 2 * jour
        d.purger()
        assertFalse(depot().dejaRecu("4-6-1796003600"))
    }

    @Test
    fun `les reglages sont gardes`() {
        val d = depot()
        assertEquals(15, d.synchroMin)
        assertNull(d.numeroSerie)
        d.synchroMin = 30
        d.numeroSerie = 3_912_345_678L
        d.derniereSynchro = maintenant
        val e = depot()
        assertEquals(30, e.synchroMin)
        assertEquals(3_912_345_678L, e.numeroSerie)
        assertEquals(maintenant, e.derniereSynchro)
    }

    @Test
    fun `tout effacer ne laisse rien`() {
        val d = depot()
        d.garder("4-7-1796003600", 4, byteArrayOf(1))
        d.ecrire("j-2026-05-10-32-1-2", Sorte.Jour, byteArrayOf(1))
        d.garder("4-8-1796003600", 4, byteArrayOf(1))
        d.mettreDeCote(d.entrants().first())
        d.numeroSerie = 1L
        d.toutEffacer()
        assertTrue(d.entrants().isEmpty())
        assertTrue(d.disponibles().isEmpty())
        assertTrue(d.misDeCote().isEmpty())
        assertFalse(d.dejaRecu("4-7-1796003600"))
        assertNull(depot().numeroSerie)
    }

    @Test
    fun `la derniere meteo est gardee avec son heure de reception, puis effacee`() {
        val m = Meteo("Lieu-Essai", maintenant, Temps(maintenant, 12.5, 3))
        assertNull(depot().meteo())
        depot().garderMeteo(m)
        val d = depot() // après un redémarrage
        assertEquals(m, d.meteo())
        assertEquals(maintenant, d.meteoRecue)
        d.toutEffacer()
        assertNull(d.meteo())
        assertNull(d.meteoRecue)
    }
}
