package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteCardsTest {
    private fun export(name: String): Board {
        val o = Json.parseToJsonElement(javaClass.getResource("/$name.json")!!.readText()) as JsonObject
        return Board.of(RawBoard("T", (o["views"] as JsonArray).toList(), emptyMap()))
    }
    private fun card(json: String): Card = Card.of(Json.parseToJsonElement(json) as JsonObject)
    private fun all(b: Board) = b.views.flatMap { v -> v.columns.flatten() }

    @Test fun `every card of the real admin board is drawn, the network map and the world too`() {
        assertEquals(emptyList<Card>(), all(export("igor-admin")).filterIsInstance<Card.Unknown>())
        val cards = all(export("igor-admin"))
        assertEquals(NetMapCard(null, 10, emptyMap(), false), cards.filterIsInstance<NetMapCard>().single())
        assertEquals(WorldMapCard(null, 15, 30, emptyMap(), true), cards.filterIsInstance<WorldMapCard>().single())
    }

    @Test fun `every card of the bank board is drawn`() {
        assertEquals(emptyList<Card>(), all(export("igor-banque")).filterIsInstance<Card.Unknown>())
    }

    @Test fun `the system cards of the real board, as written`() {
        val cards = all(export("igor-admin"))
        assertEquals(CameraCard("camera.camera_1", "caméra · salon", 10), cards.filterIsInstance<CameraCard>().single())
        assertEquals(NotificationsCard("notifications", 50), cards.filterIsInstance<NotificationsCard>().single())
        assertEquals(JournalCard(null, 20), cards.filterIsInstance<JournalCard>().single())
        assertEquals(NewsCard("dépêches afp", "x", 10), cards.filterIsInstance<NewsCard>().single())
        val wifi = cards.filterIsInstance<WifiCard>().single()
        assertEquals(Go.Board("igor-admin", "wifi"), wifi.more)
        val talk = cards.filterIsInstance<TalkersCard>().single()
        assertEquals(6, talk.limit); assertFalse(talk.byVlan)
        val dns = cards.filterIsInstance<DnsCard>()
        assertEquals(listOf(15, 200), dns.map { it.rows })
        assertEquals(listOf("in-addr.arpa", "ip6.arpa"), dns[0].hide)
        val net = cards.filterIsInstance<NetCard>().single()
        assertEquals("sensor.sensor_13", net.down)
        assertEquals(0.008, net.scale, 1e-9)
        assertEquals(NetStatus("sensor.sensor_15", "passerelle", listOf("online")), net.status)
        assertEquals(listOf(NetExtra("sensor.sensor_16", "dhcp")), net.extras)
        assertTrue(net.gateways && net.interfaces)
        assertEquals(listOf("loopback", "wan"), net.exclude)
        assertTrue(cards.filterIsInstance<DockerCard>().single().manage)
        assertEquals(ProxmoxCard("proxmox"), cards.filterIsInstance<ProxmoxCard>().single())
        assertEquals(1, cards.filterIsInstance<WifiScanCard>().size)
    }

    @Test fun `the bank's other pages, every mode`() {
        val cards = all(export("igor-banque"))
        val modes = cards.filterIsInstance<BankModeCard>().map { it.show }.toSet()
        assertEquals(setOf(BankShow.Categories, BankShow.Operations, BankShow.Selected, BankShow.Budgets, BankShow.Accounts), modes)
        val ops = cards.filterIsInstance<BankModeCard>().first { it.show == BankShow.Operations }
        assertEquals("sensor.sensor_3", ops.entity)
        assertEquals("recent_transactions", ops.attribute)
        assertEquals(12, ops.limit); assertFalse(ops.byDay)
        assertEquals(Go.View("operations"), ops.more)
        val budgets = cards.filterIsInstance<BankModeCard>().first { it.show == BankShow.Budgets }
        assertEquals("number.number_1", budgets.categories[0].budget)
        assertEquals(BankCategory("Courses", "sensor.sensor_6", "mdi:cart", null, "number.number_1"), budgets.categories[0])
        val acc = cards.filterIsInstance<BankModeCard>().first { it.show == BankShow.Accounts }
        assertEquals(BankAccountRef("Compte courant", "sensor.sensor_2", "sensor.sensor_14"), acc.accounts[0])
    }

    @Test fun `Home Assistant's own cards of the bank board`() {
        val cards = all(export("igor-banque"))
        assertEquals(EntitiesCard(null, listOf(EntityRow("text.text_1", "Rechercher (mot ou montant)", null))), cards.filterIsInstance<EntitiesCard>().single())
        val tiles = cards.filterIsInstance<HaTileCard>()
        assertEquals(3, tiles.size)
        assertEquals(HaTileCard("select.select_3", "Classer ce marchand dans…", "mdi:tag-arrow-right-outline", true), tiles[2])
        val graph = cards.filterIsInstance<HistoryCard>().single()
        assertEquals(720, graph.hours)
        assertEquals("Soldes · 30 jours", graph.title)
    }

    @Test fun `the wall's other cards`() {
        assertEquals(ClockCard, card("""{"type":"custom:igor-clock-card"}"""))
        assertEquals(AlarmClockCard("2b31", "Réveil"), card("""{"type":"custom:igor-alarm-card","device_id":"2b31","title":"Réveil"}"""))
        val ctl = card("""{"type":"custom:igor-control-card","entity":"cover.volet","name":"Volet","icon":"mdi:window-shutter",
            "buttons":[{"icon":"mdi:arrow-up","service":"cover.open_cover"},{"icon":"mdi:lock","service":"lock.unlock"},{"service":"cover.stop_cover","target":{"entity_id":["cover.a","cover.b"]}}]}""") as ControlCard
        assertEquals("cover.volet", ctl.entity)
        // A lock is never touched from a button: left out.
        assertEquals(listOf(ControlButton("mdi:arrow-up", "cover.open_cover", listOf("cover.volet"), null), ControlButton(null, "cover.stop_cover", listOf("cover.a", "cover.b"), null)), ctl.buttons)
        val plan = card("""{"type":"custom:igor-plan-card","height":60,"rooms":[{"name":"Séjour","light":"light.sejour","points":[[0,0],[10,0],[10,10],[0,10]]},
            {"name":"Placard","points":[[0,0],[1,0],[1,1]]},{"name":"Faux","points":[[0,0],[1]]}],"cover":{"entity":"cover.volet","from":[2,0],"to":[6,0]}}""") as PlanCard
        assertEquals(listOf("Séjour", "Placard"), plan.rooms.map { it.name })
        assertEquals("light.sejour", plan.rooms[0].light)
        assertEquals(60.0, plan.height, 0.0)
        assertEquals("cover.volet", plan.cover!!.entity)
        val sb = card("""{"type":"custom:igor-standby-card","glance":[{"entity":"weather.maison","name":"Dehors"}],"lights":[{"entity":"light.salon","name":"Salon"}],
            "watch":[{"entity":"binary_sensor.cle","state":"off","text":"La clé n'est pas là."}],"phrases":[{"entity":"sensor.demain","text":"Demain : {}°."}]}""") as StandbyCard
        assertEquals(listOf(Glance("weather.maison", "Dehors", null, null)), sb.glance)
        assertEquals(listOf(Watch("binary_sensor.cle", listOf("off"), "La clé n'est pas là.")), sb.watch)
        assertEquals(MarkdownCard("Notes", "# Titre\n**gras**"), card("""{"type":"markdown","title":"Notes","content":"# Titre\n**gras**"}"""))
    }

    @Test fun `malformed, they stay unknown, never a crash`() {
        assertEquals(Card.Unknown("custom:igor-camera-card"), card("""{"type":"custom:igor-camera-card","entity":"light.salon"}"""))
        assertEquals(Card.Unknown("custom:igor-news-card"), card("""{"type":"custom:igor-news-card","url":" "}"""))
        assertEquals(Card.Unknown("custom:igor-net-card"), card("""{"type":"custom:igor-net-card"}"""))
        assertEquals(Card.Unknown("custom:igor-plan-card"), card("""{"type":"custom:igor-plan-card","rooms":[]}"""))
        assertEquals(Card.Unknown("custom:igor-alarm-card"), card("""{"type":"custom:igor-alarm-card"}"""))
        assertEquals(Card.Unknown("tile"), card("""{"type":"tile","entity":"../x"}"""))
        assertEquals(Card.Unknown("custom:igor-bank-card", "budgets"), card("""{"type":"custom:igor-bank-card","show":"budgets","title":"budgets"}"""))
        assertEquals(Card.Unknown("custom:igor-bank-card"), card("""{"type":"custom:igor-bank-card","show":"autre"}"""))
        // Limits held whatever is written.
        assertEquals(200, (card("""{"type":"custom:igor-journal-card","limit":9999}""") as JournalCard).limit)
        assertEquals(5, (card("""{"type":"custom:igor-camera-card","entity":"camera.a","interval":1}""") as CameraCard).seconds)
        assertNull((card("""{"type":"custom:igor-wifi-card","more":"https://ailleurs"}""") as WifiCard).more)
    }
}
