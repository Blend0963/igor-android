package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le widget qui plante dit pourquoi (retour du 20 décembre : « Impossible d'afficher le contenu »). */
class ErreurWidgetTest {
    @Test fun `le texte nomme l erreur et son message`() {
        val t = ErreurWidget.texte("Igor", IllegalArgumentException("RemoteViews exceeds maximum bitmap memory usage"))
        assertEquals("Igor ne peut pas s'afficher : IllegalArgumentException, RemoteViews exceeds maximum bitmap memory usage", t)
    }

    @Test fun `sans message le nom de l erreur suffit`() {
        assertEquals("Agenda ne peut pas s'afficher : NullPointerException", ErreurWidget.texte("Agenda", NullPointerException()))
    }

    @Test fun `un long message est coupe et les retours a la ligne retires`() {
        val t = ErreurWidget.texte("Igor", IllegalStateException("a\nb" + "x".repeat(500)))
        assertTrue(t.length <= ErreurWidget.LONGUEUR_MAX)
        assertTrue(!t.contains('\n'))
    }
}
