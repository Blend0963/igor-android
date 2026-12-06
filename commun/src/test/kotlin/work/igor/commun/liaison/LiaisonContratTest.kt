package work.igor.commun.liaison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le contrat d'Igor Liaison : les ordres lus, l'adresse validée, le bilan de chaque ordre. Adresses d'essai fictives. */
class LiaisonContratTest {
    @Test fun `an address is six pairs of hex digits, given back in capitals`() {
        assertEquals("00:11:22:33:44:55", LiaisonContrat.adresse("00:11:22:33:44:55"))
        assertEquals("AA:BB:CC:DD:EE:FF", LiaisonContrat.adresse("aa:bb:cc:dd:ee:ff"))
        for (faux in listOf(null, "", "00:11:22:33:44", "00:11:22:33:44:55:66", "00-11-22-33-44-55", "0011.2233.4455",
            "GG:11:22:33:44:55", "00:11:22:33:44:5", "00:11:22:33:44:555", "00:11:22:33:44:55\n", "00:11:22:33:44:55;x", " 00:11:22:33:44:55"))
            assertNull(faux, LiaisonContrat.adresse(faux))
    }

    @Test fun `the logs never carry the full address`() {
        assertEquals("…:44:55", LiaisonContrat.masque("00:11:22:33:44:55"))
    }

    @Test fun `orders are read from a closed list, CONNECTE needs a valid address`() {
        assertEquals(DemandeLiaison.Allume, LiaisonContrat.lis("ALLUME", null))
        assertEquals(DemandeLiaison.Allume, LiaisonContrat.lis("ALLUME", "n'importe quoi"))
        assertEquals(DemandeLiaison.Connecte("00:11:22:33:44:55"), LiaisonContrat.lis("CONNECTE", "00:11:22:33:44:55"))
        assertEquals(DemandeLiaison.Connecte("AA:BB:CC:DD:EE:FF"), LiaisonContrat.lis("CONNECTE", "aa:bb:cc:dd:ee:ff"))
        assertEquals(DemandeLiaison.Refus(ResultatLiaison.Inconnu), LiaisonContrat.lis("CONNECTE", "pas une adresse"))
        assertEquals(DemandeLiaison.Refus(ResultatLiaison.Inconnu), LiaisonContrat.lis("CONNECTE", null))
        for (o in listOf(null, "", "allume", "ETEINS", "APPAIRE")) assertEquals(o, DemandeLiaison.Refus(ResultatLiaison.Inconnu), LiaisonContrat.lis(o, "00:11:22:33:44:55"))
    }

    @Test fun `results travel as words of a closed list`() {
        assertEquals(listOf("ok", "bluetooth_refuse", "inconnu", "non_appaire", "connexion_refusee", "erreur"), ResultatLiaison.entries.map { it.mot })
        for (r in ResultatLiaison.entries) assertEquals(r, ResultatLiaison.de(r.mot))
        assertNull(ResultatLiaison.de("OK"))
        assertNull(ResultatLiaison.de(null))
    }

    @Test fun `ALLUME - already on or accepted is ok, refused or forbidden is bluetooth_refuse`() {
        assertEquals(ResultatLiaison.Ok, LiaisonContrat.bilanAllumage(dejaAllume = true, accepte = null))
        assertEquals(ResultatLiaison.Ok, LiaisonContrat.bilanAllumage(dejaAllume = false, accepte = true))
        assertEquals(ResultatLiaison.BluetoothRefuse, LiaisonContrat.bilanAllumage(dejaAllume = false, accepte = false))
        // enable() a levé une SecurityException.
        assertEquals(ResultatLiaison.BluetoothRefuse, LiaisonContrat.bilanAllumage(dejaAllume = false, accepte = null))
    }

    @Test fun `CONNECTE tries the music profile then the call profile`() {
        assertEquals(listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque), LiaisonContrat.profils)
        // Les numéros d'Android (BluetoothProfile.A2DP, HEADSET).
        assertEquals(2, ProfilLiaison.A2dp.android)
        assertEquals(1, ProfilLiaison.Casque.android)
    }

    @Test fun `CONNECTE - one profile accepted is ok, refused or blocked is connexion_refusee, nothing usable is erreur`() {
        fun b(a: ReponseProfil, c: ReponseProfil) = LiaisonContrat.bilanConnexion(mapOf(ProfilLiaison.A2dp to a, ProfilLiaison.Casque to c))
        assertEquals(ResultatLiaison.Ok, b(ReponseProfil.Oui, ReponseProfil.Non))
        assertEquals(ResultatLiaison.Ok, b(ReponseProfil.Bloque, ReponseProfil.Oui))
        assertEquals(ResultatLiaison.Ok, b(ReponseProfil.Absent, ReponseProfil.Oui))
        assertEquals(ResultatLiaison.ConnexionRefusee, b(ReponseProfil.Non, ReponseProfil.Non))
        // La méthode cachée refusée par Android (liste des API cachées, permission) : la connexion est refusée.
        assertEquals(ResultatLiaison.ConnexionRefusee, b(ReponseProfil.Bloque, ReponseProfil.Bloque))
        assertEquals(ResultatLiaison.ConnexionRefusee, b(ReponseProfil.Bloque, ReponseProfil.Absent))
        assertEquals(ResultatLiaison.Erreur, b(ReponseProfil.Absent, ReponseProfil.Erreur))
        assertEquals(ResultatLiaison.Erreur, LiaisonContrat.bilanConnexion(emptyMap()))
    }

    @Test fun `the last order is summed up for the capabilities screen`() {
        assertEquals("Se connecter à la voiture : accepté", LiaisonContrat.resume(OrdreLiaison.Connecte, ResultatLiaison.Ok))
        assertEquals("Allumer le Bluetooth : pas de réponse de Liaison", LiaisonContrat.resume(OrdreLiaison.Allume, null))
    }

    @Test fun `each result has a sentence for the capabilities screen`() {
        assertEquals("accepté", ResultatLiaison.Ok.phrase)
        for (r in ResultatLiaison.entries) assert(r.phrase.isNotBlank())
    }
}
