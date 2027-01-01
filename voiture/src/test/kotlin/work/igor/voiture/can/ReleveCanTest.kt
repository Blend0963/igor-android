package work.igor.voiture.can

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleveCanTest {
    private val r = ReleveCan("Android SDK 29", setOf("igor", "reglages"))
    private val bord = listOf("Trip1", "Instant fuel", "--L/100KM", "Mileage", "470KM")

    @Test fun `l'ordinateur de bord l'emporte sur les autres fenetres, dont seul le nom reste`() {
        r.voit("lanceur", "Accueil", listOf("Musique", "Radio"))
        r.voit("constructeur.can", "Trajet", bord)
        r.voit("lanceur", "Accueil", listOf("Musique", "Message prive"))
        val v = r.vu(EtapeCan.Fini)
        assertEquals("constructeur.can", v.fenetre!!.paquet); assertEquals(bord, v.fenetre!!.textes)
        assertEquals(VerdictCan.Lisible, v.verdict); assertTrue(r.concluant)
        assertEquals(listOf("lanceur"), v.autres); assertFalse("prive" in v.toString())
    }

    @Test fun `Igor et les Reglages ne comptent pas, la barre du systeme seulement si elle parle de la voiture`() {
        r.voit("igor", "", bord); r.voit("reglages", "", bord); r.voit("com.android.systemui", "", listOf("17:00"))
        assertEquals(VerdictCan.Aucune, r.vu(EtapeCan.Fini).verdict); assertNull(r.paquet)
        r.voit("com.android.systemui", "", bord)
        assertEquals(VerdictCan.Lisible, r.vu(EtapeCan.Fini).verdict)
    }

    @Test fun `une fenetre dessinee en image se dit, et une fenetre qui se ferme n'efface pas la lecture`() {
        r.voit("constructeur.can", "Trajet", emptyList())
        assertEquals(VerdictCan.SansTexte, r.vu(EtapeCan.Fini).verdict); assertFalse(r.concluant)
        r.voit("constructeur.can", "", listOf("Bonjour"))
        assertEquals(VerdictCan.AutreTexte, r.vu(EtapeCan.Fini).verdict)
        r.voit("constructeur.can", "", bord); r.voit("constructeur.can", "", emptyList()); r.voit("constructeur.can", "", listOf("OK"))
        assertEquals(bord, r.vu(EtapeCan.Fini).fenetre!!.textes)
        assertEquals("Trajet", r.vu(EtapeCan.Fini).fenetre!!.classe)
    }

    @Test fun `l'accueil ne cache pas une fenetre illisible, un compteur de vitesse ne conclut pas`() {
        val r = ReleveCan("x", setOf("igor"), accueils = setOf("lanceur"))
        r.voit("lanceur", "", listOf("Musique")); assertFalse(r.vue)
        r.voit("constructeur.can", "", emptyList()); r.voit("lanceur", "", listOf("Musique"))
        assertEquals("constructeur.can", r.paquet); assertTrue(r.vue)
        assertEquals(VerdictCan.SansTexte, r.vu(EtapeCan.Fini).verdict); assertNull(r.vu(EtapeCan.Fini).fenetre!!.acces)
        r.voit("navigation", "", listOf("87 km/h", "12 km"))
        assertFalse(r.concluant)
    }

    @Test fun `les valeurs qui changent se comptent, tout est borne`() {
        r.voit("c", "", bord); r.voit("c", "", bord); r.voit("c", "", bord.dropLast(1) + "469KM")
        assertEquals(1, r.vu(EtapeCan.Ecoute).fenetre!!.changements)
        r.voit("d", "", List(500) { "x".repeat(900) + " km" })
        repeat(30) { r.voit("p$it", "", listOf("a")); r.touche("T$it") }
        val v = r.vu(EtapeCan.Fini, List(50) { "s$it" })
        assertEquals("c", v.fenetre!!.paquet); assertEquals(5, v.autres.size); assertEquals(6, v.touches.size); assertEquals(6, v.fenetre!!.acces!!.size)
    }
}
