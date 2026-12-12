package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import work.igor.explorer.ecrans.ui.Teinte

private object RienTeinte : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

/** Le thème Mapbox à une lumière donnée : la carte la montre, l'interface en prend la teinte (croquis 104). */
@Composable
private fun EcranTeinte(e: Eclairage, panneau: Panneau? = null, base: ExplorerEtat? = null) {
    val r = ReglagesCarte(ThemeCarte.MAPBOX, e)
    val etat = (base ?: ExplorerEtat(r)).also { it.carte.lumiereMontree(r, e); if (panneau != null) it.panneaux.ouvre(panneau) }
    Box(Modifier.fillMaxSize().background(Teinte.de(e).fond)) {
        EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienTeinte)) { FondFactice(e) }
    }
}

/** Croquis 104, aplats teintés : l'écran principal et le panneau Calques, à chaque lumière. */
class CapturesTeinte {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun aube() = paparazzi.snapshot { EcranTeinte(Eclairage.AUBE) }
    @Test fun jour() = paparazzi.snapshot { EcranTeinte(Eclairage.JOUR) }
    @Test fun crepuscule() = paparazzi.snapshot { EcranTeinte(Eclairage.CREPUSCULE) }
    @Test fun nuit() = paparazzi.snapshot { EcranTeinte(Eclairage.NUIT) }
    @Test fun calquesAube() = paparazzi.snapshot { EcranTeinte(Eclairage.AUBE, Panneau.CALQUES) }
    @Test fun calquesJour() = paparazzi.snapshot { EcranTeinte(Eclairage.JOUR, Panneau.CALQUES) }
    @Test fun calquesCrepuscule() = paparazzi.snapshot { EcranTeinte(Eclairage.CREPUSCULE, Panneau.CALQUES) }
    @Test fun calquesNuit() = paparazzi.snapshot { EcranTeinte(Eclairage.NUIT, Panneau.CALQUES) }
    /** Le guidage GPS : bandeaux du haut et du bas dans la même teinte. */
    @Test fun guidageAube() = paparazzi.snapshot { EcranTeinte(Eclairage.AUBE, base = enGuidage()) }
    @Test fun guidageJour() = paparazzi.snapshot { EcranTeinte(Eclairage.JOUR, base = enGuidage()) }
    @Test fun guidageCrepuscule() = paparazzi.snapshot { EcranTeinte(Eclairage.CREPUSCULE, base = enGuidage()) }
    @Test fun guidageNuit() = paparazzi.snapshot { EcranTeinte(Eclairage.NUIT, base = enGuidage()) }
    @Test fun itinerairesJour() = paparazzi.snapshot { EcranTeinte(Eclairage.JOUR, base = aChoisir()) }
    @Test fun lieuxJour() = paparazzi.snapshot { EcranTeinte(Eclairage.JOUR, Panneau.LIEUX) }
    @Test fun stationsAube() = paparazzi.snapshot { EcranTeinte(Eclairage.AUBE, Panneau.STATIONS) }
}
