package work.igor.explorer.ecrans

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.After
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.reprise.BoutonReprise
import work.igor.commun.reprise.EncartReprise
import work.igor.commun.reprise.PontReprise

/** Croquis 183 : « Reprendre le trajet ? » par-dessus la carte de l'autoradio, dans le verre fumé d'Explorer (jour et nuit). */
abstract class CapturesRepriseCarte(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }
    @After fun rend() = PontReprise.pose(null) {}

    private val question = EncartReprise(true, "Reprendre le trajet ?", "Arrêt de 1 h 04 · 40,2 km avant", "Sans réponse, ce sera un nouveau trajet.",
        listOf(BoutonReprise("Oui", reprendre = true, principal = true), BoutonReprise("Nouveau trajet", reprendre = false, principal = false)))
    private val repris = EncartReprise(false, "Trajet repris", "2 pauses · 25 min", "", listOf(BoutonReprise("Annuler · 42 s", reprendre = false, principal = false)))

    private fun carte(e: EncartReprise, l: Eclairage) { PontReprise.pose(e) {}; paparazzi.snapshot { EcranLumiere(l) } }
    @Test fun questionJour() = carte(question, Eclairage.JOUR)
    @Test fun questionNuit() = carte(question, Eclairage.NUIT)
    @Test fun reprisJour() = carte(repris, Eclairage.JOUR)
}

class RepriseCarte1024Shots : CapturesRepriseCarte(DeviceConfig.NEXUS_7.copy(screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE))
class RepriseCarte1280Shots : CapturesRepriseCarte(DeviceConfig.NEXUS_7.copy(screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE))
