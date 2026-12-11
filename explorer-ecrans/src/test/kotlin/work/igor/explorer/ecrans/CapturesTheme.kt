package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PoliceCarte
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.ThemeCarte
import work.igor.explorer.ecrans.panneaux.VueCalques
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.SelecteurThemePerso
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.SelecteurTheme

/** Le choix d'un thème de carte (croquis 75), côté application : les captures (l'éditeur est retiré). */
private fun lire(s: String) = ThemeCartePerso.verifier(Json.parseToJsonElement(s)).first

private fun igor(nom: String, trace: String = "#6CC4F5", earth: String = "#1f3a3d") = lire(
    """
    {"v":1,"nom":"$nom","base":"igor","variantes":{
      "nuit":{"couleurs":{"bg":"#131211","earth":"$earth","water":"#2a2f66","park":"#1e5049","major":"#8c90c2","minor":"#55575f","city":"#e2e4ff",
               "cityhalo":"#11122a","wlabel":"#9fb6d8","glabel":"#8fb59a","halo":"#11122a","trace":"$trace","trace_case":"#0c1733","position":"#E0372F","radar":"#e2a94a"},
              "tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0,"nom_ville":22.0},"polices":{}},
      "jour":{"couleurs":{"bg":"#a9c6a2","earth":"#a9c6a2","water":"#3fb2d6","park":"#7fbf73","major":"#ffffff","minor":"#e8e4da","city":"#20303f",
               "cityhalo":"#ffffff","wlabel":"#2a5a86","glabel":"#3c6a48","halo":"#ffffff","trace":"#1c6fb0","trace_case":"#ffffff","position":"#c21f17","radar":"#b07a1a"},
              "tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0,"nom_ville":22.0},"polices":{}}}}
    """.trimIndent(),
)

private fun standard() = lire(
    """
    {"v":1,"nom":"Mapbox Standard","base":"standard","variantes":{
      "nuit":{"standard":{"lightPreset":"night","theme":"default","colorRoads":"#8c90c2","colorWater":"#2a2f66","colorGreenspace":"#1e5049"},
              "igor":{"couleurs":{"trace":"#6CC4F5","position":"#E0372F","radar":"#e2a94a"},"tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0}}},
      "jour":{"standard":{"lightPreset":"day","theme":"default","colorRoads":"#dddddd","colorWater":"#3fb2d6","colorGreenspace":"#7fbf73"},
              "igor":{"couleurs":{"trace":"#1c6fb0","position":"#c21f17","radar":"#b07a1a"},"tailles":{"trace_px":7.0,"position_px":22.0,"radar_px":13.0}}}}}
    """.trimIndent(),
)

/** Un thème « illisible en roulant » : le tracé se confond avec le fond. */
private fun durALire() = igor("Trop discret", trace = "#1f3a3d")

private val DEFAUTS = listOf(
    Triple("depart:igor", "la palette d'Explorer", igor("Igor")),
    Triple("depart:sobre", "sobre, peu de couleurs", igor("Sobre", trace = "#5CC28F", earth = "#15110e")),
    Triple("depart:contraste", "contraste de nuit", igor("Contraste de nuit", trace = "#E2A94A")),
    Triple("depart:standard", "le fond Mapbox", standard()),
)
private val MIENS = listOf(Triple("mien:x", "le vôtre", durALire()))

private fun vignettes(sansStandard: Boolean = false) =
    SelecteurThemePerso.vignettes(DEFAUTS, MIENS, sansStandard = sansStandard)

/** Le téléphone (Pixel 5) : le sélecteur (les retouches sont retirées). */
class ThemeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test fun selecteur() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) { SelecteurTheme(vignettes(), "depart:igor", Modifier.fillMaxSize()) }
    }
}

/** L'autoradio 1024 × 600 : il CHOISIT seulement (grandes tuiles, sans Standard). */
class ThemeAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun selecteur() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) { SelecteurTheme(vignettes(sansStandard = true), "depart:igor", Modifier.fillMaxSize()) }
    }
}

/** L'autoradio 1280 × 720 (le cas le plus serré) : le sélecteur, sans Standard. */
class ThemeAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun selecteur() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) { SelecteurTheme(vignettes(sansStandard = true), "depart:igor", Modifier.fillMaxSize()) }
    }
}

/** Le panneau Calques seul, pour les thèmes Lagune et Ardoise : [largeur] en dp (le panneau a une largeur de téléphone). */
private fun calques(r: ReglagesCarte, largeur: Int? = null): @androidx.compose.runtime.Composable () -> Unit = {
    Box(Modifier.fillMaxSize().background(Couleurs.fond).verticalScroll(rememberScrollState()).padding(14.dp)) {
        Column(if (largeur != null) Modifier.width(largeur.dp) else Modifier) { VueCalques(r, {}, {}, { _, _ -> }) }
    }
}

/** Calques sur Lagune : trois puces d'éclairage et la police de la carte ; tout le panneau sur Igor, rien de tout cela. */
class CalquesLagunePhoneShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test fun `calques lagune`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.LAGUNE, eclairage = Eclairage.JOUR))() }
    @Test fun `calques lagune aube heritee`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.LAGUNE, eclairage = Eclairage.AUBE))() }
    @Test fun `calques ardoise barlow`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.ARDOISE, eclairage = Eclairage.NUIT, police = PoliceCarte.BARLOW))() }
    @Test fun `calques igor`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.IGOR))() }
    @Test fun `calques mapbox`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.MAPBOX, eclairage = Eclairage.CREPUSCULE))() }
}

/** Calques sur Lagune, autoradio 1280 × 720 (le cas le plus serré). */
class CalquesLagune1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun `calques lagune`() = paparazzi.snapshot { calques(ReglagesCarte(ThemeCarte.LAGUNE, eclairage = Eclairage.AUTO), largeur = 400)() }
}
