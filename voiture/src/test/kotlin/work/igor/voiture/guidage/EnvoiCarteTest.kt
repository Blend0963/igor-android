package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.guidage.GesteTrajet

class EnvoiCarteTest {
    @Test fun `said once when the phone's guidance arrives, again when the setting changes, never while it is silent`() {
        val e = EnvoiCarte()
        assertNull(e.pas(noire = true, telephone = false, maintenant = 0))
        assertEquals(GesteTrajet.Carte(true), e.pas(noire = true, telephone = true, maintenant = 1_000))
        assertNull(e.pas(noire = true, telephone = true, maintenant = 2_000))
        assertEquals(GesteTrajet.Carte(false), e.pas(noire = false, telephone = true, maintenant = 3_000))
        assertNull(e.pas(noire = false, telephone = true, maintenant = 4_000))
        // Le téléphone se tait (nouveau trajet, application relancée) : redit à son retour.
        assertNull(e.pas(noire = false, telephone = false, maintenant = 5_000))
        assertEquals(GesteTrajet.Carte(false), e.pas(noire = false, telephone = true, maintenant = 6_000))
    }

    @Test fun `a refused or lost gesture is tried again a minute later`() {
        val e = EnvoiCarte()
        assertEquals(GesteTrajet.Carte(true), e.pas(noire = true, telephone = true, maintenant = 0))
        e.echec(1_000)
        assertNull(e.pas(noire = true, telephone = true, maintenant = 30_000))
        assertEquals(GesteTrajet.Carte(true), e.pas(noire = true, telephone = true, maintenant = 61_000))
    }
}
