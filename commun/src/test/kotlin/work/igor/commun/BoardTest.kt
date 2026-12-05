package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {
    private fun export(): RawBoard {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        return RawBoard("Admin", (o["views"] as JsonArray).toList(), mapOf("mdi:lamp" to "M0 0Z"))
    }
    private fun board(json: String) = Board.of(RawBoard("T", (Json.parseToJsonElement(json) as JsonArray).toList(), emptyMap()))

    @Test fun `the real phone dashboard reads whole, twelve views, the subviews apart`() {
        val b = Board.of(export())
        assertEquals(12, b.views.size)
        assertEquals(listOf("pieces", "commandes", "musique", "securite", "notifs", "homelab", "reseau", "igor", "systeme"), b.tabs.map { it.path })
        assertEquals(setOf("schema", "wifi", "dns"), b.views.filter { it.subview }.map { it.path }.toSet())
        assertEquals("Commandes", b.view("commandes")!!.title)
        assertEquals("mdi:gesture-tap-button", b.view("commandes")!!.icon)
        assertEquals(mapOf("mdi:lamp" to "M0 0Z"), b.icons)
    }

    @Test fun `the Commandes view, as tiles`() {
        val v = Board.of(export()).view("commandes")!!
        assertEquals(1, v.columns.size)
        val tiles = v.columns[0].single() as Card.Tiles
        assertEquals(TileSize.Giant, tiles.size)
        assertEquals(3, tiles.columns)
        assertEquals(23, tiles.tiles.size)
        val first = tiles.tiles[0]
        assertEquals("light.light_1", first.entity)
        assertEquals("Salon", first.name)
        assertEquals("mdi:ceiling-light", first.icon)
        val open = tiles.tiles.first { it.name == "Ouvrir" }
        assertEquals("cover.open_cover", open.service)
        assertEquals("open", open.lit)
        assertTrue(tiles.tiles.first { it.name == "Réveil" }.alarm)
        assertEquals("mdi:ear-hearing-off", tiles.tiles.first { it.name == "Igor écoute" }.iconOff)
        assertEquals("more-info", tiles.tiles.first { it.name == "Projecteur" }.tap)
    }

    @Test fun `the home view, card by card`() {
        val cards = Board.of(export()).view("pieces")!!.columns.flatten()
        assertTrue(cards[0] is Card.Weather)
        assertEquals(Card.Assist(big = true), cards[1])
        assertEquals(Card.Alerts("ce qui ne va pas"), cards[2])
        val facts = cards[3] as Card.Facts
        assertEquals("état de la maison", facts.title)
        assertEquals(4, facts.rows[0].count.size)
        assertEquals("lumières allumées", facts.rows[0].name)
        assertEquals("ouvert", facts.rows[1].text["open"])
        val grid = cards[4] as Card.Grid
        assertEquals(2, grid.columns)
        assertEquals(listOf("température", "humidité"), grid.cards.map { (it as Card.Mini).name })
        assertEquals("var(--acc)", (grid.cards[1] as Card.Mini).color)
        assertEquals(EnergyCard("sensor.sensor_3", null), cards[5])
        assertEquals("mes comptes", (cards[6] as BankCard).title)
    }

    @Test fun `buttons say what they do, an address of Home Assistant stays on the site`() {
        val buttons = (Board.of(export()).view("systeme")!!.columns.flatten().single() as Card.Buttons).buttons
        assertEquals("Réglages", buttons[0].name)
        assertEquals(ButtonAction.Elsewhere, buttons[0].action)
        // « Modifier » (l'éditeur de Home Assistant) et « Menu » (son volet) ne sont plus là.
        assertTrue(buttons.none { it.name == "Modifier" || it.name == "Menu" })
        val igor = Board.of(export()).view("igor")!!.columns.flatten()
        assertEquals(ButtonAction.Journal, (igor[1] as Card.Buttons).buttons[1].action)
    }

    @Test fun `the pages of Home Assistant leave the buttons, but its updates`() {
        val c = board("""[{"path":"a","cards":[{"type":"custom:igor-buttons-card","buttons":[
            {"name":"Réglages","icon":"mdi:cog","navigate":"/config"},
            {"name":"Automatisations","icon":"mdi:robot","navigate":"/config/automation/dashboard"},
            {"name":"Mises à jour","icon":"mdi:update","navigate":"/config/updates"},
            {"name":"Sauvegardes","icon":"mdi:backup-restore","navigate":"/hassio/backups"},
            {"name":"Console","navigate":"/developer-tools/state"},
            {"name":"Historique","navigate":"/history"},{"name":"Journal HA","navigate":"/logbook"},{"name":"Énergie","navigate":"/energy"},
            {"name":"Profil","navigate":"/profile/general"},{"name":"Médias","navigate":"/media-browser/browser"},
            {"name":"Tableaux","navigate":"/lovelace-maison/edit"},{"name":"Éditer","navigate":"/igor-mur/maison?edit=1"},
            {"name":"Modifier","icon":"mdi:pencil","edit":true},{"name":"Menu","menu":true},
            {"name":"Discussions","icon":"mdi:message-text","navigate":"/igor-fils"},
            {"name":"Igor","icon":"mdi:history","journal":true},
            {"name":"Café","service":"script.turn_on","target":{"entity_id":"script.cafe"}}
        ]}]}]""").views[0].columns[0][0] as Card.Buttons
        assertEquals(listOf("Mises à jour", "Discussions", "Igor", "Café"), c.buttons.map { it.name })
        assertEquals(ButtonAction.Elsewhere, c.buttons[0].action)
        assertEquals(ButtonAction.Elsewhere, c.buttons[1].action)
        assertEquals(ButtonAction.Journal, c.buttons[2].action)
    }

    @Test fun `a button with a service calls it`() {
        val c = board("""[{"path":"a","cards":[{"type":"custom:igor-buttons-card","buttons":[{"name":"Café","icon":"mdi:coffee","service":"script.turn_on","target":{"entity_id":"script.cafe"},"data":{"x":1}}]}]}]""")
            .views[0].columns[0][0] as Card.Buttons
        val a = c.buttons[0].action as ButtonAction.Service
        assertEquals("script.turn_on", a.service)
        assertEquals(listOf("script.cafe"), a.entities)
    }

    @Test fun `a card unknown or malformed becomes « à venir », never a crash`() {
        val v = board("""[{"path":"a","cards":[
            {"type":"custom:igor-tiles-card","tiles":"pas une liste"},
            {"type":"custom:igor-mini-card"},
            {"type":"custom:igor-facts-card","rows":[{"entity":"../x","name":"a"},{"entity":"sensor.t","name":"b"}]},
            {"nothing":1}, 3, "x",
            {"type":"custom:igor-tiles-card","tiles":[{"entity":"light.a"},{"entity":"pas une entité"},{"name":"vide"},7]}
        ]}]""").views[0]
        val cards = v.columns[0]
        assertEquals(Card.Unknown("custom:igor-tiles-card"), cards[0])
        assertEquals(Card.Unknown("custom:igor-mini-card"), cards[1])
        assertEquals(listOf("b"), (cards[2] as Card.Facts).rows.map { it.name })
        assertEquals(Card.Unknown("?"), cards[3])
        assertEquals(listOf("light.a"), (cards[4] as Card.Tiles).tiles.map { it.entity })
        assertEquals(5, cards.size)
    }

    @Test fun `a view without igor-wall shows its cards in one column, sections side by side`() {
        val b = board("""[
            {"path":"a","title":"A","cards":[{"type":"custom:igor-alerts-card"},{"type":"custom:une-autre-carte","entities":["light.a"]}]},
            {"path":"b","type":"sections","sections":[{"cards":[{"type":"custom:igor-alerts-card"}]},{"cards":[{"type":"custom:igor-assist-card"}]}]},
            {"title":"sans chemin","cards":[]},
            {"path":"Mauvais Chemin","cards":[]}
        ]""")
        assertEquals(listOf("a", "b"), b.views.map { it.path })
        assertEquals(2, b.views[0].columns[0].size)
        assertEquals(Card.Unknown("custom:une-autre-carte"), b.views[0].columns[0][1])
        assertEquals(2, b.views[1].columns.size)
        assertEquals("a", b.views[0].title.lowercase())
    }

    @Test fun `the igor-wall columns, with grow, keep their order`() {
        val v = board("""[{"path":"a","cards":[{"type":"custom:igor-wall","columns":[
            {"cards":[{"grow":true,"card":{"type":"custom:igor-alerts-card","title":"un"}}]},
            {"cards":[{"type":"custom:igor-alerts-card","title":"deux"},{"type":"custom:igor-alerts-card","title":"trois"}]}
        ]}]}]""").views[0]
        assertEquals(listOf(listOf("un"), listOf("deux", "trois")), v.columns.map { col -> col.map { (it as Card.Alerts).title } })
    }

    @Test fun `a scene card from Igor's answer reads the same way`() {
        val c = Card.of(Json.parseToJsonElement("""{"type":"custom:igor-tiles-card","tiles":[{"entity":"light.a","name":"A"}]}""") as JsonObject)
        assertEquals(listOf("A"), (c as Card.Tiles).tiles.map { it.name })
    }
}
