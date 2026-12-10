package work.igor.commun.montre

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Board
import work.igor.commun.Card
import work.igor.commun.EntityState
import work.igor.commun.TileSize
import work.igor.commun.TileSpec
import work.igor.commun.View

/** La maison au poignet : seulement ce que les tuiles du téléphone font déjà ; jamais l'alarme, jamais une serrure. */
class MaisonPoignetTest {
    private fun e(id: String, state: String, nom: String? = null, classe: String? = null) =
        EntityState(id, state, JsonObject(buildMap {
            nom?.let { put("friendly_name", JsonPrimitive(it)) }
            classe?.let { put("device_class", JsonPrimitive(it)) }
        }))

    private val tuiles = listOf(
        TileSpec("light.salon", "Salon", null),
        TileSpec("cover.volet", "Volet", null),
        TileSpec("lock.porte", "Porte", null),
        TileSpec("alarm_control_panel.maison", "Alarme", null),
        TileSpec("switch.prise", "Prise", null, service = "lock.unlock"),
        TileSpec("sensor.temperature", "Température", null),
        TileSpec("light.cuisine", "Cuisine", null, tap = "more-info"),
        TileSpec(null, "Réveil", null, alarm = true),
        TileSpec("scene.soir", "Soirée", null),
        TileSpec("input_button.sonnette", "Sonnette", null),
    )
    private val board = Board("Téléphone", listOf(View("maison", "Maison", null, listOf(listOf(
        Card.Tiles(tuiles.take(5), TileSize.Big, 2, true),
        Card.Grid(2, listOf(Card.Tiles(tuiles.drop(5) + TileSpec("light.salon", "Salon encore", null), TileSize.Small, 1, true))),
    )))), emptyMap())

    private val etats = listOf(
        e("light.salon", "on"), e("cover.volet", "closed", classe = "shutter"), e("lock.porte", "locked"), e("alarm_control_panel.maison", "disarmed"),
        e("switch.prise", "off"), e("sensor.temperature", "19"), e("light.cuisine", "off"), e("scene.soir", "scening"),
        e("input_button.sonnette", "unknown"),
    ).associateBy { it.entityId }

    @Test fun `on ne peut choisir que les tuiles qui agissent d'un toucher, sans serrure ni alarme`() {
        assertEquals(listOf("light.salon", "cover.volet"), MaisonPoignet.tuiles(board).map { it.entity })
    }

    @Test fun `les actions des tuiles choisies, dans l'ordre choisi, avec le verbe de l'etat`() {
        val a = MaisonPoignet.actions(MaisonPoignet.tuiles(board), listOf("cover.volet", "light.salon", "scene.soir"), etats)
        assertEquals(listOf("Volet : ouvrir", "Salon : éteindre"), a.map { it.libelle })
        assertEquals("light.toggle", a[1].appel.service)
        assertEquals("cover.open_cover", a[0].appel.service)
    }

    @Test fun `une serrure ou l'alarme choisie quand meme ne donnent jamais d'action`() {
        val a = MaisonPoignet.actions(tuiles, listOf("lock.porte", "alarm_control_panel.maison", "switch.prise"), etats)
        assertTrue(a.isEmpty())
    }

    @Test fun `six actions au plus, libelles de 60 caracteres au plus`() {
        val longues = (1..8).map { TileSpec("light.l$it", "Lampe $it au nom vraiment beaucoup trop long pour tenir sur la montre", null) }
        val et = longues.associate { it.entity!! to e(it.entity!!, "off") }
        val a = MaisonPoignet.actions(longues, longues.map { it.entity!! }, et)
        assertEquals(6, a.size)
        assertTrue(a.all { it.libelle.length <= 60 && it.libelle.endsWith(" : allumer") })
    }

    @Test fun `une tuile indisponible n'a pas d'action`() {
        val a = MaisonPoignet.actions(tuiles, listOf("light.salon"), mapOf("light.salon" to e("light.salon", "unavailable")))
        assertTrue(a.isEmpty())
    }

