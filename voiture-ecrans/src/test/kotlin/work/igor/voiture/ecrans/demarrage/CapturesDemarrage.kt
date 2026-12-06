package work.igor.voiture.ecrans.demarrage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.FaussesPortes
import work.igor.voiture.ecrans.HoteAutoradio
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.Planche

/**
 * Les états clés du démarrage de l'autoradio (croquis 74, 1.4), posés par-dessus la Route à l'arrêt : début (la Route
 * vide, l'œil au milieu), au plus haut (les deux derniers crans rouges), la lumière qui monte, et « mouvements
 * réduits » (l'état final sans la transition). Aux deux gabarits.
 */
abstract class CapturesDemarrage(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    @Composable private fun scene(ms: Long, reduit: Boolean = false) {
        Box(Modifier.fillMaxSize()) {
            HoteAutoradio(FaussesPortes(Jeu.CONTACT), horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE)
            Planche { DemarrageAutoradio(ms, reduit = reduit) }
        }
    }

    @Test fun debut() = paparazzi.snapshot { scene(0) }
    @Test fun barreMonte() = paparazzi.snapshot { scene(SpecDemarrage.BARRE_DEBUT + 500) }
    @Test fun auPlusHaut() = paparazzi.snapshot { scene(SpecDemarrage.BARRE_HAUT + 80) }
    @Test fun lumiereMonte() = paparazzi.snapshot { scene(SpecDemarrage.LUMIERE_DEBUT + 350) }
    @Test fun oeilFile() = paparazzi.snapshot { scene(SpecDemarrage.OEIL_PART + 220) }
    @Test fun reduit() = paparazzi.snapshot { scene(0, reduit = true) }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Demarrage1024Shots : CapturesDemarrage(gabarit(1024, 600, 160, Density.MEDIUM))
class Demarrage1280Shots : CapturesDemarrage(gabarit(1280, 720, 240, Density.HIGH))
