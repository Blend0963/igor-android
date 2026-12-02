package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Board
import work.igor.commun.Busy
import work.igor.commun.Card
import work.igor.commun.EntityState
import work.igor.commun.Freshness
import work.igor.commun.RawBoard
import work.igor.commun.Said
import work.igor.commun.TileSpec
import work.igor.commun.controlled
import work.igor.telephone.cards.CardEnv

/** The house the captures show: the real phone dashboard (anonymised), and states as in croquis 51. */
object Maquette {
    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    val icons: Map<String, String> = (Json.parseToJsonElement(javaClass.getResource("/icones.json")!!.readText()) as JsonObject)
        .mapValues { (it.value as JsonPrimitive).content }
    val board: Board = run {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-admin.json")!!.readText()) as JsonObject
        Board.of(RawBoard("Admin", (o["views"] as JsonArray).toList(), icons))
    }
    val states = listOf(
        s("light.light_1", "on", """{"brightness":158,"color_temp_kelvin":2700,"supported_color_modes":["color_temp","hs"],"effect_list":["Arc-en-ciel","Respire"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}"""),
        s("light.light_2", "on", """{"rgb_color":[100,160,255],"brightness":200}"""),
        s("light.light_3", "off"),
        s("light.light_4", "on", """{"hs_color":[280,60],"brightness":120}"""),
        s("fan.fan_1", "on", """{"percentage":50,"percentage_step":25,"preset_modes":["Normal","Nuit","Naturel"],"preset_mode":"Normal","oscillating":true}"""),
        s("scene.scene_1", "2026-12-02"), s("scene.scene_2", "x"), s("scene.scene_3", "x"), s("scene.scene_4", "x"),
        s("input_boolean.boolean_1", "on"), s("input_boolean.boolean_2", "off"), s("input_boolean.boolean_3", "off"),
        s("media_player.player_1", "paused", """{"media_title":"FIP","volume_level":0.3}"""),
        s("media_player.player_2", "off"), s("media_player.player_3", "standby"), s("media_player.player_4", "off"),
        s("cover.cover_1", "closed"), s("vacuum.vacuum_1", "docked", """{"battery_level":100}"""), s("switch.switch_1", "on"),
        s("weather.weather_1", "cloudy", """{"temperature":6.2,"humidity":81,"wind_speed":12,"friendly_name":"Dehors"}"""),
        s("sensor.sensor_1", "21.4", """{"unit_of_measurement":"°C"}"""), s("sensor.sensor_2", "48", """{"unit_of_measurement":"%"}"""),
    ).associateBy { it.entityId }
    val env = CardEnv(states, watched = board.controlled())
}

/** A Pixel Fold, open: nearly square. */
private val FOLD_OPEN = DeviceConfig.PIXEL_5.copy(screenWidth = 2208, screenHeight = 1840, xdpi = 420, ydpi = 420, density = Density.create(420))
/** A Pixel Fold, folded: tall and narrow. */
private val FOLD_FOLDED = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2092, xdpi = 420, ydpi = 420, density = Density.create(420))

class BoardShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = FOLD_FOLDED)

    @Test fun commandesPlie() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun maisonPlie() = paparazzi.snapshot { BoardView(Maquette.board, "pieces", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun horsLigne() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Lost, bottomBar = { AskBar({}) }) }
    @Test fun systemePlie() = paparazzi.snapshot { BoardView(Maquette.board, "systeme", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun tablette() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env.copy(tablet = true), Freshness.Live, showTabs = false) }

    @Test fun lampe() = paparazzi.snapshot {
        OptionsPanel(TileSpec("light.light_1", "Salon", null), Maquette.states.getValue("light.light_1")) {}
    }
    @Test fun ventilateur() = paparazzi.snapshot { OptionsPanel(TileSpec("fan.fan_1", "Ventilateur", null), Maquette.states.getValue("fan.fan_1")) {} }
    @Test fun volet() = paparazzi.snapshot { OptionsPanel(null, Maquette.states.getValue("cover.cover_1")) {} }

    @Test fun conversation() = paparazzi.snapshot {
        ConversationView(
            lines = listOf(
                Said(true, "Baisse la lumière du salon et mets FIP"),
                Said(false, "C'est fait : le salon est à 30 %, et FIP passe sur l'enceinte.", listOf("Salon · 30 %", "FIP"),
                    listOf(Card.Tiles(listOf(TileSpec("light.light_1", "Salon", "mdi:ceiling-light"), TileSpec("media_player.player_1", "Enceinte", "mdi:speaker")), work.igor.commun.TileSize.Big, 2, false))),
                Said(true, "Il fait combien dehors ?"),
            ),
            busy = Busy.Thinking, recording = false, typed = "", onTyped = {}, onSend = {}, onEye = {}, onBack = {}, env = Maquette.env, icons = Maquette.icons,
        )
    }

    @Test fun verrou() = paparazzi.snapshot { CodePad("Igor est verrouillé", "12", 4, null, {}, {}, onBiometric = {}) }
}

class BoardOpenShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = FOLD_OPEN)

    @Test fun commandesOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun maisonOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "pieces", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun inconnuesOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "reseau", {}, Maquette.env, Freshness.Reading, bottomBar = { AskBar({}) }) }
}
