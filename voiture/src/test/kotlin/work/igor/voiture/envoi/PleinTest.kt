package work.igor.voiture.envoi

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le plein saisi sur l'autoradio (croquis 147, D) : l'élément `plein` de la file, et ce que le carnet en dit. Chiffres inventés. */
class PleinTest {
    @Test fun `l'élément porte exactement {litres, prix_litre, km}, et se relit`() {
        val e = Elements.plein(42.456, 1.7891, 123_456, 1_765_000_000_000, id = "0".repeat(31) + "2")!!
        assertEquals(Sorte.Plein, e.sorte)
        val corps = String(Charges.element(e))
        assertEquals("""{"v":1,"id":"${"0".repeat(31)}2","kind":"plein","at":1765000000000,"heure_douteuse":false,"data":{"litres":42.46,"prix_litre":1.789,"km":123456}}""", corps)
        assertEquals(e, Charges.lisElement(corps))
        assertEquals("""{"litres":40.0,"km":1}""", Elements.plein(40.0, null, 1, 1)!!.donnees.toString())
    }

    @Test fun `hors des bornes du script, pas d'élément`() {
        assertNull(Elements.plein(0.05, null, 1, 1))
        assertNull(Elements.plein(100.5, null, 1, 1))
        assertNull(Elements.plein(Double.NaN, null, 1, 1))
        assertNull(Elements.plein(40.0, 4.01, 1, 1))
        assertNull(Elements.plein(40.0, -0.1, 1, 1))
        assertNull(Elements.plein(40.0, null, 1_000_000, 1))
        assertNull(Elements.plein(40.0, null, -1, 1))
    }

    @Test fun `non regle chez la maison - mis de cote avec sa raison, la file continue`() = runTest {
        val f = FileEnvoi(FausseMemoire(), FausseHorloge())
        val a = Elements.plein(40.0, 1.8, 1_000, 1, id = "a".repeat(32))!!
        f.ajoute(a)
        f.envoie(ClientVoiture(FaussePorte(refus(400, "non réglé")))::element)
        assertEquals(EtatElement.MisDeCote, f.etatDe(a.id))
        assertEquals("plein non réglé chez la maison", f.misDeCote().single().raison)
    }

    @Test fun `le carnet dit si le plein se saisit`() {
        assertTrue(CarnetWire.lit("""{"ok":true,"at":1,"plein":true}""")!!.plein)
        assertFalse(CarnetWire.lit("""{"ok":true,"at":1}""")!!.plein)
        assertFalse(CarnetWire.lit("""{"ok":true,"at":1,"plein":1}""")!!.plein)
        assertTrue(CarnetWire.carnet(CarnetWire.ecrit(CarnetWire.lit("""{"ok":true,"at":1,"plein":true}""")!!))!!.plein)
    }
}
