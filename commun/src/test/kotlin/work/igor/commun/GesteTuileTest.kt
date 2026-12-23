package work.igor.commun

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** Vibrations « Expressif » : une intention, une sensation. */
class GesteTuileTest {
    private fun geste(id: String, etat: String, classe: String? = null, tuile: TileSpec = TileSpec(id, null, null)) = GesteTuile.de(tuile,
        EntityState(id, etat, JsonObject(if (classe == null) emptyMap() else mapOf("device_class" to JsonPrimitive(classe)))))

    @Test fun `une lampe, une prise, un ventilateur s'allume ou s'eteint`() {
        for (d in listOf("light.a", "switch.a", "fan.a")) {
            assertEquals(GesteTuile.ALLUME, geste(d, "off")); assertEquals(GesteTuile.ETEINT, geste(d, "on"))
        }
        assertEquals(GesteTuile.ETEINT, geste("light.a", "on", tuile = TileSpec("light.a", null, null, service = "light.turn_off")))
    }

    @Test fun `une scene et un portail attendent la reponse de la maison`() {
        assertEquals(GesteTuile.ATTEND, geste("scene.soir", "unknown1"))
        assertEquals(GesteTuile.ATTEND, geste("cover.portail", "closed", "gate"))
        assertEquals(GesteTuile.ATTEND, geste("cover.garage", "open", "garage"))
    }

    @Test fun `un volet, un lecteur, un reglage font le coup d'un bouton`() {
        assertEquals(GesteTuile.APPUI, geste("cover.salon", "closed", "shutter"))
        assertEquals(GesteTuile.APPUI, geste("media_player.salon", "playing"))
        assertEquals(GesteTuile.APPUI, geste("climate.salon", "heat"))
    }

    @Test fun `la serrure et l'alarme ouvrent leur feuille, jamais plus`() {
        assertEquals(GesteTuile.APPUI, geste("lock.porte", "locked")); assertEquals(GesteTuile.APPUI, geste("alarm_control_panel.a", "disarmed"))
    }

    @Test fun `un appareil injoignable refuse`() {
        assertEquals(GesteTuile.REFUS, geste("light.a", "unavailable")); assertEquals(GesteTuile.REFUS, GesteTuile.de(TileSpec("light.a", null, null), null))
    }
}
