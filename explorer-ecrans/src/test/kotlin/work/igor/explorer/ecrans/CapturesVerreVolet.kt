package work.igor.explorer.ecrans

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau

/** Croquis 179 : les volets et la barre du bas dans un seul verre fumé, qui suit le fond de carte. De jour, puis de nuit. */
class CapturesVerreVolet {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    private fun jour(e: ExplorerEtat? = null, p: Panneau? = null) = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, p, e) }
    private fun nuit(e: ExplorerEtat? = null, p: Panneau? = null) = paparazzi.snapshot { EcranLumiere(Eclairage.NUIT, p, e) }

    @Test fun cePointJour() = jour(etatCePoint())
    @Test fun cePointNuit() = nuit(etatCePoint())
    @Test fun cePointSatellite() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = etatCePoint(), satellite = true) }
    @Test fun stationsJour() = jour(aLaPompe())
    @Test fun stationsNuit() = nuit(aLaPompe())
    @Test fun lieuxNuit() = nuit(p = Panneau.LIEUX)
    @Test fun calquesNuit() = nuit(p = Panneau.CALQUES)
    @Test fun trajetsJour() = jour(DonneesTrajets.trajets(ExplorerEtat()))
    @Test fun trajetsNuit() = nuit(DonneesTrajets.trajets(ExplorerEtat()))
    @Test fun voixJour() = jour(p = Panneau.VOIX)
    @Test fun voixNuit() = nuit(p = Panneau.VOIX)
    @Test fun itinerairesNuit() = nuit(aChoisir())
    @Test fun rechercheJour() = jour(etatRecherche())
    @Test fun rechercheNuit() = nuit(etatRecherche())
}

/** L'autoradio : le volet est à gauche, la barre du bas court sur tout l'écran. */
class CapturesVerreVolet1024 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun cePointJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = etatCePoint()) }
}

class CapturesVerreVolet1280 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))
    @Test fun cePointJour() = paparazzi.snapshot { EcranLumiere(Eclairage.JOUR, base = etatCePoint()) }
}
