package work.igor.liaison

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.liaison.ResultatLiaison
import work.igor.compagnon.PageCompagnon

/** L'écran de Liaison, dessiné (croquis 185). */
class LiaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar", showSystemUi = false)
    private fun montre(e: EtatLiaison) = paparazzi.snapshot(PageCompagnon(paparazzi.context) {}.apply { montre(ecranLiaison(e)) })
    private val pret = EtatLiaison(igor = true, bluetooth = true, proximite = true, dernier = DernierOrdre("Se connecter à la voiture", ResultatLiaison.Ok, "08:12"))

    @Test fun prete() = montre(pret)
    @Test fun autorisationManquante() = montre(EtatLiaison(igor = true, bluetooth = false, proximite = false))
    @Test fun autrePublication() = montre(pret.copy(igor = false, dernier = DernierOrdre("Se connecter à la voiture", ResultatLiaison.NonAppaire, "08:12"), essai = "Essai : accepté. Le Bluetooth s'allume (quelques secondes)."))
}
