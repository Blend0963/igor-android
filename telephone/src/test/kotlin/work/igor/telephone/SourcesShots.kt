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
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Outcome
import work.igor.commun.TileSpec

/** « Sources affichées › » : la ligne de la fiche d'un lecteur et sa page d'interrupteurs, sur le téléphone, la tablette et l'autoradio. */
private object Videoprojecteur {
    val state = EntityState("media_player.videoprojecteur", "on",
        Json.parseToJsonElement("""{"source_list":["HDMI 1","HDMI 2","Wi-Fi","USB"],"source":"HDMI 1","volume_level":0.4}""") as JsonObject)
    val spec = TileSpec("media_player.videoprojecteur", "Vidéoprojecteur", null, sources = linkedMapOf("HDMI 1" to "HDMI 1", "HDMI 2" to "Console"))

    @Composable fun Sheet(page: String?) =
        Box(Modifier.fillMaxSize().background(Color(0xFF0C0B0A)), contentAlignment = Alignment.BottomCenter) {
            OptionsPanel(spec, state, page = page, onSources = { Outcome.Done }) {}
        }
}

class SourcesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    @Test fun fiche() = paparazzi.snapshot { Videoprojecteur.Sheet(null) }
    @Test fun page() = paparazzi.snapshot { Videoprojecteur.Sheet("Sources affichées") }
}

class SourcesTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.NEXUS_10))
    @Test fun page() = paparazzi.snapshot { Videoprojecteur.Sheet("Sources affichées") }
}

class SourcesAutoradio1024Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun fiche() = paparazzi.snapshot { Videoprojecteur.Sheet(null) }
    @Test fun page() = paparazzi.snapshot { Videoprojecteur.Sheet("Sources affichées") }
}

class SourcesAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun page() = paparazzi.snapshot { Videoprojecteur.Sheet("Sources affichées") }
}
