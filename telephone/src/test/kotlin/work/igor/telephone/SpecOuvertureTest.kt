package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le clignement, la descente, l'onde et le fondu de l'ouverture de l'application (croquis 74, 3.4). */
class SpecOuvertureTest {
    @Test fun `l'icone cligne une fois, au depart`() {
        assertEquals(1f, SpecOuverture.clin(0), 0.001f)
        assertEquals("fermé au milieu du clin", 0f, SpecOuverture.clin(SpecOuverture.CLIN_DEBUT + SpecOuverture.CLIN_DUREE / 2), 0.02f)
        assertEquals(1f, SpecOuverture.clin(SpecOuverture.CLIN_DEBUT + SpecOuverture.CLIN_DUREE), 0.001f)
    }

    @Test fun `l'oeil descend dans la barre apres le clin`() {
        assertEquals(0f, SpecOuverture.descente(SpecOuverture.DESCENTE_DEBUT), 0.001f)
        assertTrue(SpecOuverture.descente(SpecOuverture.DESCENTE_DEBUT + 300) > 0f)
    }

    @Test fun `l'onde part de la barre et gagne tout l'ecran`() {
        assertEquals(0f, SpecOuverture.onde(SpecOuverture.ONDE_DEBUT), 0.001f)
        assertTrue(SpecOuverture.onde(SpecOuverture.ONDE_DEBUT + 300) > 0f)
        assertEquals(1f, SpecOuverture.onde(SpecOuverture.ONDE_DEBUT + SpecOuverture.ONDE_DUREE), 0.001f)
    }

    @Test fun `l'onde eveille le plus proche avant le plus loin`() {
        val ms = SpecOuverture.ONDE_DEBUT + 350
        assertTrue("le plus proche s'éveille avant le plus loin", SpecOuverture.eveil(ms, 0.1f) > SpecOuverture.eveil(ms, 0.9f))
    }

    @Test fun `l'ouverture a une duree, et le mode reduit pose un fondu`() {
        assertFalse(SpecOuverture.finie(SpecOuverture.DUREE - 1))
        assertTrue(SpecOuverture.finie(SpecOuverture.DUREE))
        assertEquals(0f, SpecOuverture.partReduite(0), 0.001f)
        assertEquals(1f, SpecOuverture.partReduite(SpecOuverture.REDUIT_DUREE), 0.001f)
    }
}

/** Le fondu de sortie de l'ouverture (écran de démarrage d'Android et habillage) : court, et aucun si moins d'animations. */
class FonduOuvertureTest {
    @Test fun `le fondu dure 300 ms, et rien si les animations sont supprimees`() {
        assertEquals(300L, SpecOuverture.dureeFondu(reduit = false))
        assertEquals(0L, SpecOuverture.dureeFondu(reduit = true))
    }

    @Test fun `l'habillage s'efface en douceur a la fin, sans durer plus longtemps`() {
        val debut = SpecOuverture.DUREE - SpecOuverture.FONDU_DUREE
        assertEquals(1f, SpecOuverture.opaciteSortie(0), 0.001f)
        assertEquals(1f, SpecOuverture.opaciteSortie(debut), 0.001f)
        val milieu = SpecOuverture.opaciteSortie(debut + SpecOuverture.FONDU_DUREE / 2)
        assertTrue("à mi-fondu, ni plein ni vide", milieu in 0.3f..0.7f)
        assertEquals(0f, SpecOuverture.opaciteSortie(SpecOuverture.DUREE), 0.001f)
        // L'onde a fini de dévoiler l'accueil avant le début du fondu : seul l'œil s'efface.
        assertTrue(SpecOuverture.ONDE_DEBUT + SpecOuverture.ONDE_DUREE <= debut)
    }
}
