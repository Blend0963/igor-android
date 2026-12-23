package work.igor.commun.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La suite du croquis 176 : la pastille entre des choix de largeurs différentes, la pièce enfoncée, la lueur du bouton plein. */
class MouvementSuiteTest {
    private val places = listOf(0f to 60f, 60f to 100f, 160f to 40f)

    @Test fun `la pastille est sur le choix quand le rang est entier`() {
        assertEquals(0f to 60f, Mouvement.pastilleEntre(0f, places))
        assertEquals(60f to 100f, Mouvement.pastilleEntre(1f, places))
        assertEquals(160f to 40f, Mouvement.pastilleEntre(2f, places))
    }

    @Test fun `entre deux choix elle glisse et change de largeur`() {
        val (x, l) = Mouvement.pastilleEntre(0.5f, places)!!
        assertEquals(30f, x, 0.001f); assertEquals(80f, l, 0.001f)
        val (x2, l2) = Mouvement.pastilleEntre(1.25f, places)!!
        assertEquals(85f, x2, 0.001f); assertEquals(85f, l2, 0.001f)
    }

    @Test fun `elle ne sort jamais de la piste`() {
        assertEquals(0f to 60f, Mouvement.pastilleEntre(-3f, places))
        assertEquals(160f to 40f, Mouvement.pastilleEntre(9f, places))
        assertNull(Mouvement.pastilleEntre(0f, emptyList()))
    }

    @Test fun `la piece est enfoncee de zero a un, jamais pendant le rebond`() {
        assertEquals(0f, Mouvement.partEnfoncee(1f), 0f)
        assertEquals(1f, Mouvement.partEnfoncee(Mouvement.ENFONCE), 0.0001f)
        assertEquals(0.5f, Mouvement.partEnfoncee(0.985f), 0.001f)
        assertEquals(0f, Mouvement.partEnfoncee(Mouvement.REBOND), 0f)
    }

    @Test fun `la lueur du bouton plein s'eteint presque sous le doigt et revient entiere`() {
        assertEquals(1f, Mouvement.lueurSousLeDoigt(0f), 0f)
        assertEquals(0.2f, Mouvement.lueurSousLeDoigt(1f), 0.0001f)
        assertTrue(Mouvement.lueurSousLeDoigt(0.5f) < 1f && Mouvement.lueurSousLeDoigt(0.5f) > 0.2f)
    }

    @Test fun `la bille s'allume en arrivant`() {
        assertFalse(Mouvement.billeArrivee(0f)); assertFalse(Mouvement.billeArrivee(0.5f)); assertTrue(Mouvement.billeArrivee(0.9f)); assertTrue(Mouvement.billeArrivee(1f))
    }

    @Test fun `une page plus profonde arrive par la droite, le retour par la gauche`() {
        assertEquals(1, Mouvement.sensPage(0, 1)); assertEquals(1, Mouvement.sensPage(1, 2))
        assertEquals(-1, Mouvement.sensPage(2, 1)); assertEquals(-1, Mouvement.sensPage(1, 0))
        assertEquals(0, Mouvement.sensPage(1, 1))
    }

    @Test fun `la page du dessus vient du bord droit pendant que l'autre recule et s'efface`() {
        assertEquals(360f, Mouvement.bordPage(1f, 360f), 0f); assertEquals(0f, Mouvement.reculPage(1f, 360f), 0f); assertEquals(1f, Mouvement.clartePageDessous(1f), 0f)
        assertEquals(180f, Mouvement.bordPage(0.5f, 360f), 0f); assertEquals(-39.6f, Mouvement.reculPage(0.5f, 360f), 0.01f)
        assertEquals(0f, Mouvement.bordPage(0f, 360f), 0f); assertEquals(-79.2f, Mouvement.reculPage(0f, 360f), 0.01f); assertEquals(0f, Mouvement.clartePageDessous(0f), 0f)
    }

    @Test fun `l'ecran recule un peu sous la feuille et revient entier`() {
        assertEquals(1f, Mouvement.echelleSousFeuille(0f), 0f)
        assertEquals(0.94f, Mouvement.echelleSousFeuille(1f), 0.0001f)
        assertEquals(0.94f, Mouvement.echelleSousFeuille(3f), 0.0001f)
    }

    @Test fun `la fenetre de l'autoradio part de 14 px sous sa place et s'y pose`() {
        assertEquals(14f, Mouvement.leveeFenetre(0f, 14f), 0f)
        assertEquals(7f, Mouvement.leveeFenetre(0.5f, 14f), 0.001f)
        assertEquals(0f, Mouvement.leveeFenetre(1f, 14f), 0f)
    }
}
