package work.igor.explorer.ecrans

import androidx.compose.foundation.background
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
import work.igor.commun.explorer.Eclairage
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

private object RienFondu : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

/** La carte à une lumière donnée (le sol factice imite Mapbox) ; l'interface garde le noir d'Igor, le fondu dessous. */
@Composable
private fun EcranFondu(e: Eclairage, panneau: Panneau? = null, base: ExplorerEtat? = null) {
    val etat = (base ?: ExplorerEtat()).also { it.carte.lumiereMontree(e); if (panneau != null) it.panneaux.ouvre(panneau) }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienFondu)) { FondFactice(e) }
    }
}

/** Croquis 119 au téléphone : les quatre lumières, les menus et le guidage, les cases toujours noires. */
class CapturesFondu {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun jour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR) }
    @Test fun aube() = paparazzi.snapshot { EcranFondu(Eclairage.AUBE) }
    @Test fun crepuscule() = paparazzi.snapshot { EcranFondu(Eclairage.CREPUSCULE) }
    @Test fun nuit() = paparazzi.snapshot { EcranFondu(Eclairage.NUIT) }
    @Test fun calquesJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, Panneau.CALQUES) }
    @Test fun lieuxJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun stationsJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, Panneau.STATIONS) }
    @Test fun itinerairesJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, base = aChoisir()) }
    @Test fun guidageJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, base = enGuidage()) }
    @Test fun guidageNuit() = paparazzi.snapshot { EcranFondu(Eclairage.NUIT, base = enGuidage()) }
}

/** Croquis 119 à l'autoradio, 1024 × 600 : en plus, le fondu à gauche sous la colonne. */
class CapturesFondu1024 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun lieuxJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun guidageCrepuscule() = paparazzi.snapshot { EcranFondu(Eclairage.CREPUSCULE, base = enGuidage()) }
}

/** Croquis 119 à l'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le plus serré). */
class CapturesFondu1280 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun lieuxJour() = paparazzi.snapshot { EcranFondu(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun guidageCrepuscule() = paparazzi.snapshot { EcranFondu(Eclairage.CREPUSCULE, base = enGuidage()) }
}
