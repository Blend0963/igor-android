package work.igor.voiture.ecrans.demarrage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les durées, l'allumage des crans, la montée de la lumière et la coupure de l'animation de démarrage (croquis 74, 1.4). */
class SpecDemarrageTest {

    @Test fun `la barre part de zero, monte au plus haut vers une seconde, puis retombe`() {
        assertEquals(0f, SpecDemarrage.niveauBarre(0), 0.001f)
        assertEquals(0f, SpecDemarrage.niveauBarre(SpecDemarrage.BARRE_DEBUT), 0.001f)
        assertEquals(1f, SpecDemarrage.niveauBarre(SpecDemarrage.BARRE_HAUT), 0.001f)
        assertEquals(1f, SpecDemarrage.niveauBarre(SpecDemarrage.BARRE_TENUE), 0.001f)
        assertEquals(0f, SpecDemarrage.niveauBarre(SpecDemarrage.BARRE_FIN), 0.001f)
        // Elle monte vraiment entre le début et le plus haut.
        assertTrue(SpecDemarrage.niveauBarre(600) > 0f)
        assertTrue(SpecDemarrage.niveauBarre(600) < 1f)
    }

    @Test fun `les crans s'allument de gauche a droite quand la barre les depasse`() {
        val n = 8
        // Au tout début, aucun cran allumé.
        for (i in 0 until n) assertEquals("cran $i à 0 ms", 0f, SpecDemarrage.cranAllume(i, n, SpecDemarrage.BARRE_DEBUT), 0.01f)
        // À mi-course, le premier cran est plus allumé que le dernier (la barre monte de gauche à droite).
        val mi = 650L
        assertTrue(SpecDemarrage.cranAllume(0, n, mi) > SpecDemarrage.cranAllume(n - 1, n, mi))
        // Au plus haut, tous les crans sont allumés.
        for (i in 0 until n) assertTrue("cran $i au plus haut", SpecDemarrage.cranAllume(i, n, SpecDemarrage.BARRE_HAUT) > 0.5f)
    }

    @Test fun `les deux derniers crans sont rouges, pas les autres`() {
        val n = 8
        for (i in 0 until n - 2) assertFalse("cran $i", SpecDemarrage.cranRouge(i, n))
        assertTrue(SpecDemarrage.cranRouge(n - 2, n))
        assertTrue(SpecDemarrage.cranRouge(n - 1, n))
    }

    @Test fun `apres le plus haut, les crans restent allumes calmement`() {
        val n = 8
        // Bien après la tenue, chaque cran est posé à un allumage calme (le « reste »).
        for (i in 0 until n) assertTrue("cran $i posé", SpecDemarrage.cranAllume(i, n, SpecDemarrage.BARRE_TENUE + 400) >= 0.8f)
    }

    @Test fun `la lumiere monte apres la barre, de rien a tout`() {
        assertEquals(0f, SpecDemarrage.frontLumiere(0), 0.001f)
        assertEquals(0f, SpecDemarrage.frontLumiere(SpecDemarrage.LUMIERE_DEBUT), 0.001f)
        assertTrue(SpecDemarrage.frontLumiere(SpecDemarrage.LUMIERE_DEBUT + 300) > 0f)
        assertEquals(1f, SpecDemarrage.frontLumiere(SpecDemarrage.LUMIERE_DEBUT + SpecDemarrage.LUMIERE_DUREE), 0.001f)
    }

    @Test fun `la pupille se dilate avec le regime, puis s'eteint quand l'oeil part`() {
        assertTrue(SpecDemarrage.dilatationPupille(SpecDemarrage.BARRE_HAUT) > 0f)
        assertEquals("nulle une fois l'œil parti", 0f, SpecDemarrage.dilatationPupille(SpecDemarrage.OEIL_PART + 50), 0.001f)
    }

    @Test fun `l'oeil ne part qu'apres le plus haut, puis se pose`() {
        assertEquals(0f, SpecDemarrage.volOeil(SpecDemarrage.OEIL_PART - 1), 0.001f)
        assertTrue(SpecDemarrage.volOeil(SpecDemarrage.OEIL_PART + 200) > 0f)
        assertFalse(SpecDemarrage.oeilPose(SpecDemarrage.OEIL_PART + 100))
        assertTrue(SpecDemarrage.oeilPose(SpecDemarrage.DUREE))
    }

    @Test fun `l'animation dure 2,2 s`() {
        assertEquals(2200L, SpecDemarrage.DUREE)
        assertFalse(SpecDemarrage.finie(SpecDemarrage.DUREE - 1))
        assertTrue(SpecDemarrage.finie(SpecDemarrage.DUREE))
    }

    @Test fun `la Route prete a 1 s coupe net, par un fondu de 250 ms`() {
        val prete = 1000L
        // Avant la coupure, l'habillage est entier.
        assertEquals(1f, SpecDemarrage.opacite(900, prete), 0.001f)
        // Juste après, il s'efface sur 250 ms.
        assertEquals(1f, SpecDemarrage.opacite(prete, prete), 0.001f)
        assertEquals(0.5f, SpecDemarrage.opacite(prete + SpecDemarrage.FONDU / 2, prete), 0.02f)
        assertEquals(0f, SpecDemarrage.opacite(prete + SpecDemarrage.FONDU, prete), 0.001f)
    }

    @Test fun `sans coupure, l'habillage s'efface a la fin, en 250 ms`() {
        assertEquals(1f, SpecDemarrage.opacite(SpecDemarrage.DUREE - 1, null), 0.01f)
        assertEquals(0f, SpecDemarrage.opacite(SpecDemarrage.DUREE + SpecDemarrage.FONDU, null), 0.001f)
    }

    @Test fun `mouvements reduits - l'etat final se pose, sans balayage`() {
        assertEquals(0f, SpecDemarrage.partReduite(0), 0.001f)
        assertEquals(1f, SpecDemarrage.partReduite(SpecDemarrage.REDUIT_DUREE), 0.001f)
    }
}
