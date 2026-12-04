package work.igor.voiture.gps

import org.junit.Assert.assertEquals
import org.junit.Test

/** Ce que l'écran « GPS » dit du récepteur USB : les phrases d'obd2mqtt. */
class EtatGpsUsbTest {
    @Test fun `searching says what the receiver sees`() {
        assertEquals("GPS USB : recherche du signal", EtatGpsUsb.Recherche(null, null, 0).texte)
        assertEquals("GPS USB : recherche du signal · 1 satellite en vue", EtatGpsUsb.Recherche(1, null, 0).texte)
        assertEquals("GPS USB : recherche du signal · 7 satellites en vue (1 utilisé)", EtatGpsUsb.Recherche(7, 1, 0).texte)
        assertEquals("GPS USB : recherche du signal · 7 satellites en vue (3 utilisés) · depuis 2 min", EtatGpsUsb.Recherche(7, 3, 2).texte)
        assertEquals(
            "GPS USB : recherche du signal · aucun satellite en vue (le récepteur voit-il le ciel ?) · depuis 1 min",
            EtatGpsUsb.Recherche(0, 0, 1).texte,
        )
        assertEquals("GPS USB : recherche du signal · 0 satellite en vue (0 utilisé)", EtatGpsUsb.Recherche(0, 0, 0).texte)
    }

    @Test fun `a position says its satellites and its precision, and whether Android took it`() {
        assertEquals("GPS USB : 9 satellites · ±4 m", EtatGpsUsb.Position(9, 4, null).texte)
        assertEquals("GPS USB : ? satellites · ±10 m", EtatGpsUsb.Position(null, 10, null).texte)
        assertEquals(
            "GPS USB : position reçue, mais Igor n'est pas l'application de position fictive",
            EtatGpsUsb.Position(9, 4, RefusFictif.PasChoisie).texte,
        )
        assertEquals("GPS USB : position reçue, mais pas transmise à Android", EtatGpsUsb.Position(9, 4, RefusFictif.Refusee("x")).texte)
    }

    @Test fun `the other states have their sentence`() {
        assertEquals("GPS USB arrêté", EtatGpsUsb.Arret.texte)
        assertEquals("Aucun récepteur GPS USB branché", EtatGpsUsb.AucunRecepteur.texte)
        assertEquals("GPS USB : essai à 9600 bauds…", EtatGpsUsb.EssaiDebit(9600).texte)
        assertEquals("Accès au récepteur GPS refusé : rebranchez-le pour autoriser", EtatGpsUsb.AccesRefuse.texte)
    }
}
