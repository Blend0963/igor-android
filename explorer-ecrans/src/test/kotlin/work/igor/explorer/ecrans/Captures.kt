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
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

private object Rien : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

@Composable
private fun Ecran(etat: ExplorerEtat, eclairage: Eclairage = Eclairage.NUIT, carte: CarteFactice = CarteFactice()) =
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        etat.carte.lumiereMontree(eclairage)
        EcranExplorer(etat, ContexteExplorer(null, carte, Rien)) { FondFactice(eclairage) }
    }

/** Le téléphone (Pixel 5, 393 × 851 dp, proche des 420 × 880 du croquis). */
class ExplorerShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Croquis 59, image 1 : la carte, la recherche, les boutons, la barre du bas. */
    @Test fun ecranPrincipal() = paparazzi.snapshot { Ecran(ExplorerEtat()) }

    /** Croquis 59, image 10 : de jour (le sol clair ; les panneaux restent sombres). */
    @Test fun ecranDeJour() = paparazzi.snapshot { Ecran(ExplorerEtat(), Eclairage.JOUR) }

    /** Croquis 59, image 7 : le panneau Calques (réglages par défaut). */
    @Test fun panneauCalques() = paparazzi.snapshot {
        Ecran(ExplorerEtat().also { it.panneaux.ouvre(Panneau.CALQUES) })
    }

    /** Calques : d'autres calques allumés, le relief compris (le temps d'une ouverture). */
    @Test fun panneauCalquesChoisi() = paparazzi.snapshot {
        val r = ReglagesCarte(setOf(Calque.SENTIERS, Calque.RELIEF, Calque.TRANSPORTS, Calque.SOUVENIRS), vue3d = false)
        Ecran(ExplorerEtat(r).also { it.panneaux.ouvre(Panneau.CALQUES) })
    }

    /** Croquis 162 : sous le calque Transports allumé, les puces des modes (métro et tram montrés, le reste caché). */
    @Test fun panneauCalquesModesTransport() = paparazzi.snapshot {
        val e = ExplorerEtat(ReglagesCarte(setOf(Calque.TRANSPORTS), vue3d = false))
        e.chercher.couche.modesTransport.value = setOf(work.igor.commun.explorer.ModeTransport.METRO, work.igor.commun.explorer.ModeTransport.TRAM)
        Ecran(e.also { it.panneaux.ouvre(Panneau.CALQUES) })
    }

    /** Un panneau à venir (la place est prête). */
    @Test fun panneauLieux() = paparazzi.snapshot { Ecran(ExplorerEtat().also { it.panneaux.ouvre(Panneau.LIEUX) }) }

    /** Croquis 59, image 8 : la place du mode trajet (socle). */
    @Test fun modeTrajet() = paparazzi.snapshot { Ecran(ExplorerEtat().also { it.passeEnMode(ModeExplorer.TRAJET); it.trajetEnCours.horsLigne.value = true }) }
}

/** L'autoradio, 1024 × 600 (160 dpi) : la même carte, la recherche et les panneaux à largeur de téléphone. */
class ExplorerAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun ecranPrincipal() = paparazzi.snapshot { Ecran(ExplorerEtat()) }
    /** Croquis 119 : de jour, le fondu en haut, en bas et à gauche sous la colonne. */
    @Test fun ecranDeJour() = paparazzi.snapshot { Ecran(ExplorerEtat(), Eclairage.JOUR) }
    @Test fun panneauCalques() = paparazzi.snapshot { Ecran(ExplorerEtat().also { it.panneaux.ouvre(Panneau.CALQUES) }) }
}

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le cas le plus serré). */
class ExplorerAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun panneauCalques() = paparazzi.snapshot { Ecran(ExplorerEtat().also { it.panneaux.ouvre(Panneau.CALQUES) }) }
    /** Croquis 119 : de jour et au crépuscule, les cases noires lisibles sur le fondu. */
    @Test fun ecranDeJour() = paparazzi.snapshot { Ecran(ExplorerEtat(), Eclairage.JOUR) }
    @Test fun ecranCrepuscule() = paparazzi.snapshot { Ecran(ExplorerEtat(), Eclairage.CREPUSCULE) }
}
