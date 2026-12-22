package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Hs
import work.igor.commun.TileSpec

/** The long press of croquis 53: lines with their values, a page per setting, a player's own sources. */
class OptionsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val salon = s("light.salon", "on", """{"brightness":158,"color_mode":"color_temp","color_temp_kelvin":2700,"hs_color":[30,60],"supported_color_modes":["color_temp","hs"],"effect_list":["Arc-en-ciel","Respire"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")
    private val bleue = s("light.salon", "on", """{"brightness":200,"color_mode":"hs","hs_color":[220,70],"supported_color_modes":["color_temp","hs"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")
    private val projecteur = s("media_player.projecteur", "on", """{"source_list":["HDMI 1","HDMI 2","Netflix","YouTube","USB"],"source":"HDMI 1","volume_level":0.4}""")
    private val robot = s("vacuum.robot", "docked", """{"battery_level":100}""")
    private val mode = s("select.robot_cleaning_mode", "sweeping_and_mopping", """{"options":["sweeping","mopping","sweeping_and_mopping"]}""")
    private val recent = listOf(Hs(34, 62), Hs(218, 56), Hs(275, 45), Hs(150, 52))

    @Composable private fun Sheet(content: @Composable () -> Unit) =
        Box(Modifier.fillMaxSize().background(Color(0xFF0C0B0A)), contentAlignment = Alignment.BottomCenter) { content() }

    @Test fun lampe() = paparazzi.snapshot { Sheet { OptionsPanel(TileSpec("light.salon", "Salon", null), salon, recent = recent) {} } }
    @Test fun couleur() = paparazzi.snapshot { Sheet { OptionsPanel(TileSpec("light.salon", "Salon", null), bleue, page = "Couleur", recent = recent) {} } }
    @Test fun blanc() = paparazzi.snapshot { Sheet { OptionsPanel(TileSpec("light.salon", "Salon", null), salon, page = "Blanc") {} } }
    @Test fun effet() = paparazzi.snapshot { Sheet { OptionsPanel(TileSpec("light.salon", "Salon", null), salon, page = "Ambiances") {} } }
    @Test fun projecteur() = paparazzi.snapshot {
        Sheet { OptionsPanel(TileSpec("media_player.projecteur", "Projecteur", null, sources = linkedMapOf("HDMI 1" to "Shield", "HDMI 2" to "PS5")), projecteur) {} }
    }
    @Test fun projecteurToutes() = paparazzi.snapshot { Sheet { OptionsPanel(TileSpec("media_player.projecteur", "Projecteur", null), projecteur) {} } }
    @Test fun aspirateur() = paparazzi.snapshot {
        Sheet { OptionsPanel(TileSpec("vacuum.robot", "Aspirateur", null), robot, others = mapOf(mode.entityId to mode)::get) {} }
    }
}
