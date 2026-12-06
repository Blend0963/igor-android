package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.RetoucheThemePerso
import work.igor.commun.explorer.SelecteurThemePerso
import work.igor.commun.explorer.ThemeCartePerso
import work.igor.explorer.ecrans.ui.CoucheRetouche
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.LigneLisibilite
import work.igor.explorer.ecrans.ui.RetoucheTheme
import work.igor.explorer.ecrans.ui.SelecteurTheme

/** Le choix et les retouches d'un thème de carte (croquis 75), côté application : les captures. */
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

/** Les noms et bornes des couches qu'on retouche sur le téléphone fermé. */
private val NOMS = mapOf(
    "trace" to "Tracé d'Igor", "position" to "Position", "radar" to "Radars", "major" to "Grands axes",
    "minor" to "Petites rues", "water" to "Eau", "earth" to "Sol", "city" to "Noms de ville",
)
private val BORNES = mapOf(
    "trace" to (2.0 to 14.0), "position" to (8.0 to 34.0), "radar" to (6.0 to 22.0), "city" to (10.0 to 30.0),
)

private fun couches(e: RetoucheThemePerso) = SelecteurThemePerso.RETOUCHES.map { k ->
    val b = BORNES[k]
    CoucheRetouche(
        key = k, nom = NOMS[k] ?: k, couleur = e.couleur(k), verrou = e.verrou(k),
        taille = e.taille(k), tailleMin = b?.first ?: 0.0, tailleMax = b?.second ?: 1.0,
    )
}

@Composable
private fun EcranRetouche(e: RetoucheThemePerso, modifier: Modifier = Modifier.fillMaxSize()) {
    val ctl = e.controle()
    Box(modifier.background(Couleurs.fond)) {
        RetoucheTheme(
            nom = e.theme.nom, variante = e.variante, couches = couches(e), choisie = e.choisie,
            controleMot = ctl.mot, controleNiveau = ctl.niveau,
            controles = ctl.controles.map { LigneLisibilite(it.nom, it.niveau) },
            peutAnnuler = e.peutAnnuler, modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Le téléphone (Pixel 5) : le sélecteur, puis les retouches. */
class ThemeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Test fun selecteur() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) { SelecteurTheme(vignettes(), "depart:igor", Modifier.fillMaxSize()) }
    }

    @Test fun retouche() = paparazzi.snapshot {
        val e = RetoucheThemePerso(igor("Igor"), estDepart = true); e.choisir("trace")
        EcranRetouche(e)
    }

    @Test fun retoucheAvertit() = paparazzi.snapshot {
        val e = RetoucheThemePerso(durALire()); e.choisir("trace")
        EcranRetouche(e)
    }

    /** Base Standard : les couches du fond sont verrouillées (cadenas), on ne retouche que l'overlay. */
    @Test fun retoucheStandard() = paparazzi.snapshot {
        val e = RetoucheThemePerso(standard(), estDepart = true); e.choisir("major")
        EcranRetouche(e)
    }
}

/** Le Pixel Fold ouvert : l'éditeur plus large (le sélecteur et les retouches côte à côte). */
class ThemeFoldShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 1600, screenHeight = 1440, xdpi = 360, ydpi = 360, density = Density.XHIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun editeur() = paparazzi.snapshot {
        val e = RetoucheThemePerso(igor("Igor"), estDepart = true); e.choisir("major")
        Row(Modifier.fillMaxSize().background(Couleurs.fond)) {
            SelecteurTheme(vignettes(), "depart:igor", Modifier.weight(1f).fillMaxHeight())
            EcranRetouche(e, Modifier.width(700.dp).fillMaxHeight())
        }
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
