package work.igor.voiture.ecrans.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.EtatLiaison
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Engage
import work.igor.voiture.conduite.Sens
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.guidage.VueMilieu

/** Ce que les écrans de la conduite décident sans dessiner. */
class ReglesConduiteTest {
    @Test fun `la case du rapport`() {
        assertEquals("4" to "e", CarteVitesseRegles.rapport(Engage.Rapport(4, 32.0)))
        assertEquals("1" to "re", CarteVitesseRegles.rapport(Engage.Rapport(1, 8.0)))
        assertEquals("N" to "", CarteVitesseRegles.rapport(Engage.PointMort))
        // Croquis 172, planche C : 58 (52 à côté du panneau) ; trois chiffres : 46 (38 à côté du panneau).
        assertEquals(58, CarteVitesseRegles.tailleVitesse(99.0))
        assertEquals(46, CarteVitesseRegles.tailleVitesse(130.0))
        assertEquals(52, CarteVitesseRegles.tailleVitesse(99.0, panneau = true))
        assertEquals(38, CarteVitesseRegles.tailleVitesse(130.0, panneau = true))
        assertEquals("—" to "", CarteVitesseRegles.rapport(Engage.Inconnu))
    }

    @Test fun `la vitesse rouge au-dessus de la limite seulement`() {
        val v = CarteVitesseRegles.vue(Jeu.LECTURE, 90, Engage.PointMort, null, null, null)
        assertFalse(CarteVitesseRegles.depasse(v))
        assertTrue(CarteVitesseRegles.depasse(v.copy(vitesseKmh = 91.5)))
        assertFalse(CarteVitesseRegles.depasse(v.copy(limite = null)))
    }

    @Test fun `hors lecture ni rapport ni conseil ni conso`() {
        val v = CarteVitesseRegles.vue(Jeu.COUPEE, 90, Engage.Rapport(3, 23.0), Conseil(Sens.Monter, 4), ConsoInstant(5.0, UniteConso.L100), 6.0)
        assertEquals(EtatLiaison.Coupee, v.liaison)
        assertEquals(Engage.Inconnu, v.rapport)
        assertNull(v.conseil)
        assertNull(v.conso)
        assertNull(v.vitesseKmh)
        // La moyenne du trajet reste : elle ne dépend pas de la liaison.
        assertEquals(6.0, v.moyenne!!, 0.0)
    }

    @Test fun `couleur du conseil`() {
        assertEquals(Couleurs.ambre, CarteVitesseRegles.couleur(Conseil(Sens.Monter, 5)))
        assertEquals(Couleurs.rouge, CarteVitesseRegles.couleur(Conseil(Sens.Descendre, 2)))
        assertNull(CarteVitesseRegles.couleur(null))
    }

    @Test fun `la croisiere d'un trajet en cours`() {
        val c = VueMilieuRegles.croisiere(Jeu.EN_COURS, VueMilieu(), ConsoInstant(5.4, UniteConso.L100), 5.9, 1.8, Jeu.MAINTENANT, Jeu.ZONE)
        assertTrue(c.titre.startsWith("trajet en cours"))
        assertEquals("parti à 16:36 · 24 min", c.droite)
        assertEquals(Jeu.EN_COURS.fuelLitres * 1.8, c.eur!!, 1e-9)
        assertNull(VueMilieuRegles.croisiere(Jeu.EN_COURS, VueMilieu(), null, null, null, Jeu.MAINTENANT, Jeu.ZONE).eur)
    }

    @Test fun `mots du milieu`() {
        assertEquals("", VueMilieuRegles.accelerations(0))
        assertEquals("1 accélération forte", VueMilieuRegles.accelerations(1))
        assertEquals("3 accélérations fortes", VueMilieuRegles.accelerations(3))
        assertEquals("420" to "m", VueMilieuRegles.coupeDistance("420 m"))
        assertEquals("≈ 1,2" to "km", VueMilieuRegles.coupeDistance("≈ 1,2 km"))
    }
}
