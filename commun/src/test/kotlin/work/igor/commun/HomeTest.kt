package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class HomeTest {
    private val board: Board = run {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        Board.of(RawBoard("Admin", (o["views"] as JsonArray).toList(), emptyMap()))
    }
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private fun bd(json: String) = Board.of(RawBoard("T", (Json.parseToJsonElement(json) as JsonArray).toList(), emptyMap()))
    private val evening = LocalDateTime.of(2026, 12, 2, 19, 32)

    /** The house of croquis 53 §6, anonymised. */
    private val house = listOf(
        s("light.light_1", "on"), s("light.light_2", "on"), s("light.light_3", "on"), s("light.light_4", "on"),
        s("cover.cover_1", "closed"), s("input_boolean.boolean_2", "off"), s("fan.fan_1", "off"),
        s("vacuum.vacuum_1", "docked"), s("media_player.player_1", "unavailable"),
        s("weather.weather_1", "cloudy", """{"temperature":7.8,"wind_speed":7}"""),
        s("sensor.sensor_1", "21.8", """{"unit_of_measurement":"°C","device_class":"temperature"}"""),
        s("sensor.sensor_2", "45", """{"unit_of_measurement":"%","device_class":"humidity"}"""),
        s("sensor.sensor_4", "2026-12-06"), s("sensor.sensor_5", "unknown"),
        s("sensor.sensor_6", "0", """{"unit_of_measurement":"km"}"""),
        s("sensor.sensor_8", "72", """{"unit_of_measurement":"%","device_class":"battery"}"""),
        s("sensor.sensor_9", "83", """{"unit_of_measurement":"%","device_class":"battery"}"""),
        s("sensor.sensor_10", "51", """{"unit_of_measurement":"%","device_class":"battery"}"""),
    ).associateBy { it.entityId }

    @Test fun `the rule, the first tab is the home when it shows « état de la maison »`() {
        assertEquals("pieces", board.home()?.path)
        // The same card elsewhere than in the first tab: no home.
        assertNull(bd("""[{"path":"a","cards":[]},{"path":"b","cards":[{"type":"custom:igor-facts-card","title":"état de la maison","rows":[]}]}]""").home())
        // Any case, spaces around: still the home; inside a grid too.
        assertEquals("a", bd("""[{"path":"a","cards":[{"type":"grid","cards":[{"type":"custom:igor-facts-card","title":" État de la maison ","rows":[]}]}]}]""").home()?.path)
        // A subview first is not a tab.
        assertEquals("b", bd("""[{"path":"s","subview":true,"cards":[]},{"path":"b","cards":[{"type":"custom:igor-facts-card","title":"état de la maison","rows":[]}]}]""").home()?.path)
    }

    @Test fun `the sentence of the house, as croquis 53`() {
        val w = welcomeOf(board.home()!!, house, emptySet(), evening)
        assertEquals("mercredi 2 décembre · 19:32", w.date)
        assertEquals("Bonsoir.", w.greeting)
        assertEquals("4 lumières allumées, le volet est fermé. 21,8° dedans, 8° dehors.", w.sentence)
        assertEquals("21,8°", w.inside)
        assertEquals("45 %", w.insideMore)
        assertEquals("weather.weather_1", w.weather)
    }

    @Test fun `one lamp, none, no temperature`() {
        val one = house + ("light.light_1" to s("light.light_1", "off")) + ("light.light_2" to s("light.light_2", "off")) + ("light.light_3" to s("light.light_3", "off"))
        assertEquals("1 lumière allumée, le volet est fermé. 21,8° dedans, 8° dehors.", welcomeOf(board.home()!!, one, emptySet(), evening).sentence)
        val none = one + ("light.light_4" to s("light.light_4", "off")) - "sensor.sensor_1" - "weather.weather_1"
        assertEquals("Pas de lumières allumées, le volet est fermé.", welcomeOf(board.home()!!, none, emptySet(), evening).sentence)
    }

    @Test fun `an article for the cover, kept when the name has one`() {
        assertEquals("l'auvent", withArticle("auvent"))
        assertEquals("la porte du garage", withArticle("la porte du garage"))
        assertEquals("le volet", withArticle("volet"))
        assertEquals("Volet", capitalized("volet"))
    }

    @Test fun `une orpheline de Home Assistant (restored) n'est pas dite injoignable`() {
        val orph = house + ("media_player.player_1" to s("media_player.player_1", "unavailable", """{"restored":true}"""))
        assertEquals("Enceinte · —", welcomeOf(board.home()!!, orph, emptySet(), evening).chips.last().let { "${it.label} · ${it.value}" })
    }

    @Test fun `the rows become chips, each with its own command`() {
        val chips = welcomeOf(board.home()!!, house, emptySet(), evening).chips
        assertEquals(listOf("Lumières allumées · 4", "Volet · fermé", "Mode cinéma · non", "Ventilateur · arrêté", "Aspirateur · à la base", "Enceinte · injoignable"),
            chips.map { "${it.label} · ${it.value}" })
        assertNull(chips[0].tile)
        assertTrue(chips[0].on)
        val volet = chips[1]
        assertEquals("cover.cover_1", volet.tile!!.entity)
        // A touch: the command of the entity, as a tile's.
        assertEquals(Tap.Call(ServiceCall("cover.open_cover", "cover.cover_1", aim = Aim("opening"))), tapOf(volet.tile!!, house["cover.cover_1"]))
        assertTrue(chips[5].gone)
    }

    @Test fun `« ce qui ne va pas » only when something is wrong`() {
        assertEquals(emptyList<String>(), welcomeOf(board.home()!!, house, emptySet(), evening).alerts)
        val low = house + ("sensor.sensor_8" to s("sensor.sensor_8", "9", """{"unit_of_measurement":"%","device_class":"battery","friendly_name":"Détecteur du couloir"}"""))
        assertEquals(listOf("Pile faible · Détecteur du couloir · 9 %"), welcomeOf(board.home()!!, low, emptySet(), evening).alerts)
    }

    @Test fun `« à suivre » grouped, the batteries on one line, dates in words, nothing unknown`() {
        val w = welcomeOf(board.home()!!, house, emptySet(), evening)
        val agenda = w.blocks.filterIsInstance<HomeBlock.Agenda>().single()
        assertEquals("à suivre", agenda.title)
        assertEquals(listOf("Prochaine hellofresh · dimanche 6 déc.", "Voiture · km ce mois · 0 km", "Piles · thermometre 72 %, io series 83 %, tablette 51 %"), agenda.lines)
    }

    @Test fun `what the home already says is not drawn twice`() {
        val cards = welcomeOf(board.home()!!, house, emptySet(), evening).blocks.map { if (it is HomeBlock.Of) it.card::class.simpleName else "Agenda" }
        assertEquals(listOf("EnergyCard", "BankCard", "Agenda"), cards)
    }

    @Test fun `the greeting follows the hour`() {
        assertEquals("Bonjour.", greetingAt(8))
        assertEquals("Bon après-midi.", greetingAt(15))
        assertEquals("Bonne nuit.", greetingAt(2))
    }
}
