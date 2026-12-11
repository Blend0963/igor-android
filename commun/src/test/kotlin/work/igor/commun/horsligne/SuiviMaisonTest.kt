package work.igor.commun.horsligne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.ZoneId
import java.time.ZonedDateTime

class SuiviMaisonTest {
    @Test fun `la cause d'une panne, site injoignable, Home Assistant muet, ou rien a dire`() {
        assertEquals(EtatMaison.SITE_INJOIGNABLE, CauseMaison.de(IOException("refusé")))
        assertEquals(EtatMaison.SITE_INJOIGNABLE, CauseMaison.de(SocketTimeoutException()))
        assertEquals(EtatMaison.SITE_INJOIGNABLE, CauseMaison.de(SiteException(503, "Le site vient de redémarrer")))
        assertEquals(EtatMaison.HA_MUETTE, CauseMaison.de(SiteException(502, "Home Assistant ne répond pas.")))
        // Un refus, un appairage perdu, une limite, une réponse illisible : la maison est joignable.
        for (s in listOf(401, 403, 404, 429, 200, 0)) assertNull("statut $s", CauseMaison.de(SiteException(s, "x")))
        assertNull(CauseMaison.de(IllegalStateException()))
    }

    @Test fun `un seul etat, le bandeau une fois, efface au retour`() {
        val s = SuiviMaison()
        assertEquals(EtatMaison.DIRECT, s.etat.value)
        assertFalse(s.bandeau.value)
        s.echec(IOException())
        assertEquals(EtatMaison.SITE_INJOIGNABLE, s.etat.value)
        assertTrue(s.bandeau.value)
        // Masqué d'un toucher : la même panne qui se répète ne le remontre pas.
        s.masque()
        s.echec(IOException())
        assertFalse(s.bandeau.value)
        // Une autre cause (Home Assistant cette fois) : il revient, une fois.
        s.echec(SiteException(502, "x"))
        assertEquals(EtatMaison.HA_MUETTE, s.etat.value)
        assertTrue(s.bandeau.value)
        assertEquals(0, s.retours)
        s.reussi()
        assertEquals(EtatMaison.DIRECT, s.etat.value)
        assertFalse(s.bandeau.value)
        assertEquals(1, s.retours)
        // Déjà en direct : pas de nouveau retour.
        s.reussi()
        assertEquals(1, s.retours)
    }

    @Test fun `une erreur sans rapport ne change pas l'etat`() {
        val s = SuiviMaison()
        s.echec(SiteException(403, "x"))
        assertEquals(EtatMaison.DIRECT, s.etat.value)
        s.echec(IOException())
        s.echec(SiteException(429, "x"))
        assertEquals(EtatMaison.SITE_INJOIGNABLE, s.etat.value)
    }

    @Test fun `le retour previent qui l'ecoute`() {
        var n = 0
        val s = SuiviMaison(auRetour = { n++ })
        s.reussi()
        assertEquals(0, n)
        s.echec(IOException()); s.reussi()
        assertEquals(1, n)
    }

    @Test fun `le texte du bandeau distingue les deux pannes et donne l'heure du releve`() {
        val zone = ZoneId.of("Europe/Paris")
        val releve = ZonedDateTime.of(2026, 12, 11, 14, 32, 0, 0, zone).toInstant().toEpochMilli()
        assertNull(SuiviMaison.texte(EtatMaison.DIRECT, releve, zone, releve))
        assertEquals("Le site d'Igor ne répond pas · dernier relevé à 14 h 32", SuiviMaison.texte(EtatMaison.SITE_INJOIGNABLE, releve, zone, releve + 60_000))
        assertEquals("Home Assistant ne répond pas · dernier relevé à 14 h 32", SuiviMaison.texte(EtatMaison.HA_MUETTE, releve, zone, releve))
        // Un relevé d'un autre jour : sa date aussi.
        assertEquals("Le site d'Igor ne répond pas · dernier relevé le 10 déc. à 14 h 32", SuiviMaison.texte(EtatMaison.SITE_INJOIGNABLE, releve - 86_400_000, zone, releve))
        assertEquals("Le site d'Igor ne répond pas", SuiviMaison.texte(EtatMaison.SITE_INJOIGNABLE, null, zone, releve))
    }

    @Test fun `le recul s'allonge puis plafonne, et repart du debut au succes`() {
        val r = ReculMaison()
        assertEquals(listOf(5_000L, 15_000L, 30_000L, 60_000L, 120_000L, 300_000L, 300_000L), List(7) { r.prochain() })
        r.remet()
        assertEquals(5_000L, r.prochain())
    }

    @Test fun `un essai tout de suite au plus toutes les 5 s`() {
        val r = ReculMaison()
        assertTrue(r.essaiImmediat(1_000))
        assertFalse(r.essaiImmediat(3_000))
        assertFalse(r.essaiImmediat(5_999))
        assertTrue(r.essaiImmediat(6_000))
    }
}
