package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.CheminAgps
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.ResultatAgps

/** La logique de l'écran « Données satellites (AGPS) » : âge, état, phrases. Chemins et dates inventés. */
class AgpsReglesTest {
    private val maintenant = 1_796_500_000_000L
    private val h = 3_600_000L
    private val j = 24 * h
    private val sony = "/ephemeris/cpe/sony/lle-7day.bin"

    @Test fun aucunCheminDemande() {
        assertTrue(AgpsRegles.lignes(null, maintenant).isEmpty())
        assertTrue(AgpsRegles.lignes(AgpsEtat(), maintenant).isEmpty())
        assertEquals("La montre n'en a pas encore demandé.", AgpsRegles.AUCUN_CHEMIN)
    }

    @Test fun cheminSansFichier() {
        val l = AgpsRegles.lignes(AgpsEtat(listOf(CheminAgps(sony, demande = maintenant - h, resultat = ResultatAgps.ABSENT))), maintenant).single()
        assertEquals(sony, l.chemin)
        assertEquals(EtatAgps.Aucun, l.etat)
        assertNull(l.age)
        assertEquals("Aucun fichier en place.", l.phrase)
        assertEquals("demandé il y a 1 h", l.demande)
    }

    @Test fun fichierRecentAJour() {
        val l = AgpsRegles.lignes(AgpsEtat(listOf(CheminAgps(sony, taille = 61_440, recu = maintenant - h, date = maintenant - 2 * j))), maintenant).single()
        assertEquals(EtatAgps.AJour, l.etat)
        assertEquals("il y a 2 jours", l.age)
        assertEquals("60 Ko", l.taille)
    }

    @Test fun auDelaDeSeptJoursARemplacer() {
        val c = CheminAgps(sony, taille = 1_000, date = maintenant - 7 * j - 1)
        val l = AgpsRegles.lignes(AgpsEtat(listOf(c)), maintenant).single()
        assertEquals(EtatAgps.ARemplacer, l.etat)
        assertEquals("il y a 7 jours", l.age)
        assertEquals("À remplacer : il a plus de 7 jours.", l.phrase)
        // Juste 7 jours : encore bon.
        assertEquals(EtatAgps.AJour, AgpsRegles.etat(c.copy(date = maintenant - 7 * j), maintenant))
    }

    @Test fun sansDateLaReceptionCompte() {
        assertEquals(EtatAgps.ARemplacer, AgpsRegles.etat(CheminAgps(sony, taille = 1, recu = maintenant - 8 * j), maintenant))
        assertEquals(EtatAgps.AJour, AgpsRegles.etat(CheminAgps(sony, taille = 1), maintenant))
    }

    @Test fun ages() {
        assertEquals("il y a moins d'une heure", AgpsRegles.age(maintenant - 10 * 60_000, maintenant))
        assertEquals("il y a moins d'une heure", AgpsRegles.age(maintenant + h, maintenant)) // horloge décalée
        assertEquals("il y a 5 h", AgpsRegles.age(maintenant - 5 * h - 1, maintenant))
        assertEquals("il y a 1 jour", AgpsRegles.age(maintenant - 30 * h, maintenant))
        assertEquals("il y a 12 jours", AgpsRegles.age(maintenant - 12 * j, maintenant))
    }

    @Test fun refusDuDernierFichier() {
        val l = AgpsRegles.lignes(AgpsEtat(listOf(CheminAgps(sony, refus = ResultatAgps.TROP_VIEUX))), maintenant).single()
        assertEquals(EtatAgps.Refuse, l.etat)
        assertEquals("Fichier refusé : il a plus de 7 jours.", l.phrase)
        assertEquals("Fichier refusé : plus de 1 Mo.", AgpsRegles.refus(ResultatAgps.TROP_GROS))
        assertEquals("Fichier refusé : il est daté dans le futur. Vérifiez l'heure du téléphone.", AgpsRegles.refus(ResultatAgps.DATE_FUTURE))
        assertEquals("Fichier refusé : ce n'est pas le format attendu pour ce chemin.", AgpsRegles.refus(ResultatAgps.FORMAT))
        assertEquals("Fichier refusé.", AgpsRegles.refus("autre"))
    }

    @Test fun ceQueLaMontreARecu() {
        assertEquals("Envoyé à la montre il y a 2 h.", AgpsRegles.resultat(CheminAgps(sony, resultat = ResultatAgps.SERVI, servi = maintenant - 2 * h), maintenant))
        assertEquals("La montre l'a déjà.", AgpsRegles.resultat(CheminAgps(sony, resultat = ResultatAgps.INCHANGE), maintenant))
        assertEquals("Refusé à la montre : il avait plus de 7 jours.", AgpsRegles.resultat(CheminAgps(sony, resultat = ResultatAgps.TROP_VIEUX), maintenant))
        assertNull(AgpsRegles.resultat(CheminAgps(sony, resultat = ResultatAgps.ABSENT), maintenant))
        assertNull(AgpsRegles.resultat(CheminAgps(sony), maintenant))
    }

    @Test fun cheminsDouteuxEcartesEtTries() {
        val e = AgpsEtat(listOf(
            CheminAgps("/weather/x", demande = maintenant),
            CheminAgps("/rxnetworks/a.gz", demande = maintenant - 2 * h),
            CheminAgps(sony, demande = maintenant - h),
            CheminAgps(sony, demande = maintenant - 3 * h),
        ) + (1..10).map { CheminAgps("/ephemeris/x$it", demande = maintenant - 10 * h - it) })
        val l = AgpsRegles.lignes(e, maintenant)
        assertEquals(AgpsEtat.MAX, l.size)
        assertEquals(listOf(sony, "/rxnetworks/a.gz"), l.take(2).map { it.chemin })
    }

    @Test fun tailleAvantEnvoi() {
        assertNull(AgpsRegles.controleTaille(60_000))
        assertEquals("Ce fichier est vide.", AgpsRegles.controleTaille(0))
        assertEquals("Ce fichier dépasse 1 Mo : ce n'est pas un fichier de données satellites.", AgpsRegles.controleTaille(DonneesAgps.TAILLE_MAX + 1L))
    }
}
