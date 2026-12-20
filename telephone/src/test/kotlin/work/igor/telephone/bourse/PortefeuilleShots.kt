package work.igor.telephone.bourse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.bourse.LigneCalculee
import work.igor.commun.bourse.Portefeuille
import work.igor.commun.bourse.TotalPortefeuille
import work.igor.telephone.montre.Cadre

/** Croquis 145 E : la carte du portefeuille (une valeur sans cours : « sans 1 valeur ») et la feuille de saisie. */
class PortefeuilleShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val pf = Portefeuille(
        listOf(LigneCalculee("Air Liquide", 42.5, 112.64, 4787.2, 5812.3, 1025.1, 21.41, -0.85, "EUR"),
            LigneCalculee("TotalEnergies", 60.0, 61.2, 3672.0, 3405.0, -267.0, -7.27, 0.31, "EUR"),
            LigneCalculee("Nvidia", 3.0, 90.0, 270.0, null, null, null, null, null)),
        TotalPortefeuille(8459.2, 9217.3, 758.1, 8.96, -0.37), 1, "EUR")

    @Test fun portefeuille() = paparazzi.snapshot { Cadre { Column(Modifier.padding(16.dp)) { CartePortefeuille(pf, false, {}) {} } } }
    @Test fun portefeuilleVide() = paparazzi.snapshot { Cadre { Column(Modifier.padding(16.dp)) { CartePortefeuille(Portefeuille(emptyList(), null, 0, "EUR"), false, {}) {} } } }
    @Test fun portefeuilleSaisie() = paparazzi.snapshot { Cadre {
        FeuillePortefeuille(listOf("Air Liquide", "TotalEnergies", "Nvidia", "Or"), SaisiePortefeuille.depuis(pf) + ("Or" to SaisieLigne("2", "")), false, null, {}, {}, {})
    } }
}
