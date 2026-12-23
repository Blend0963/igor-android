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

internal object RienLumieres : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

/**
 * La carte à une lumière donnée (le sol factice imite Mapbox ; sombre en [satellite]) ; l'interface garde le noir
 * d'Igor, la carte nette jusqu'aux bords (croquis 120 : plus de fondu). En guidage : le tracé et la flèche.
 */
@Composable
internal fun EcranLumiere(e: Eclairage, panneau: Panneau? = null, base: ExplorerEtat? = null, satellite: Boolean = false) {
    val etat = (base ?: ExplorerEtat()).also {
        it.carte.lumiereMontree(e); it.carte.satellite(satellite); if (panneau != null) it.panneaux.ouvre(panneau)
    }
    val guidage = etat.guidage.actif.value
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienLumieres)) { FondFactice(e, guidage = guidage, satellite = satellite) }
    }
}

/** Croquis 119 et 120 au téléphone : les quatre lumières, les menus et le guidage (tracé et flèche), la vue satellite. */
class CapturesLumieres {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun jour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR) }
    @Test fun aube() = paparazzi.snapshot { EcranLumiere(Eclairage.AUBE) }
    @Test fun crepuscule() = paparazzi.snapshot { EcranLumiere(Eclairage.CREPUSCULE) }
    @Test fun nuit() = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT) }
    @Test fun calquesJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.CALQUES) }
    @Test fun lieuxJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun stationsJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.STATIONS) }
    @Test fun itinerairesJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = aChoisir()) }
    @Test fun guidageJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = enGuidage()) }
    @Test fun guidageNuit() = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, base = enGuidage()) }
    @Test fun calquesSatellite() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.CALQUES, satellite = true) }
    @Test fun guidageSatellite() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = enGuidage(), satellite = true) }
}

/** À l'autoradio, 1024 × 600 : la carte nette sous la colonne aussi. */
class CapturesLumieres1024 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun lieuxJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun guidageCrepuscule() = paparazzi.snapshot { EcranLumiere(Eclairage.CREPUSCULE, base = enGuidage()) }
    @Test fun guidageJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = enGuidage()) }
}

/** À l'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le plus serré). */
class CapturesLumieres1280 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun lieuxJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun guidageCrepuscule() = paparazzi.snapshot { EcranLumiere(Eclairage.CREPUSCULE, base = enGuidage()) }
    @Test fun guidageJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = enGuidage()) }
}

/**
 * Un téléphone étroit (320 dp de large) : la place manque à côté des deux boutons ronds, les bouchons passent à leur
 * forme courte (« +6 min »), en rouge clair de nuit, en pastille rouge de jour.
 */
class CapturesGuidageEtroit {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun bouchonsFormeCourteNuit() = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, base = enGuidage()) }
    @Test fun bouchonsFormeCourteJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = enGuidage()) }
}
