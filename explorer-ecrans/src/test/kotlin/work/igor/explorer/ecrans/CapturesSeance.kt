package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

/** Demande 10 : Explorer ouvert sur une séance de la montre (le bandeau ; le tracé est dessiné par Mapbox, pas ici). */
class SeanceShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private object Rien : ActionsExplorer {
        override fun parlerAIgor() {}
        override fun maison() {}
    }

    @Test fun seanceOuverte() = paparazzi.snapshot {
        val e = ExplorerEtat().also { it.seance.montre(SeanceEtatTest.TRACE) }
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
            EcranExplorer(e, ContexteExplorer(null, CarteFactice(), Rien)) { FondFactice(Eclairage.NUIT) }
        }
    }
}
