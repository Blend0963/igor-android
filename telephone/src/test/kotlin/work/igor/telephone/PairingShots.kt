package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.PairingState
import work.igor.commun.SiteAddress

class PairingShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun saisie() = paparazzi.snapshot { PairingView(null, "igor.example", "ABCD-2EFGH", false, {}, {}, {}) }
    @Test fun erreur() = paparazzi.snapshot { PairingView(PairingState.Error("Code faux ou périmé."), "igor.example", "ABCD-2EFGH", false, {}, {}, {}) }
    @Test fun empreinte() = paparazzi.snapshot { PairingView(PairingState.Waiting(SiteAddress("igor.example", "https://igor.example"), "0123456789abcdef01234567", "K7QF-2MXA-4TRD"), "", "", true, {}, {}, {}) }
}
