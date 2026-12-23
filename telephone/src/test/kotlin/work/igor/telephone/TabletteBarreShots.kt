package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import java.time.LocalDateTime

/** La tablette du mur, paysage (comme TabletteCalmeShots), avec sa barre du bas (mur complet, L6). */
private val TABLETTE = DeviceConfig.NEXUS_7.copy(
    screenWidth = 2000, screenHeight = 1200, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)
private val HEURE = LocalDateTime.of(2026, 12, 13, 19, 30)

class TabletteBarreShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLETTE))

    /** Les vues imposées (la tablette ne parle pas) : l'heure en haut à droite, la grille de quatre, ⏻ « Éteindre l'écran » seul en bas à droite. */
    @Test fun vuesImposees() = paparazzi.snapshot {
        BoardView(Maquette.board, "commandes", {}, Maquette.env.copy(tablet = true), Freshness.Live, showTabs = false, fill = true, quiet = true, tablette = true,
            now = HEURE, bottomBar = { BarreTablette(onEteindre = {}, maintenant = HEURE) })
    }

    /** Le rôle tablette qui parle : « Demander à Igor » sur la largeur, ⏻ au bout droit. */
    @Test fun roleTablette() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(IgorColors.fond), contentAlignment = Alignment.BottomCenter) {
            BarreTablette(onEteindre = {}, demander = {}, maintenant = HEURE)
        }
    }
}

/** Une tablette étroite en portrait (600 dp) : les boutons passent à la ligne, jamais coupés au bord. */
class TabletteBarreEtroiteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 900)))

    @Test fun etroite() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(IgorColors.fond), contentAlignment = Alignment.BottomCenter) {
            BarreTablette(onEteindre = {}, demander = {}, maintenant = HEURE)
        }
    }
}
