package work.igor.voiture.envoi

import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/** Le recalage du kilométrage : l'élément de la file `kilometrage`, et ce que le carnet dit de lui. Chiffres inventés. */
class KilometrageTest {
    @Test fun `l'élément porte exactement {km}, et se relit`() {
        val e = Elements.kilometrage(123_456, 1_765_000_000_000, id = "0".repeat(31) + "1")!!
        assertEquals(Sorte.Kilometrage, e.sorte)
        val corps = String(Charges.element(e))
        assertEquals("""{"v":1,"id":"${"0".repeat(31)}1","kind":"kilometrage","at":1765000000000,"heure_douteuse":false,"data":{"km":123456}}""", corps)
        assertEquals(e, Charges.lisElement(corps))
    }

    @Test fun `hors de 0 à 2 000 000, pas d'élément`() {
        assertNull(Elements.kilometrage(-1, 1))
        assertNull(Elements.kilometrage(2_000_001, 1))
        assertEquals(0, Elements.kilometrage(0, 1)?.donnees?.get("km")?.toString()?.toInt())
        assertEquals(2_000_000, Elements.kilometrage(2_000_000, 1)?.donnees?.get("km")?.toString()?.toInt())
    }

    @Test fun `the queue tells where an element is, and hors bornes is set aside with its reason`() = runTest {
        val f = FileEnvoi(FausseMemoire(), FausseHorloge())
        val a = Elements.kilometrage(1_000, 1, id = "a".repeat(32))!!
        val b = Elements.kilometrage(2_000, 1, id = "b".repeat(32))!!
        f.ajoute(a)
        assertEquals(EtatElement.EnAttente, f.etatDe(a.id))
        f.envoie(ClientVoiture(FaussePorte(refus(400, "hors bornes")))::element)
        assertEquals(EtatElement.MisDeCote, f.etatDe(a.id))
        f.ajoute(b)
        assertEquals(EtatElement.EnAttente, f.etatDe(b.id))
        f.envoie(ClientVoiture(FaussePorte(ok()))::element)
        assertEquals(EtatElement.Parti, f.etatDe(b.id))
        assertEquals("kilométrage hors des bornes de Home Assistant", f.misDeCote().single().raison)
    }

    @Test fun `le carnet dit si le recalage est réglé, absent (site plus ancien), non`() {
        assertTrue(CarnetWire.lit("""{"ok":true,"at":1,"recalage":true}""")!!.recalage)
        assertFalse(CarnetWire.lit("""{"ok":true,"at":1}""")!!.recalage)
        assertFalse(CarnetWire.lit("""{"ok":true,"at":1,"recalage":"true"}""")!!.recalage)
        val c = CarnetWire.lit("""{"ok":true,"at":1,"recalage":true}""")!!
        assertTrue(CarnetWire.carnet(CarnetWire.ecrit(c))!!.recalage)
    }
}
