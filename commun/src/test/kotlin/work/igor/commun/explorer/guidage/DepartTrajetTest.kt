package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.PointGeo

class DepartTrajetTest {
    private val gare = PointGeo(48.9000, 2.3000)
    private fun aM(m: Double) = PointGeo(48.9000 + m / 111_195.0, 2.3000)
    private fun lieu(nom: String, p: PointGeo, vararg e: Destination) = Destination(p, nom, e.toList(), emptyList())

    @Test fun `sans autre depart, le GPS part comme avant`() {
        for (ici in listOf(null, gare)) {
            val p = DepartTrajet.place(null, ici)
            assertEquals(PlaceAuDepart.ICI, p)
            assertTrue(DepartTrajet.peutPartir(p)); assertTrue(DepartTrajet.departAuto(p)); assertNull(DepartTrajet.phrase(p))
        }
    }

    @Test fun `le GPS part a moins de 300 m du depart, jamais tout seul`() {
        val pres = DepartTrajet.place(gare, aM(290.0)); val loin = DepartTrajet.place(gare, aM(310.0))
        assertEquals(PlaceAuDepart.PRES, pres); assertEquals(PlaceAuDepart.LOIN, loin)
        assertTrue(DepartTrajet.peutPartir(pres)); assertFalse(DepartTrajet.departAuto(pres))
        assertFalse(DepartTrajet.peutPartir(loin)); assertFalse(DepartTrajet.departAuto(loin)); assertFalse(DepartTrajet.capUtile(loin))
        assertEquals("Vous n'êtes pas à ce départ : le trajet se regarde, sans GPS.", DepartTrajet.phrase(loin))
        assertEquals("Vous êtes à moins de 300 m du départ.", DepartTrajet.phrase(pres))
    }

    @Test fun `position inconnue, un depart choisi se regarde seulement`() {
        val p = DepartTrajet.place(gare, null)
        assertEquals(PlaceAuDepart.INCONNUE, p); assertFalse(DepartTrajet.peutPartir(p))
    }

    @Test fun `inverser depuis sa position la fige en arrivee, les etapes dans l'autre sens`() {
        val a = lieu("A", aM(1000.0)); val b = lieu("B", aM(2000.0))
        val r = DepartTrajet.inverse(BoutsTrajet(null, lieu("Mairie", aM(3000.0), a, b)), gare)!!
        assertEquals("Mairie", r.depart!!.nom); assertTrue(r.depart!!.etapes.isEmpty())
        assertEquals(gare, r.arrivee.position); assertEquals(DepartTrajet.POSITION_FIGEE, r.arrivee.nom)
        assertEquals(listOf("B", "A"), r.arrivee.etapes.map { it.nom })
        // Et retour : les deux bouts reprennent leur place.
        val s = DepartTrajet.inverse(r, null)!!
        assertEquals("Mairie", s.arrivee.nom); assertEquals(listOf("A", "B"), s.arrivee.etapes.map { it.nom }); assertEquals(gare, s.depart!!.position)
    }

    @Test fun `sans position connue, on n'inverse pas « Votre position »`() =
        assertNull(DepartTrajet.inverse(BoutsTrajet(null, lieu("Mairie", gare)), null))

    @Test fun `le meme endroit aux deux bouts ne se calcule pas, sauf une boucle par une etape`() {
        assertTrue(DepartTrajet.memeEndroit(gare, lieu("Gare", aM(10.0))))
        assertFalse(DepartTrajet.memeEndroit(gare, lieu("Mairie", aM(50.0))))
        assertFalse(DepartTrajet.memeEndroit(gare, lieu("Gare", gare, lieu("A", aM(1000.0)))))
    }
}
