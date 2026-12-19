package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
        // The home of croquis 53 §6: energy, bank, « à suivre » (anonymised, made up).
        s("sensor.sensor_3", "452", """{"unit_of_measurement":"W"}"""),
        s("sensor.sensor_4", "2026-12-06"), s("sensor.sensor_5", "unknown"),
        s("sensor.sensor_6", "0", """{"unit_of_measurement":"km"}"""),
        s("sensor.sensor_8", "72", """{"unit_of_measurement":"%","device_class":"battery"}"""),
        s("sensor.sensor_9", "83", """{"unit_of_measurement":"%","device_class":"battery"}"""),
        s("sensor.sensor_10", "51", """{"unit_of_measurement":"%","device_class":"battery"}"""),
        s("sensor.sensor_11", "12.5", """{"unit_of_measurement":"%"}"""), s("sensor.sensor_12", "61", """{"unit_of_measurement":"%"}"""),
        s("sensor.sensor_13", "312.4", """{"unit_of_measurement":"Mbit/s"}"""), s("sensor.sensor_14", "38.2", """{"unit_of_measurement":"Mbit/s"}"""),
        s("sensor.sensor_31", "2431.12", """{"unit_of_measurement":"€"}"""), s("sensor.sensor_32", "2431.12"),
        s("sensor.sensor_34", "1120"), s("sensor.sensor_35", "2300"),
        s("input_boolean.boolean_4", "off"), s("binary_sensor.sensor_1", "off"), s("switch.switch_2", "on"),
    ).associateBy { it.entityId }
    /** 2 décembre, le soir, as croquis 53. */
    val evening: java.time.LocalDateTime = java.time.LocalDateTime.of(2026, 12, 2, 19, 32)

    /** The bank's board (anonymised from the real one), and made-up money. */
    val bank: Board = run {
        val o = Json.parseToJsonElement(javaClass.getResource("/igor-banque.json")!!.readText()) as JsonObject
        Board.of(RawBoard("Ma banque", (o["views"] as JsonArray).toList(), icons))
    }
    val bankEnv = CardEnv(listOf(
        s("sensor.sensor_1", "2431.12"), s("sensor.sensor_2", "2431.12"), s("sensor.sensor_3", "1120"), s("sensor.sensor_4", "2300"),
        s("sensor.sensor_5", "1", """{"total_budget":550,"total_spent_budgeted":470}"""),
    ).associateBy { it.entityId })
    val env = CardEnv(states, watched = board.controlled())
}

/** The living room's sound (made up). */
object Sound {
    fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    val card = work.igor.commun.SoundCard("Son du salon", "input_number.volume_tele", "input_boolean.bluetooth",
        "input_button.bluetooth_appairer", "input_button.bluetooth_deconnecter", "input_text.bluetooth_appareil")
    val all = listOf(
        s("input_number.volume_tele", "24", """{"min":0,"max":60,"step":1}"""),
        s("input_boolean.bluetooth", "on"),
        s("input_button.bluetooth_appairer", "unknown"), s("input_button.bluetooth_deconnecter", "unknown"),
        s("input_text.bluetooth_appareil", "Casque du salon"),
    ).associateBy { it.entityId }
}

/** A Pixel Fold, open: nearly square. */
private val FOLD_OPEN = DeviceConfig.PIXEL_5.copy(screenWidth = 2208, screenHeight = 1840, xdpi = 420, ydpi = 420, density = Density.create(420))
/** A Pixel Fold, folded: tall and narrow. */
private val FOLD_FOLDED = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2092, xdpi = 420, ydpi = 420, density = Density.create(420))

class BoardShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(FOLD_FOLDED))

    @Test fun commandesPlie() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun maisonPlie() = paparazzi.snapshot { BoardView(Maquette.board, "pieces", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, now = Maquette.evening) }
    @Test fun accueilAlerte() = paparazzi.snapshot {
        val low = Maquette.states + ("sensor.sensor_8" to EntityState("sensor.sensor_8", "9", Json.parseToJsonElement("""{"unit_of_measurement":"%","device_class":"battery","friendly_name":"Détecteur du couloir"}""") as JsonObject))
        BoardView(Maquette.board, "pieces", {}, Maquette.env.copy(states = low), Freshness.Live, bottomBar = { AskBar({}) }, now = Maquette.evening)
    }
    @Test fun musique() = paparazzi.snapshot { BoardView(Maquette.board, "musique", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun securite() = paparazzi.snapshot { BoardView(Maquette.board, "securite", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun carteBanque() = paparazzi.snapshot {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(IgorColors.fond).padding(16.dp)) {
            work.igor.telephone.cards.BankView(Maquette.bank.view("banque")!!.columns.flatten().filterIsInstance<work.igor.commun.BankCard>().first(), Maquette.bankEnv)
        }
    }
    /** « Son du salon », everything there; then the TV's volume not answering and no pairing button (hidden). */
    @Test fun son() = paparazzi.snapshot {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(IgorColors.fond).padding(16.dp)) {
            work.igor.telephone.cards.SoundView(Sound.card, CardEnv(Sound.all))
        }
    }
    @Test fun sonIncomplet() = paparazzi.snapshot {
        val some = Sound.all - "input_button.bluetooth_appairer" - "input_text.bluetooth_appareil" +
            ("input_number.volume_tele" to Sound.s("input_number.volume_tele", "unavailable")) + ("input_boolean.bluetooth" to Sound.s("input_boolean.bluetooth", "off"))
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(IgorColors.fond).padding(16.dp)) {
            work.igor.telephone.cards.SoundView(Sound.card, CardEnv(some))
        }
    }
    /** Le son par le site (contrat « son et tablette ») : volume général, télé, Bluetooth et l'appareil connecté. */
    @Test fun sonParLeSite() = paparazzi.snapshot {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(IgorColors.fond).padding(16.dp)) {
            work.igor.telephone.cards.SonSiteVue("Son du salon", work.igor.commun.son.EtatSon(35, false, work.igor.commun.son.SortieSon.Enceintes, 24, true, "Casque du salon"), null) {}
        }
    }
    /** Muet, au casque, sans boucle télé, aucun appareil, et le son qui ne répond pas. */
    @Test fun sonParLeSiteMuet() = paparazzi.snapshot {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(IgorColors.fond).padding(16.dp)) {
            work.igor.telephone.cards.SonSiteVue("Son du salon", work.igor.commun.son.EtatSon(20, true, work.igor.commun.son.SortieSon.Casque, null, false, null),
                "Le son de la maison ne répond pas.") {}
        }
    }
    /** La clé de la maison retirée : l'œil seul, plein écran. */
    @Test fun maisonVerrouillee() = paparazzi.snapshot { MaisonVerrouillee() }
    @Test fun tableauBanque() = paparazzi.snapshot { BoardView(Maquette.bank, "banque", {}, Maquette.bankEnv, Freshness.Live, bottomBar = { AskBar({}) }, onBack = {}) }
    @Test fun tableaux() = paparazzi.snapshot {
        BoardsView(listOf(work.igor.commun.BoardRef("igor-admin", "Téléphone"), work.igor.commun.BoardRef("igor-pc", "Ordinateur"), work.igor.commun.BoardRef("igor-banque", "Ma banque")), null, "igor-admin", {}, {})
    }
    // Les onglets Santé et Sport de l'application, en deuxième et troisième place (le téléphone seulement).
    @Test fun ongletSante() = paparazzi.snapshot {
        // Trois onglets de la maison : Santé et Sport viennent juste après le premier, choisis comme les autres.
        val b = Maquette.board.copy(views = Maquette.board.views.filter { it.path in setOf("pieces", "commandes", "musique") })
        val pages = listOf(
            ExtraPage(ONGLET_SANTE, "Santé") { androidx.compose.material3.Text("La page Santé", color = androidx.compose.ui.graphics.Color.White) },
            ExtraPage(ONGLET_SPORT, "Sport") { androidx.compose.material3.Text("La page Sport", color = androidx.compose.ui.graphics.Color.White) },
        )
        BoardView(b, ONGLET_SANTE, {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, extraPages = pages)
    }
    @Test fun horsLigne() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Lost, bottomBar = { AskBar({}) }) }
    @Test fun systemePlie() = paparazzi.snapshot { BoardView(Maquette.board, "systeme", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    /**
     * Le dernier onglet choisi, la rangée trop longue : elle défile pour le montrer en entier. Une capture ne dessine
     * que la première image, avant que la rangée ait mesuré ses onglets : ici, une courte suite d'images (la deuxième
     * et les suivantes montrent « Système » entier, à droite, avec sa marge).
     */
    @Test fun ongletVisible() {
        val v = androidx.compose.ui.platform.ComposeView(paparazzi.context).apply {
            setContent { BoardView(Maquette.board, "systeme", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
        }
        paparazzi.gif(v, "defilement", start = 0, end = 300, fps = 10)
    }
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
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(FOLD_OPEN))

    @Test fun commandesOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }) }
    @Test fun maisonOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "pieces", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, now = Maquette.evening) }
    @Test fun inconnuesOuvert() = paparazzi.snapshot { BoardView(Maquette.board, "reseau", {}, Maquette.env, Freshness.Reading, bottomBar = { AskBar({}) }) }
}
