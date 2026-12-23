// Igor Connect (AGPL-3.0, voir LICENSE) : l'écran « Essai », dessiné (croquis 185).
package work.igor.connect

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.compagnon.PageCompagnon

class ConnectShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar", showSystemUi = false)
    private fun montre(e: EtatConnect) = paparazzi.snapshot(PageCompagnon(paparazzi.context) {}.apply { montre(ecranConnect(e)) })
    private val la = EtatConnect(igor = true, bluetoothPermis = true, bluetooth = true, appairee = true, connectee = true, nom = "Instinct 2", batterie = 68,
        synchro = Moment("14:05", "aujourd'hui"), echanges = listOf("synchronisation terminée" to "14:05", "séance reçue" to "13:40"))

    @Test fun connectee() = montre(la)
    @Test fun pouls() = montre(la.copy(direct = true, directOuvert = true, bpm = 72, exemptee = false))
    @Test fun premiereFois() = montre(la.copy(appairee = false, connectee = false, nom = null, batterie = null, synchro = null, echanges = emptyList()))
    @Test fun loin() = montre(la.copy(connectee = false, nom = null, batterie = null, message = "La montre n'est pas à portée : elle sera synchronisée à son retour."))
}
