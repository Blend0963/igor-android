package work.igor.liaison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.liaison.DemandeLiaison
import work.igor.commun.liaison.ProfilLiaison
import work.igor.commun.liaison.ReponseProfil
import work.igor.commun.liaison.ResultatLiaison

/** Les réponses des profils rassemblées (puis le délai), et ce que Liaison écrit dans le journal d'Android. Adresses fictives. */
class CollecteTest {
    @Test fun `the result comes once every profile answered, only once`() {
        val c = Collecte(listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque))
        assertNull(c.reponse(ProfilLiaison.A2dp, ReponseProfil.Non))
        assertFalse(c.finie)
        assertEquals(ResultatLiaison.Ok, c.reponse(ProfilLiaison.Casque, ReponseProfil.Oui))
        assertTrue(c.finie)
        // Plus rien ensuite (le délai, une réponse en retard).
        assertNull(c.reponse(ProfilLiaison.Casque, ReponseProfil.Non))
        assertNull(c.delai())
    }

    @Test fun `the delay ends it - the profiles that did not answer are absent`() {
        val c = Collecte(listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque))
        assertNull(c.reponse(ProfilLiaison.A2dp, ReponseProfil.Bloque))
        assertEquals(ResultatLiaison.ConnexionRefusee, c.delai())
        val d = Collecte(listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque))
        assertEquals(ResultatLiaison.Erreur, d.delai())
    }

    @Test fun `a profile Android does not give answers absent at once`() {
        val c = Collecte(listOf(ProfilLiaison.A2dp, ProfilLiaison.Casque))
        assertNull(c.reponse(ProfilLiaison.A2dp, ReponseProfil.Absent))
        assertEquals(ResultatLiaison.Erreur, c.reponse(ProfilLiaison.Casque, ReponseProfil.Absent))
    }

    @Test fun `the log line names the order and the result, never the full address`() {
        assertEquals("ALLUME → ok", Journal.ligne(DemandeLiaison.Allume, ResultatLiaison.Ok))
        val l = Journal.ligne(DemandeLiaison.Connecte("00:11:22:33:44:55"), ResultatLiaison.NonAppaire)
        assertEquals("CONNECTE …:44:55 → non_appaire", l)
        assertFalse(l.contains("00:11:22"))
        assertEquals("refusé → inconnu", Journal.ligne(DemandeLiaison.Refus(ResultatLiaison.Inconnu), ResultatLiaison.Inconnu))
    }
}
