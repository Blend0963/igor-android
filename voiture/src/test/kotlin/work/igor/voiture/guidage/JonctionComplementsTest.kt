package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.SensVoie
import work.igor.commun.guidage.VirageTrame

/** La vue de jonction lit les compléments du contrat (jonction.codeVoies, sortieNumero, numeros, vers, route), le virage à défaut. */
class JonctionComplementsTest {
    private val sortie = JonctionTrame(
        "sortie_droite", 600, cote = "d", voies = 3, ville = "Valombre",
        codeVoies = "s,s,s,r*r", sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire, Clairmont", route = listOf("A 99", "E 5"),
    )

    @Test fun `the exit sign is read from the junction itself`() {
        val v = JonctionModele.vue(sortie, 600.0, null)
        assertEquals("sortie 17 · Saint-Imaginaire", v.mot)
        assertEquals(
            listOf(
                PanneauJonction("", listOf("A 99", "E 5"), listOf("Valombre"), 0, false),
                PanneauJonction("17", listOf("N 999"), listOf("Saint-Imaginaire · Clairmont"), 1, true),
            ),
            v.panneaux,
        )
        assertEquals(listOf(false, false, false, true), v.voies.map { it.conseillee })
    }

    @Test fun `the junction wins over the turn, the turn fills what the junction lacks`() {
        val virage = VirageTrame("arrow-top-right", 600, "Prenez la sortie", direction = "Pontoise", numeros = listOf("D 14"), sortie = "12", voies = "s,r*r")
        assertEquals("sortie 17 · Saint-Imaginaire", JonctionModele.vue(sortie, 600.0, virage).mot)
        assertEquals(4, JonctionModele.vue(sortie, 600.0, virage).voies.size)
        val nue = JonctionModele.vue(JonctionTrame("sortie_droite", 600, cote = "d"), 600.0, virage)
        assertEquals("sortie 12 · Pontoise", nue.mot)
        assertEquals(listOf("D 14"), nue.panneaux[1].numeros)
        assertEquals(emptyList<String>(), nue.panneaux[0].numeros)
        assertEquals(2, nue.voies.size)
    }

    @Test fun `the phone's lane code and the original's read the same`() {
        // Ce que le téléphone écrit (laneEncode : TomTom STRAIGHT s, LEFT l, RIGHT r, SLIGHT a/b, SHARP c/d, U-TURN u)…
        val v = JonctionModele.voies("s,sb*b,r*r")
        assertEquals(listOf(false, true, true), v.map { it.conseillee })
        assertEquals(listOf(SensVoie.ToutDroit, SensVoie.LegerDroite), v[1].sens); assertEquals(SensVoie.LegerDroite, v[1].suivre)
        // … et l'exemple de l'original.
        assertEquals(listOf(false, true, true), JonctionModele.voies("l,s*s,sr*r").map { it.conseillee })
        assertEquals(listOf(SensVoie.Gauche, SensVoie.LegerGauche, SensVoie.FortGauche, SensVoie.ToutDroit, SensVoie.Droite, SensVoie.LegerDroite, SensVoie.FortDroite),
            JonctionModele.voies("l,a,c,s,r,b,d").map { it.sens.single() })
        // Toutes les lettres d'une voie sont lues (le demi-tour et la gauche de « lu »).
        assertEquals(VoieFleche(listOf(SensVoie.Gauche, SensVoie.DemiTour), SensVoie.DemiTour), JonctionModele.voies("lu*u,u,s")[0])
    }

    @Test fun `inside the junction the distance stays at its floor`() {
        assertEquals("10 m", JonctionModele.vue(sortie.copy(m = -150), -150.0, null).distance)
    }
}
