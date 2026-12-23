package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import work.igor.telephone.position.GpsRelay
import work.igor.telephone.position.LocationGrant
import work.igor.telephone.position.PositionSender
import work.igor.telephone.position.PositionSettingsView
import work.igor.telephone.position.RelaySettingsView

/** A car radio, landscape: 1024×600 at 160 dpi (1024×600 dp). */
internal val ECRAN_1024 = DeviceConfig.NEXUS_7.copy(
    screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
)
/** A car radio, landscape: 1280×720 at 240 dpi (853×480 dp, the tighter case). */
private val RADIO_1280 = DeviceConfig.NEXUS_7.copy(
    screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)

class Autoradio1024Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(ECRAN_1024))

    @Test fun tableau() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, fill = true) }

    /** The car radio's own setting (the GPS relay), as the settings page holds it. */
    @Test fun reglagesPosition() = paparazzi.snapshot {
        Column(Modifier.background(IgorColors.fond).padding(16.dp).width(520.dp)) {
            PositionAndCarSection("autoradio", connection = true,
                position = { PositionSettingsView(true, LocationGrant.WhileOpen, PositionSender.Status.Waiting, {}, {}, {}) },
                relay = { RelaySettingsView(true, mockAppChosen = false, fineLocation = true, status = GpsRelay.Status.NeedsMockApp, onToggle = {}, onDeveloperOptions = {}, onAskLocation = {}) })
        }
    }
}

class Autoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(RADIO_1280))

    @Test fun tableau() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, fill = true) }
}

/** The wall's tablet, landscape: 2000×1200 at 240 dpi (1333×800 dp). */
private val TABLET = DeviceConfig.NEXUS_7.copy(
    screenWidth = 2000, screenHeight = 1200, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)

class TabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLET))

    /** Ses tuiles seules, en grille de quatre à gauche, à la taille du croquis 172 (planche B) ; l'heure en haut à droite. */
    @Test fun tuiles() = paparazzi.snapshot { BoardView(Maquette.board, "commandes", {}, Maquette.env.copy(tablet = true), Freshness.Live, showTabs = false, fill = true, tablette = true, now = Maquette.evening) }
}