    @Test fun `la notification La maison, avec l'etat court et les reponses`() {
        val n = MaisonPoignet.notification(MaisonPoignet.tuiles(board), listOf("light.salon", "cover.volet"), etats, 42L)
        assertEquals("maison", n.id)
        assertEquals("Igor", n.app)
        assertEquals("La maison", n.titre)
        assertEquals("Salon : allumée\nVolet : fermé", n.texte)
        assertEquals(listOf("Salon : éteindre", "Volet : ouvrir"), n.reponses)
        assertEquals(42L, n.quand)
    }

    @Test fun `la reponse de la montre retrouve l'action, sinon refus`() {
        val a = MaisonPoignet.actions(tuiles, listOf("light.salon"), etats)
        assertEquals(MaisonPoignet.Suite.Agir(a[0]), MaisonPoignet.suite("Salon : éteindre", a))
        // L'état a changé entre-temps, ou une réponse inconnue : rien sans confirmation.
        assertEquals(MaisonPoignet.Suite.Refuser, MaisonPoignet.suite("Salon : allumer", a))
        assertEquals(MaisonPoignet.Suite.Refuser, MaisonPoignet.suite(null, a))
        assertEquals(MaisonPoignet.Suite.Refuser, MaisonPoignet.suite("Porte : ouvrir", a))
    }

    @Test fun `le refus se dit sur la montre`() {
        val n = MaisonPoignet.refus(7L)
        assertEquals("maison", n.id)
        assertEquals("Confirmez sur le téléphone.", n.texte)
        assertFalse(n.reponses.isNotEmpty())
    }

    // Relecture de sécurité M2 : rien de ce qui ouvre un accès ou peut tout faire.

    @Test fun `scripts, scenes et boutons ne se choisissent pas ni n'agissent`() {
        val t = listOf(TileSpec("script.partir", "Partir", null), TileSpec("scene.soir", "Soirée", null), TileSpec("input_button.sonnette", "Sonnette", null))
        assertTrue(t.none(MaisonPoignet::choisissable))
        val et = listOf(e("script.partir", "off"), e("scene.soir", "scening"), e("input_button.sonnette", "unknown")).associateBy { it.entityId }
        assertTrue(MaisonPoignet.actions(t, t.map { it.entity!! }, et).isEmpty())
    }

    @Test fun `un portail, un garage ou une porte ne s'ouvrent jamais, mais se ferment`() {
        for (classe in listOf("garage", "gate", "door", "window", null)) {
            val t = listOf(TileSpec("cover.acces", "Accès", null))
            val ferme = MaisonPoignet.actions(t, listOf("cover.acces"), mapOf("cover.acces" to e("cover.acces", "closed", classe = classe)))
            assertTrue("$classe fermé : rien à ouvrir", ferme.isEmpty())
            val ouvert = MaisonPoignet.actions(t, listOf("cover.acces"), mapOf("cover.acces" to e("cover.acces", "open", classe = classe)))
            assertEquals("$classe ouvert : fermer", listOf("cover.close_cover"), ouvert.map { it.appel.service })
        }
    }

    @Test fun `un volet ou un store s'ouvrent`() {
        for (classe in listOf("shutter", "blind", "curtain", "shade", "awning")) {
            val t = listOf(TileSpec("cover.v", "V", null))
            val a = MaisonPoignet.actions(t, listOf("cover.v"), mapOf("cover.v" to e("cover.v", "closed", classe = classe)))
            assertEquals(classe, listOf("cover.open_cover"), a.map { it.appel.service })
        }
    }

    @Test fun `un interrupteur de portail, de gache ou de verrou n'agit jamais`() {
        val noms = listOf("switch.portail" to "Portail", "switch.prise_1" to "Gâche entrée", "switch.p2" to "Verrou garage", "switch.alarme_sirene" to "Sirène")
        for ((id, nom) in noms) {
            val t = listOf(TileSpec(id, nom, null))
            assertFalse(id, MaisonPoignet.choisissable(t[0]))
            assertTrue(id, MaisonPoignet.actions(t, listOf(id), mapOf(id to e(id, "off", nom))).isEmpty())
        }
        val prise = listOf(TileSpec("switch.prise", "Prise du salon", null))
        assertTrue(MaisonPoignet.choisissable(prise[0]))
    }
}
