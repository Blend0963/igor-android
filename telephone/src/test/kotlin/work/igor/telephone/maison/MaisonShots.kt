package work.igor.telephone.maison

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.maison.CauseSourdine
import work.igor.commun.maison.EtatMaison
import work.igor.commun.maison.MessageMaison
import work.igor.commun.maison.Sourdine
import work.igor.telephone.IgorColors

/** A3 et A4 : la carte de l'accueil (invité, sourdine), la désactivation, l'écran de l'alarme sans clichés. Inventé. */
class MaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun carteInviteEtSourdine() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp)) {
            CarteMaisonVue(EtatMaison(Sourdine(null, CauseSourdine.Voix), true), null, {}, {}, {})
        }
    }

    @Test fun carteRepos() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp)) {
            CarteMaisonVue(EtatMaison(null, false), null, {}, {}, {})
        }
    }

    @Test fun desactiverInvite() = paparazzi.snapshot { DesactiverInviteVue(null, false, false, {}, {}) }

    @Test fun alarmeSansCliches() = paparazzi.snapshot {
        AlarmeVueEcran(AlarmeVue(MessageMaison.Alarme("Alarme : intrusion au salon", "22:41", listOf("/site/app/a", "/site/app/b")), listOf(null, null))) {}
    }
}
