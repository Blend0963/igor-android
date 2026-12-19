package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * Les états clés de l'ouverture de l'application (croquis 74, 3.4), par-dessus un accueil simulé : le clignement (le
 * trait rouge), la descente de l'œil, l'onde qui monte depuis la barre, et « mouvements réduits » (un fondu).
 */
class OuvertureShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    /** Un accueil d'Igor simulé (une « Bonsoir », deux pastilles allumées, la barre « Demander à Igor »). */
    @Composable private fun accueil() {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(20.dp)) {
            Spacer(Modifier.height(40.dp))
            Text("Bonsoir.", style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 34.sp))
            Text("La maison est calme. 7 °C dehors.", style = TextStyle(fontFamily = Barlow, color = IgorColors.pale, fontSize = 16.sp))
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(120.dp, 70.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFC578)))
                Box(Modifier.size(120.dp, 70.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(IgorColors.carte))
            Spacer(Modifier.height(24.dp))
        }
    }

    @Composable private fun scene(ms: Long, reduit: Boolean = false) {
        Box(Modifier.fillMaxSize()) { accueil(); OuvertureApp(ms, reduit) }
    }

    @Test fun clignement() = paparazzi.snapshot { scene(SpecOuverture.CLIN_DEBUT + SpecOuverture.CLIN_DUREE / 2) }
    @Test fun descente() = paparazzi.snapshot { scene(SpecOuverture.DESCENTE_DEBUT + 160) }
    @Test fun ondeMonte() = paparazzi.snapshot { scene(SpecOuverture.ONDE_DEBUT + 350) }
    @Test fun presqueFini() = paparazzi.snapshot { scene(SpecOuverture.ONDE_DEBUT + SpecOuverture.ONDE_DUREE) }
    @Test fun reduit() = paparazzi.snapshot { scene(0, reduit = true) }
}
