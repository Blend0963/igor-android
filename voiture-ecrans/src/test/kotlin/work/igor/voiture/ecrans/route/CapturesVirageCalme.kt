package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.guidage.PlanVirage
import work.igor.voiture.guidage.PlansVirage

/** Les virages du croquis 206 (« voiture calme »), à la place et à la taille du milieu de la page Route, à trois avancées. */
abstract class CapturesVirageCalme(config: DeviceConfig, private val l: Int, private val h: Int) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private fun virage(nom: String, plan: PlanVirage, etape: Boolean = false) {
        val d = DessinVirage(plan)
        for (u in listOf(0.15, 0.45, 0.7)) paparazzi.snapshot("$nom-${(u * 100).toInt()}") {
            Planche {
                Box(Modifier.offset(326.dp, 140.dp).size((l - 652).dp, (h - 172 - 186).dp)) {
                    VirageCalme(d, "carrefour", { 0.0 }, { true }, if (etape) TracesVirage.etape else TracesVirage.arrivee, Modifier.matchParentSize(), fige = u)
                }
            }
        }
    }

    @Test fun droite() = virage("0", PlansVirage.virage(90.0))
    @Test fun rondPoint2() = virage("1", PlansVirage.rondPoint(0.0, 2), etape = true)
    @Test fun rondPoint3() = virage("2", PlansVirage.rondPoint(-90.0, 3))
    @Test fun sortie() = virage("3", PlansVirage.sortie(), etape = true)
    @Test fun bifurcation() = virage("4", PlansVirage.bifurcation(c = -1.0))
    @Test fun aiguGauche() = virage("5", PlansVirage.virage(-125.0), etape = true)
    @Test fun gauche() = virage("6", PlansVirage.virage(-90.0))
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class VirageCalme1024 : CapturesVirageCalme(gabarit(1024, 600, 160, Density.MEDIUM), 1190, 698)
class VirageCalme1280 : CapturesVirageCalme(gabarit(1280, 720, 240, Density.HIGH), 1280, 720)
