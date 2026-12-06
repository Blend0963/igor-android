package work.igor.voiture.ecrans.degrade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.guidage.RadarTrame
import work.igor.voiture.trajet.QuestionReprise

class TextesDegradeTest {
    @Test fun `la distance se coupe en chiffre et unite`() {
        assertEquals("800" to "m", TextesDegrade.decoupe("800 m"))
        assertEquals("1,2" to "km", TextesDegrade.decoupe("1,2 km"))
        assertEquals("" to "", TextesDegrade.decoupe(""))
    }

    @Test fun `le radar dit sa sorte et sa distance`() {
        assertEquals("Radar fixe · 400 m", TextesDegrade.radar(RadarTrame(400, "Radar fixe")))
        assertEquals("Radar · 1,2 km", TextesDegrade.radar(RadarTrame(1200, " ")))
    }

    @Test fun `hors ligne dit depuis quand quand on le sait`() {
        assertEquals("Igor ne répond pas depuis 3 min. Ici, seulement le véhicule.", TextesDegrade.horsLigne(3 * 60_000L + 5_000))
        assertEquals("Igor ne répond pas. Ici, seulement le véhicule.", TextesDegrade.horsLigne(null))
        assertEquals("Igor ne répond pas. Ici, seulement le véhicule.", TextesDegrade.horsLigne(30_000))
        assertEquals("nouvel essai dans 20 s", TextesDegrade.essai(19_200))
        assertEquals("", TextesDegrade.essai(null))
    }

    @Test fun `la question dit l'arret et ce qui a ete roule`() {
        assertEquals("arrêt de 12 min · 40,2 km avant", TextesDegrade.question(QuestionReprise(12, 40.24)))
        assertEquals("arrêt de 1 h 05 · 3 km avant", TextesDegrade.question(QuestionReprise(65, 3.0)))
    }

    @Test fun `chaque pictogramme de la liste fermee a sa fleche`() {
        // La flèche du mode dégradé est celle de la famille d'Igor (commun/guidage/Fleches.kt) : chaque nom en a une.
        for (p in work.igor.commun.guidage.TrameGuidageWire.PICTOS) assertTrue(p, work.igor.commun.guidage.Fleches.dessin(p).formes.isNotEmpty())
        assertEquals(work.igor.commun.guidage.Fleches.dessin("tout-droit"), work.igor.commun.guidage.Fleches.dessin("inconnu"))
        assertFalse(work.igor.commun.guidage.Fleches.dessin("tourner-droite") == work.igor.commun.guidage.Fleches.dessin("tout-droit"))
    }
}
