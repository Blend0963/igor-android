package work.igor.explorer.ecrans

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.explorer.ecrans.carte.JetonRoute
import work.igor.explorer.ecrans.ui.DessinJeton
import work.igor.explorer.ecrans.ui.DessinPlaque

/** Croquis 247 : les pastilles de la route, comme la carte les reçoit. */
class CapturesJetons {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar")

    @Test fun jetons() = paparazzi.snapshot {
        val ctx = LocalContext.current; val d = LocalDensity.current.density
        Column(Modifier.fillMaxSize().background(Color(0xFF39363A)), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
            for ((i, mot) in listOf(
                IconeFrise.Accident to "+14 min", IconeFrise.Danger to "", IconeFrise.Panne to "", IconeFrise.Ferme to "", IconeFrise.Voie to "+3 min",
                IconeFrise.Travaux to "", IconeFrise.Bouchon to "+6 min", IconeFrise.Peage to "8,40 €", IconeFrise.Aire to "1,789 €",
            )) Image(DessinJeton.image(JetonRoute(i, mot), d, DessinPlaque.police(ctx)).asImageBitmap(), null)
        }
    }
}
