package work.igor.telephone.voiture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.theme.fondIgor

/** Le plein à la station sur le téléphone (croquis 242, B) ; données inventées. */
class PleinShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private fun vue(montant: String, litres: Double?, prix: String?, km: String, dit: String?, noter: Boolean) = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().fondIgor().padding(vertical = 60.dp)) {
            VuePlein("Plein à la station des Tilleuls", if (prix == null) "Gazole 1,689 €/L" else "Gazole", montant, {}, litres, prix, {}, km, {}, dit, noter, {}, {})
        }
    }
    @Test fun pleinRempli() = vue("77,70", 46.0, null, "84512", null, true)
    @Test fun pleinVide() = vue("", null, "", "", "Montant illisible sur la photo", false)
}
