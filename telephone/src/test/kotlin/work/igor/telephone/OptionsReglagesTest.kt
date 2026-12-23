package work.igor.telephone

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Option
import work.igor.commun.TileSpec
import work.igor.commun.optionsFor

/**
 * Retour du 23 décembre 2026 : en réglant la couleur ou le blanc d'une lampe, « les fenêtres viennent et disparaissent ».
 * La page ouverte était reconnue par son OBJET `Option`, refait à chaque mise à jour d'état de la maison (et jamais égal
 * au précédent : il porte une fonction) ; la feuille rejouait donc son entrée à chaque mise à jour, de n'importe quel
 * appareil, et le geste en cours était coupé.
 */
class OptionsReglagesTest {
    private fun s(attrs: String) = EntityState("light.cuisine", "on", Json.parseToJsonElement(attrs) as JsonObject)
    private val spec = TileSpec("light.cuisine", "Cuisine", null)
    private val avant = s("""{"brightness":255,"color_mode":"color_temp","color_temp_kelvin":2700,"hs_color":[30,60],"supported_color_modes":["color_temp","hs"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")
    private val apres = s("""{"brightness":200,"color_mode":"color_temp","color_temp_kelvin":3100,"hs_color":[30,50],"supported_color_modes":["color_temp","hs"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")

    private fun page(e: EntityState, nom: String): Option = optionsFor(e, spec) { null }.first { it.label == nom }

    @Test fun `la cause - deux lectures du meme etat donnent deux options differentes`() {
        // (C'est pourquoi l'objet ne peut pas servir de clé à la page ouverte.)
        assertNotEquals(page(avant, "Blanc"), page(avant, "Blanc"))
        assertNotEquals(page(avant, "Couleur"), page(avant, "Couleur"))
    }

    @Test fun `une mise a jour d'etat ne change pas la page ouverte`() {
        for (nom in listOf("Blanc", "Couleur")) {
            assertEquals(clePage(page(avant, nom)), clePage(page(avant, nom)))
            assertEquals(clePage(page(avant, nom)), clePage(page(apres, nom)))
        }
        assertNotEquals(clePage(page(avant, "Blanc")), clePage(page(avant, "Couleur")))
        assertEquals(null, clePage(null))
        assertEquals("Sources affichées", clePage("Sources affichées"))
    }

    @Test fun `le reglage tenu sous le doigt ne saute pas quand l'etat de la lampe arrive`() {
        val r = Reglage(2700)
        r.prend(4200)
        assertTrue(r.enMain)
        // La maison répond pendant le geste (une valeur intermédiaire, ou celle d'avant) : le doigt garde la main.
        r.recoit(3100)
        assertEquals(4200, r.valeur)
        r.prend(4600)
        assertEquals(4600, r.lache())
        assertFalse(r.enMain)
        // Le doigt levé, la valeur choisie reste affichée...
        assertEquals(4600, r.valeur)
        // ... puis l'appareil fait foi de nouveau.
        r.recoit(4500)
        assertEquals(4500, r.valeur)
    }

    @Test fun `un toucher simple envoie sa valeur et rend la main`() {
        val r = Reglage(50f)
        r.prend(80f)
        assertEquals(80f, r.lache())
        r.recoit(79f)
        assertEquals(79f, r.valeur)
    }

    // Retour du 23 décembre (feuille « Blanc ») : le curseur, à 2700 K, était une encoche sombre dans l'arrondi de la piste.
    @Test fun `le curseur du blanc reste entier dans la piste, aux deux bouts, a toutes les largeurs`() {
        for (largeur in listOf(360f - 44f, 412f - 44f, 432f - 44f, 516f)) {
            for (part in listOf(0f, 0.25f, 0.5f, 1f)) {
                val x = PisteBlanc.gauche(part, largeur)
                assertTrue("$largeur $part : $x", x >= PisteBlanc.RETRAIT && x + PisteBlanc.CURSEUR <= largeur - PisteBlanc.RETRAIT + 0.001f)
            }
            // Le doigt et le curseur disent la même chose : toucher sous le curseur redonne sa valeur.
            for (part in listOf(0f, 0.3f, 1f)) {
                val centre = PisteBlanc.gauche(part, largeur) + PisteBlanc.CURSEUR / 2
                assertEquals(part, PisteBlanc.part(centre, largeur), 0.001f)
            }
            assertEquals(0f, PisteBlanc.part(-20f, largeur), 0f)
            assertEquals(1f, PisteBlanc.part(largeur + 20f, largeur), 0f)
        }
    }
}
