package work.igor.telephone.coeur

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.IgorColors

/**
 * Le menu « + » du fil (défaut 15) : prendre une photo, joindre un fichier, dans la palette d'Igor. Le menu déroulant
 * est une fenêtre à part que Paparazzi ne dessine pas : son contenu est posé ici sur la même surface (fond, forme,
 * liseré de [MenuDeroulantIgor]). En thème clair puis sombre d'Android : le menu doit être identique et lisible.
 */
abstract class MenuPiecesShotsBase(nuit: NightMode) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 700, nightMode = nuit)))

    @Composable private fun menu(photo: Boolean) {
        Box(Modifier.fillMaxSize().background(IgorColors.fond).padding(24.dp)) {
            Surface(shape = MenuIgor.forme, color = MenuIgor.fond, border = BorderStroke(1.dp, IgorColors.trait)) {
                Column(Modifier.width(240.dp).padding(vertical = 8.dp)) { EntreesPieces(if (photo) ({}) else null, {}) {} }
            }
        }
    }

    @Test fun menuPieces() = paparazzi.snapshot { menu(photo = true) }
    @Test fun menuSansAppareilPhoto() = paparazzi.snapshot { menu(photo = false) }
}

class MenuPiecesClairShots : MenuPiecesShotsBase(NightMode.NOTNIGHT)
class MenuPiecesSombreShots : MenuPiecesShotsBase(NightMode.NIGHT)
