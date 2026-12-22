package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness

/** The wall's tablet, landscape: 2000×1200 at 240 dpi (1333×800 dp), as TabletteShots. */
private val TABLET = DeviceConfig.NEXUS_7.copy(
    screenWidth = 2000, screenHeight = 1200, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)

/** La tablette sans jaune (cartes-apk.md, point 4) : ni ligne d'état ni avis, un point discret quand la maison n'est pas en direct. */
class TabletteCalmeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLET))

    /** Pas en direct, et un refus qui vient d'arriver : aucun texte, seulement le point en haut à gauche. */
    @Test fun pasEnDirect() = paparazzi.snapshot {
        BoardView(Maquette.board, "commandes", {}, Maquette.env.copy(tablet = true), Freshness.Lost,
            notice = "Ce téléphone n'a pas le droit de le faire.", showTabs = false, fill = true, quiet = true, tablette = true, now = Maquette.evening)
    }

    /** Une vue de cartes pas encore dessinées : « À venir », jamais « Ouvrir sur le site ». */
    @Test fun sansLienVersLeSite() = paparazzi.snapshot {
        BoardView(Maquette.board, "reseau", {}, Maquette.env.copy(tablet = true), Freshness.Reading, showTabs = false, fill = true, quiet = true, tablette = true, now = Maquette.evening)
    }
}
