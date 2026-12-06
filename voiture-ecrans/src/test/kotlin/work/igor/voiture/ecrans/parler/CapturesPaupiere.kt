package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.Couleurs

/**
 * Les états clés de la paupière de « Parler à Igor » (croquis 74, 2.1) : l'ouverture (le trait), l'écoute (la voix
 * porte, la pupille dépasse le cercle du seuil), « trop faible » (le cercle ambre), et la fin autoradio (l'œil file,
 * puis cligne). Aux deux gabarits.
 */
abstract class CapturesPaupiere(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private fun micro(niveau: Float, seuil: Float, faible: Boolean = false) =
        LectureMicro(niveau = niveau, seuil = seuil, faible = faible, entendu = niveau > 0f, verdict = Verdict.Continue, tick = 5)

    @Composable private fun fond(contenu: @Composable () -> Unit) {
        Box(
            Modifier.fillMaxSize().background(Couleurs.fond)
                .background(Brush.radialGradient(listOf(Couleurs.rouge.copy(alpha = 0.10f), Color.Transparent), radius = 900f)),
            contentAlignment = Alignment.Center,
        ) { contenu() }
    }

    @Composable private fun oeil(ms: Long, m: LectureMicro) = fond { OeilEcoutePaupiereFrame(m, ms, reduits = false, taille = 236.dp) }

    @Test fun ouverture() = paparazzi.snapshot { oeil(120, micro(0.15f, 0.4f)) }
    @Test fun ecoute() = paparazzi.snapshot { oeil(700, micro(0.72f, 0.4f)) }
    @Test fun tropFaible() = paparazzi.snapshot { oeil(700, micro(0.26f, 0.45f, faible = true)) }
    @Test fun ecouteReduite() = paparazzi.snapshot { fond { OeilEcoutePaupiereFrame(micro(0.5f, 0.4f), 0, reduits = true, taille = 236.dp) } }
    @Test fun finFile() = paparazzi.snapshot { fond { FinParlerAutoradioFrame(120, reduits = false, modifier = Modifier.fillMaxSize()) } }
    @Test fun finCligne() = paparazzi.snapshot { fond { FinParlerAutoradioFrame(620, reduits = false, modifier = Modifier.fillMaxSize()) } }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Paupiere1024Shots : CapturesPaupiere(gabarit(1024, 600, 160, Density.MEDIUM))
class Paupiere1280Shots : CapturesPaupiere(gabarit(1280, 720, 240, Density.HIGH))
