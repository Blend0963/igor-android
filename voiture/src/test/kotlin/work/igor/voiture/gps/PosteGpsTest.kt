package work.igor.voiture.gps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Journal
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps

/** Le poste GPS : l'arbitre et le seul écrivain de la position fictive, avec un faux fournisseur d'Android. */
class PosteGpsTest {
    private class Faux : FournisseurFictif {
        val gestes = mutableListOf<String>()
        var refusPose: RefusFictif? = null
        var refusEcrit: RefusFictif? = null
        var aNous = true
        var dernierAge = -1L
        override fun pose(): RefusFictif? { gestes += "pose"; return refusPose }
        override fun ecrit(p: PositionVoiture, detail: DetailGps, ageMs: Long): RefusFictif? {
            gestes += "ecrit ${p.source} ${p.a}"; dernierAge = ageMs; return refusEcrit
        }
        override fun retire() { gestes += "retire" }
        override fun aNous(): Boolean = aNous
    }

    private val faux = Faux()
    private val lignes = mutableListOf<String>()
    private val poste = PosteGps(faux).also { it.journal = object : Journal { override fun note(ligne: String) { lignes += ligne } } }
    private fun usb(a: Long) = PositionVoiture(SourceGps.Usb, 45.0, 3.0, a, 9)
    private fun tel(a: Long) = PositionVoiture(SourceGps.Telephone, 45.1, 3.1, a, null)

    @Test fun `the provider is put in place once, then each position is written`() {
        assertNull(poste.usb(usb(1_000), DetailGps.AUCUN, 1_000))
        assertNull(poste.usb(usb(2_000), DetailGps.AUCUN, 2_000))
        assertEquals(listOf("pose", "ecrit Usb 1000", "ecrit Usb 2000"), faux.gestes)
        assertEquals(SourceGps.Usb, poste.source)
        assertEquals(usb(2_000), poste.position.value)
        assertTrue(poste.tient)
    }

    @Test fun `while USB holds, the phone's positions are not written`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        poste.relais(tel(1_500), DetailGps.AUCUN, 1_500)
        assertEquals(listOf("pose", "ecrit Usb 1000"), faux.gestes)
        assertEquals(SourceGps.Usb, poste.source)
    }

    @Test fun `USB silent - the phone takes over without putting the provider again`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        poste.relais(tel(7_000), DetailGps.AUCUN, 7_000)
        assertEquals(listOf("pose", "ecrit Usb 1000", "ecrit Telephone 7000"), faux.gestes)
        assertEquals(SourceGps.Telephone, poste.source)
    }

    @Test fun `nothing fresh - the hand is given back once, no back and forth`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        poste.veille(3_000)
        poste.veille(6_000)
        poste.veille(7_000)
        poste.veille(60_000)
        assertEquals(listOf("pose", "ecrit Usb 1000", "retire"), faux.gestes)
        assertEquals(SourceGps.Aucune, poste.source)
        assertNull(poste.position.value)
        assertFalse(poste.tient)
    }

    @Test fun `the same position is written once`() {
        poste.relais(tel(1_000), DetailGps.AUCUN, 1_000)
        poste.veille(2_000)
        poste.veille(12_000)
        assertEquals(listOf("pose", "ecrit Telephone 1000"), faux.gestes)
    }

    @Test fun `not the mock location application - said, nothing held, tried again later`() {
        faux.refusPose = RefusFictif.PasChoisie
        assertEquals(RefusFictif.PasChoisie, poste.relais(tel(1_000), DetailGps.AUCUN, 1_000))
        assertEquals(RefusFictif.PasChoisie, poste.refus.value)
        assertFalse(poste.tient)
        assertEquals(SourceGps.Aucune, poste.source)
        // L'utilisateur choisit Igor dans les options pour les développeurs : la position suivante passe.
        faux.refusPose = null
        assertNull(poste.relais(tel(2_000), DetailGps.AUCUN, 2_000))
        assertNull(poste.refus.value)
        assertEquals(SourceGps.Telephone, poste.source)
    }

    @Test fun `a refusal while writing lets go of the provider`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        faux.refusEcrit = RefusFictif.PasChoisie
        assertEquals(RefusFictif.PasChoisie, poste.usb(usb(2_000), DetailGps.AUCUN, 2_000))
        assertFalse(poste.tient)
        assertEquals(SourceGps.Aucune, poste.source)
        // Android ne l'a plus, Igor la connaît encore.
        assertEquals(2_000L, poste.position.value?.a)
    }

    @Test fun `the provider vanished - put back at the next position, without an alarm`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        faux.refusEcrit = RefusFictif.Disparu
        assertNull(poste.usb(usb(2_000), DetailGps.AUCUN, 2_000))
        assertNull(poste.refus.value)
        faux.refusEcrit = null
        poste.usb(usb(3_000), DetailGps.AUCUN, 3_000)
        assertEquals(listOf("pose", "ecrit Usb 1000", "ecrit Usb 2000", "pose", "ecrit Usb 3000"), faux.gestes)
    }

    @Test fun `every 10 s - the provider taken by another application is put back`() {
        poste.relais(tel(1_000), DetailGps.AUCUN, 1_000)
        faux.aNous = false
        poste.veille(5_000)      // moins de 10 s depuis la pose : pas encore regardé
        assertEquals(listOf("pose", "ecrit Telephone 1000"), faux.gestes)
        poste.veille(11_000)
        assertEquals(listOf("pose", "ecrit Telephone 1000", "pose", "ecrit Telephone 1000"), faux.gestes)
        assertTrue(lignes.any { "remis" in it })
    }

    @Test fun `a forgotten source gives the hand back at once`() {
        poste.relais(tel(1_000), DetailGps.AUCUN, 1_000)
        poste.oublieRelais(2_000)
        assertEquals(listOf("pose", "ecrit Telephone 1000", "retire"), faux.gestes)
        // Oublier ce qui n'est pas là ne fait rien.
        poste.oublieUsb(3_000)
        poste.oublieRelais(3_000)
        assertEquals(3, faux.gestes.size)
    }

    @Test fun `the age given to Android is the one at arrival plus the wait`() {
        poste.relais(tel(10_000), DetailGps(ageMs = 4_000), 10_000)
        assertEquals(4_000, faux.dernierAge)
        // Reprise après le GPS USB, 6 s plus tard... seulement si elle est plus récente que la sienne.
        poste.usb(usb(9_000), DetailGps.AUCUN, 10_500)
        poste.veille(16_000)
        assertEquals(10_000, faux.dernierAge)
    }

    @Test fun `the journal tells who holds the position, never where`() {
        poste.usb(usb(1_000), DetailGps.AUCUN, 1_000)
        poste.relais(tel(7_000), DetailGps.AUCUN, 7_000)
        poste.veille(40_000)
        assertEquals(3, lignes.size)
        assertTrue(lignes[0].contains("GPS USB"))
        assertTrue(lignes[1].contains("téléphone"))
        assertTrue(lignes[2].contains("autoradio"))
        assertTrue(lignes.none { "45" in it })
    }

    @Test fun `Android refuses the position, Igor still knows where the car is`() {
        faux.refusPose = RefusFictif.PasChoisie
        assertEquals(RefusFictif.PasChoisie, poste.usb(usb(1_000), DetailGps.AUCUN, 1_000))
        assertEquals(SourceGps.Usb, poste.position.value?.source)
        assertEquals(RefusFictif.PasChoisie, poste.refus.value)
        assertFalse(poste.tient)
        // Plus rien de frais : plus de position.
        poste.veille(40_000)
        assertNull(poste.position.value)
    }
}
