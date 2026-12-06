package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

/*
 * Croquis 75, branché : l'ÉCRAN RÉEL d'Explorer (EcranExplorer, la feuille et ses panneaux), avec le site joué
 * (GeoThemes) : le panneau Calques et sa section « Mes thèmes », puis les retouches ouvertes depuis lui.
 */
private object RienT : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

private fun etatAvecThemes(geo: GeoThemes, choisi: String? = ID_A): ExplorerEtat {
    val e = ExplorerEtat(ReglagesCarte(perso = choisi))
    runBlocking { e.themes.charge(geo) }
    e.onglet(Panneau.CALQUES)
    return e
}

private fun siteJoue() = GeoThemes().apply {
    remplis()
    // Un thème « limite » : la pastille ambre et l'avertissement (il reste choisi).
    reponses["GET themes"] = """{"ok":true,"themes":[{"id":"$ID_A","nom":"Nuit bleue","base":"igor","versions":2,"at":3},{"id":"$ID_B","nom":"Standard doux","base":"standard","versions":1,"at":2},{"id":"dddddddddddd","nom":"Trop discret","base":"igor","versions":1,"at":1}]}"""
    reponses["GET themes/dddddddddddd"] = """{"ok":true,"id":"dddddddddddd","theme":${themeJson("Trop discret", trace = "#1f3a3d")}}"""
}

@Composable
private fun Ecran(etat: ExplorerEtat, geo: GeoThemes) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    EcranExplorer(etat, ContexteExplorer(geo, CarteFactice(), RienT)) { FondFactice(Eclairage.NUIT) }
}

abstract class CapturesMesThemes(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    /** Le panneau Calques : Igor / Mapbox, puis « Mes thèmes » (le mien choisi, la pastille de lisibilité). */
    @Test fun calquesMesThemes() {
        val g = siteJoue()
        val e = etatAvecThemes(g)
        paparazzi.snapshot { Ecran(e, g) }
    }

    /** Le thème « limite » choisi : l'avertissement seulement, le thème reste choisi. */
    @Test fun calquesAvertit() {
        val g = siteJoue()
        val e = etatAvecThemes(g, choisi = "dddddddddddd")
        paparazzi.snapshot { Ecran(e, g) }
    }

    /** Les retouches ouvertes depuis Calques (« Retoucher « Nuit bleue » »), le tracé choisi. */
    @Test fun retoucheOuverte() {
        val g = siteJoue()
        val e = etatAvecThemes(g)
        e.themes.ouvre(ID_A)
        e.themes.retouche { choisir("trace") }
        e.panneaux.ouvre(Panneau.THEME)
        paparazzi.snapshot { Ecran(e, g) }
    }

    /** Les retouches d'un thème de départ : la copie (« Igor (copie) »), la retouche à enregistrer. */
    @Test fun retoucheDepart() {
        val g = siteJoue()
        val e = etatAvecThemes(g)
        e.themes.ouvre("depart:igor")
        e.themes.retouche { choisir("major"); poseCouleur("major", "#E2A94A") }
        e.panneaux.ouvre(Panneau.THEME)
        paparazzi.snapshot { Ecran(e, g) }
    }
}

class MesThemesTelephoneShots : CapturesMesThemes(DeviceConfig.PIXEL_5)

/** L'écran déporté sur l'autoradio 1024 × 600 (les panneaux à largeur de téléphone). */
class MesThemes1024Shots : CapturesMesThemes(DeviceConfig.NEXUS_7.copy(
    screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
))
