// Igor Connect (AGPL-3.0, voir LICENSE) : les fichiers gardés tels quels (Sorte.Brut) dans le dépôt.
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
import work.igor.connect.contrat.Sorte

class DepotBrutTest {
    @get:Rule val dossier = TemporaryFolder()

    private fun depot() = Depot(dossier.root, { 1_796_500_000_000L })

    @Test
    fun `un brut garde son type FIT, survit a un redemarrage, puis s efface a l accuse`() {
        val octets = ByteArray(300) { it.toByte() }
        assertEquals(Disponible("b-44-3-1796003600", Sorte.Brut, 300, 44), depot().ecrire("b-44-3-1796003600", Sorte.Brut, octets, 44))
        val d = depot()
        assertEquals(listOf(Disponible("b-44-3-1796003600", Sorte.Brut, 300, 44)), d.disponibles())
        val s = d.stockee("b-44-3-1796003600")!!
        assertEquals(Sorte.Brut, s.sorte)
        assertEquals(44, s.typeFit)
        assertArrayEquals(octets, s.fichier.readBytes())
        assertEquals(Sorte.Brut, d.fichier("b-44-3-1796003600")!!.first)
        assertTrue(d.accuser("b-44-3-1796003600"))
        assertNull(d.stockee("b-44-3-1796003600"))
        assertTrue(d.disponibles().isEmpty())
    }

    @Test
    fun `les autres sortes n ont pas de type FIT`() {
        val d = depot()
        d.ecrire("s-1-2", Sorte.Seance, "{}".toByteArray())
        assertNull(d.stockee("s-1-2")!!.typeFit)
        assertNull(d.disponibles().single().typeFit)
    }

    @Test
    fun `un brut reecrit avec un autre type remplace l ancien`() {
        val d = depot()
        d.ecrire("b-1", Sorte.Brut, byteArrayOf(1), 44)
        d.ecrire("b-1", Sorte.Brut, byteArrayOf(1, 2), 68)
        assertEquals(listOf(Disponible("b-1", Sorte.Brut, 2, 68)), d.disponibles())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un brut sans type est refuse`() {
        depot().ecrire("b-1", Sorte.Brut, byteArrayOf(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un type hors d un octet est refuse`() {
        depot().ecrire("b-1", Sorte.Brut, byteArrayOf(1), 300)
    }

    @Test
    fun `un fichier brut au nom douteux n est ni annonce ni lu`() {
        val d = depot()
        val donnees = java.io.File(dossier.root, "donnees").apply { mkdirs() }
        java.io.File(donnees, "B-1.44.brut").writeBytes(byteArrayOf(1))
        java.io.File(donnees, "b-2.x.brut").writeBytes(byteArrayOf(1))
        assertTrue(d.disponibles().isEmpty())
        assertNull(d.stockee("../b-1"))
        assertFalse(d.accuser("b-2"))
    }
}
