package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.parler.SpecPaupiere

/**
 * Les états clés de la fin, sur le téléphone (croquis 74, 2.1) : l'œil du volet ouvert, le trait qui descend et vire au
 * gris vers la barre de geste, et « mouvements réduits » (un fondu). Posés par-dessus un volet « Demander à Igor » simulé.
 */
class FinVoletShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    /** Un volet « Demander à Igor » simulé (le fond, un titre, le champ en bas). */
    @Composable private fun volet() {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(20.dp)) {
            Spacer(Modifier.height(80.dp))
            Text("Demander à Igor", style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 26.sp))
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(IgorColors.carte))
            Spacer(Modifier.height(24.dp))
        }
    }

    @Composable private fun scene(ms: Long, reduit: Boolean = false) {
        Box(Modifier.fillMaxSize()) { volet(); FinVolet(ms, reduit) }
    }

    @Test fun ouvert() = paparazzi.snapshot { scene(0) }
    @Test fun fermeture() = paparazzi.snapshot { scene(SpecPaupiere.FERME_DUREE / 2) }
    @Test fun descente() = paparazzi.snapshot { scene(SpecPaupiere.DESCENTE_DEBUT + SpecPaupiere.DESCENTE_DUREE / 2) }
    @Test fun arrivee() = paparazzi.snapshot { scene(SpecPaupiere.VOLET_FIN - 60) }
    @Test fun reduit() = paparazzi.snapshot { scene(0, reduit = true) }
}
