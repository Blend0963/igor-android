package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreCardsTest {
    private fun export(name: String): RawBoard {
        val o = Json.parseToJsonElement(javaClass.getResource("/$name.json")!!.readText()) as JsonObject
        return RawBoard("T", (o["views"] as JsonArray).toList(), emptyMap())
    }
    private fun card(json: String): Card = Card.of(Json.parseToJsonElement(json) as JsonObject)
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private fun states(vararg l: EntityState) = l.associateBy { it.entityId }

    @Test fun `the home view's energy and bank cards are read`() {
        val cards = Board.of(export("igor-admin")).view("pieces")!!.columns.flatten()
        assertEquals(EnergyCard("sensor.sensor_3", null), cards[5])
        val bank = cards[6] as BankCard
        assertEquals("mes comptes", bank.title)
        assertEquals("sensor.sensor_31", bank.total)
        assertEquals(listOf(BankAccount("Compte courant", "sensor.sensor_32")), bank.accounts)
        assertEquals("sensor.sensor_34", bank.spent)
        assertEquals("sensor.sensor_35", bank.income)
        assertEquals(listOf(BankLink("Ma banque", "mdi:bank", Go.Board("igor-banque", null))), bank.links)
    }

    @Test fun `the music, security and history cards of the real dashboard`() {
        val b = Board.of(export("igor-admin"))
        val music = b.views.flatMap { it.columns.flatten() }.filterIsInstance<MusicCard>().single()
        assertEquals(listOf("media_player.player_1"), music.players)
        val sec = b.view("securite")!!.columns.flatten().filterIsInstance<SecurityCard>().single()
        assertEquals(SecurityCard("alarme · caméra", "input_boolean.boolean_4", "binary_sensor.sensor_1", "switch.switch_2"), sec)
        val hist = b.views.flatMap { it.columns.flatten() }.filterIsInstance<HistoryCard>()
        assertEquals("pve · 24 h", hist[0].title)
        assertEquals(listOf(HistorySeries("sensor.sensor_11", "cpu", 0xFF59D0E0), HistorySeries("sensor.sensor_12", "ram", 0xFFE0A33A)), hist[0].series)
    }

    @Test fun `malformed, they stay « à venir »`() {
        assertEquals(Card.Unknown("custom:igor-energy-card"), card("""{"type":"custom:igor-energy-card","entity":"../x"}"""))
        assertEquals(Card.Unknown("custom:igor-music-card"), card("""{"type":"custom:igor-music-card","players":[]}"""))
        assertEquals(Card.Unknown("custom:igor-music-card"), card("""{"type":"custom:igor-music-card","players":"media_player.a"}"""))
        assertEquals(Card.Unknown("custom:igor-security-card", "x"), card("""{"type":"custom:igor-security-card","title":"x","alarm":"reveil"}"""))
        assertEquals(Card.Unknown("custom:igor-history-card"), card("""{"type":"custom:igor-history-card","entities":[{"entity":"pas une entité"}]}"""))
        // A bank card other than the overview: not drawn here yet.
        assertEquals(Card.Unknown("custom:igor-bank-card", "budgets"), card("""{"type":"custom:igor-bank-card","show":"budgets","title":"budgets"}"""))
    }

    @Test fun `read tolerantly, a bad account, a bad link, a bad colour are left out, not the card`() {
        val b = card("""{"type":"custom:igor-bank-card","total":"sensor.t","accounts":[{"name":"A","balance":"sensor.a"},{"balance":"../x"},3],
            "links":[{"name":"Dépenses","navigate":"depenses"},{"name":"Ailleurs","navigate":"https://exemple.org"},{"name":"Autre","navigate":"/igor-pc/maison"},{"name":"Faux","dashboard":"lovelace"}]}""") as BankCard
        assertEquals(listOf(BankAccount("A", "sensor.a")), b.accounts)
        assertEquals(listOf(Go.View("depenses"), Go.Board("igor-pc", "maison")), b.links.map { it.go })
        val h = card("""{"type":"custom:igor-history-card","entities":["sensor.a",{"entity":"sensor.b","color":"rouge"}]}""") as HistoryCard
        assertEquals(listOf(HistorySeries("sensor.a", null, null), HistorySeries("sensor.b", null, null)), h.series)
    }

    @Test fun `the bank dashboard reads, its tabs, its overview with its pages, the rest « à venir »`() {
        val b = Board.of(export("igor-banque"))
        assertEquals(listOf("banque", "depenses", "budgets", "comptes", "operations"), b.tabs.map { it.path })
        val first = b.view("banque")!!.columns.flatten()
        val overview = first.filterIsInstance<BankCard>().first()
        assertEquals(listOf(Go.View("depenses"), Go.View("budgets"), Go.View("comptes"), Go.View("operations")), overview.links.map { it.go })
        assertEquals("sensor.sensor_1", overview.total)
        assertTrue(first.any { it is Card.Unknown && it.type == "custom:igor-bank-card" })
        assertNull(b.home())
    }

    @Test fun `money in whole euros, as Igor writes it`() {
        assertEquals("2 431 €", Money.euros(2431.4))
        assertEquals("-120 €", Money.euros(-119.6))
        assertEquals("—", Money.euros(null))
    }

    @Test fun `the bank in short, the total, the month`() {
        val c = BankCard("mes comptes", "sensor.t", listOf(BankAccount("A", "sensor.a")), "sensor.s", "sensor.i", null, emptyList())
        val st = states(s("sensor.t", "2431.12"), s("sensor.a", "-12.4"), s("sensor.s", "1120"), s("sensor.i", "2300"))
        val sum = bankSummary(c, st)
        assertEquals("2 431 €", sum.total)
        assertFalse(sum.negative)
        assertEquals("ce mois · dépensé 1 120 € · reçu 2 300 €", sum.month)
        assertEquals(listOf("A" to "-12 €"), sum.accounts)
        // Nothing known yet: no false zero.
        val none = bankSummary(c, emptyMap())
        assertEquals("—", none.total)
        assertNull(none.month)
    }

    @Test fun `the budgets line of the overview`() {
        val c = BankCard(null, null, emptyList(), null, null, "sensor.b", emptyList())
        assertEquals("Il reste 120 € · 280 / 400 €", bankSummary(c, states(s("sensor.b", "0", """{"total_budget":400,"total_spent_budgeted":280}"""))).budgets)
        assertEquals("Budget dépassé de 30 € · 430 / 400 €", bankSummary(c, states(s("sensor.b", "1", """{"total_budget":400,"total_spent_budgeted":430}"""))).budgets)
    }

    @Test fun `energy, the power now, in whole watts`() {
        assertEquals("450 W", energyNow(EnergyCard("sensor.p", null), states(s("sensor.p", "449.6", """{"unit_of_measurement":"W"}"""))))
        assertEquals("1,2 kW", energyNow(EnergyCard("sensor.p", null), states(s("sensor.p", "1.234", """{"unit_of_measurement":"kW"}"""))))
        assertEquals("—", energyNow(EnergyCard("sensor.p", null), states(s("sensor.p", "unavailable"))))
    }

    @Test fun `music, what plays, and the calls of its buttons`() {
        val p = s("media_player.p", "playing", """{"friendly_name":"Enceinte","media_title":"Titre","media_artist":"Artiste","media_album_name":"Album","volume_level":0.3}""")
        val now = nowPlaying("media_player.p", p)
        assertEquals("Titre", now.title)
        assertEquals("Artiste · Album", now.detail)
        assertEquals("Enceinte · en lecture", now.who)
        assertTrue(now.playing)
        assertEquals(30f, now.volume)
        assertEquals("rien en cours", nowPlaying("media_player.p", s("media_player.p", "idle")).title)
        assertTrue(nowPlaying("media_player.p", null).gone)
        assertEquals(ServiceCall("media_player.media_next_track", "media_player.p"), musicCall("media_player.p", MusicButton.Next))
        assertEquals("media_player.media_play_pause", musicCall("media_player.p", MusicButton.PlayPause).service)
        val v = volumeCall("media_player.p", 42.4f)
        assertEquals("media_player.volume_set", v.service)
        assertEquals("0.42", v.data["volume_level"].toString())
    }

    @Test fun `security, the alarm read only, the camera's privacy switched`() {
        val c = SecurityCard(null, "input_boolean.alarme", "binary_sensor.intrusion", "switch.prive")
        val off = securityLook(c, states(s("input_boolean.alarme", "off"), s("switch.prive", "on")))
        assertEquals(AlarmLevel.Off, off.level)
        assertEquals("DÉSARMÉE", off.word)
        assertEquals("caméra privée", off.camera)
        assertEquals(ServiceCall("switch.toggle", "switch.prive", aim = Aim("off")), off.cameraCall)
        val armed = securityLook(c, states(s("input_boolean.alarme", "on"), s("binary_sensor.intrusion", "off")))
        assertEquals("ARMÉE", armed.word)
        assertNull(armed.camera)
        assertEquals("INTRUSION", securityLook(c, states(s("input_boolean.alarme", "on"), s("binary_sensor.intrusion", "on"))).word)
        assertEquals(AlarmLevel.Unknown, securityLook(c, emptyMap()).level)
        // No call on the alarm, ever: only the camera's switch, and only a switch.
        val odd = securityLook(c.copy(privacy = "lock.porte"), states(s("input_boolean.alarme", "off"), s("lock.porte", "on")))
        assertNull(odd.cameraCall)
    }

    @Test fun `history, the last value of each line`() {
        val c = HistoryCard("débit", listOf(HistorySeries("sensor.d", "↓", null), HistorySeries("sensor.u", "↑", null), HistorySeries("sensor.x", "x", null)))
        val v = historyNow(c, states(s("sensor.d", "312.4", """{"unit_of_measurement":"Mbit/s"}"""), s("sensor.u", "4.25", """{"unit_of_measurement":"%"}""")))
        assertEquals(listOf("↓" to "312,4 Mbit/s", "↑" to "4,3 %", "x" to "—"), v)
    }

    @Test fun `every new card names its entities, to be watched`() {
        val b = Board.of(export("igor-admin"))
        val e = b.entities()
        assertTrue("sensor.sensor_3" in e)
        assertTrue("sensor.sensor_31" in e)
        assertTrue("media_player.player_1" in e)
        assertTrue("switch.switch_2" in e)
        assertTrue("sensor.sensor_13" in e)
    }
}
