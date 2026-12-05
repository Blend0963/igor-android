package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les chiffres d'usine réglés sur l'autoradio, et ceux du carnet qui ne remplissent que les champs vides. Valeurs inventées. */
class ChiffresMoteurTest {
    private val igor = mapOf(ChampMoteur.Chevaux to 120, ChampMoteur.RegimePuissance to 4200, ChampMoteur.Couple to 280, ChampMoteur.RegimeCouple to 1800)

    @Test fun `un champ se lit dans ses bornes, sinon rien`() {
        assertEquals(150, ChampMoteur.Chevaux.lit(" 150 "))
        assertEquals(1, ChampMoteur.Chevaux.lit("1"))
        assertEquals(2000, ChampMoteur.Chevaux.lit("2000"))
        assertNull(ChampMoteur.Chevaux.lit("2001"))
        assertNull(ChampMoteur.Chevaux.lit("0"))
        assertNull(ChampMoteur.Chevaux.lit("12,5"))
        assertNull(ChampMoteur.Chevaux.lit(""))
        assertEquals(20000, ChampMoteur.RegimePuissance.lit("20 000"))
        assertNull(ChampMoteur.RegimePuissance.lit("99"))
        assertEquals(5000, ChampMoteur.Couple.lit("5000"))
        assertNull(ChampMoteur.Couple.lit("5001"))
        assertNull(ChampMoteur.RegimeCouple.lit("99999999999999"))
        assertEquals("entre 1 et ${Textes.entier(2000)}", ChampMoteur.Chevaux.bornes)
    }

    @Test fun `le carnet ne remplit que les champs vides`() {
        assertEquals(MoteurUsine(120, 4200, 280, 1800), ChiffresMoteur.fusion(emptyMap(), igor))
        val locaux = mapOf(ChampMoteur.Chevaux to 135, ChampMoteur.FinPlateau to 3000)
        assertEquals(MoteurUsine(135, 4200, 280, 1800, finPlateau = 3000), ChiffresMoteur.fusion(locaux, igor))
        // Sans le carnet, les quatre réglés ici suffisent
        val quatre = igor.mapValues { it.value + 10 }
        assertEquals(MoteurUsine(130, 4210, 290, 1810), ChiffresMoteur.fusion(quatre, emptyMap()))
        // Un des quatre manque partout : rien n'est estimé
        assertNull(ChiffresMoteur.fusion(mapOf(ChampMoteur.Chevaux to 135), igor - ChampMoteur.Couple))
        // Un chiffre hors bornes n'est pas pris
        assertNull(ChiffresMoteur.fusion(emptyMap(), igor + (ChampMoteur.Couple to 9_999)))
    }

    @Test fun `le couple tient son plateau jusqu'au regime regle puis descend vers la puissance maximale`() {
        val m = MoteurUsine(120, 4200, 280, 1800)
        // Plateau de 1 800 à 2 750 tr/min (par défaut)
        assertEquals(280.0, Regles.coupleUsine(m, 1800.0), 0.001)
        assertEquals(280.0, Regles.coupleUsine(m, 2500.0), 0.001)
        assertEquals(280.0, Regles.coupleUsine(m, 2750.0), 0.001)
        // Puis la baisse vers le couple de la puissance maximale (120 ch à 4 200 tr/min)
        assertEquals(120.0, Regles.coupleUsine(m, 4200.0) * 4200 / 7023, 0.001)
        val milieu = (280.0 + 120 * 7023.0 / 4200) / 2
        assertEquals(milieu, Regles.coupleUsine(m, 3475.0), 0.001)
        // Un plateau réglé ici
        val court = m.copy(finPlateau = 2000)
        assertEquals(280.0, Regles.coupleUsine(court, 2000.0), 0.001)
        assertEquals(true, Regles.coupleUsine(court, 2500.0) < 280.0)
        // Un plateau hors de l'intervalle utile est ramené entre le couple et la puissance maximale
        assertEquals(120.0, Regles.coupleUsine(m.copy(finPlateau = 9000), 4200.0) * 4200 / 7023, 0.001)
        assertEquals(280.0, Regles.coupleUsine(m.copy(finPlateau = 500), 1800.0), 0.001)
        // Des chiffres incohérents (couple maximal après la puissance maximale) ne font pas planter
        Regles.coupleUsine(MoteurUsine(120, 1500, 280, 3000), 2000.0)
    }
}
