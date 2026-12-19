package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/** « Android a retiré Igor comme assistant » : le bandeau, en haut de l'écran (plan 7, lot A8). */
class AssistantRappelShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun bandeau() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(IgorColors.fond)) {
            AssistantRappelBandeau(onRemettre = {}, onPlusTard = {}, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}
