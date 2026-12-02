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
import org.junit.Rule
import org.junit.Test

class AskShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Over another, light application, dimmed, as on the phone. */
    @Composable private fun Over(state: AskState) =
        Box(Modifier.fillMaxSize().background(Color(0xFFF1EEE8))) {
            Box(Modifier.fillMaxSize().background(Color(0x730C0B0A)), contentAlignment = Alignment.BottomCenter) { AskPanel(state, {}, {}, {}) }
        }

    @Test fun ecoute() = paparazzi.snapshot { Over(AskState.Listening("Baisse la lumière")) }
    @Test fun reponse() = paparazzi.snapshot { Over(AskState.Answered("Baisse la lumière du salon", "C'est fait, le salon est à 30 %.", listOf("Salon · 30 %"))) }
    @Test fun clavier() = paparazzi.snapshot { Over(AskState.Typing("")) }
    @Test fun echec() = paparazzi.snapshot { Over(AskState.Failed("Ouvre la porte", "Ce téléphone n'a pas le droit de le faire.")) }
}

class DisarmShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    @Test fun code() = paparazzi.snapshot { DisarmView("4321", "Code faux. Encore 2 essais." to false, false, {}, {}) }
}
