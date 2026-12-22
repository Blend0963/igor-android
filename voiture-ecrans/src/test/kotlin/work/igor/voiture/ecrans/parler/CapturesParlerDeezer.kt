package work.igor.voiture.ecrans.parler

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test

/**
 * « C'est quoi cette chanson ? » reconnue, avec le numéro du morceau chez Deezer : l'écran RÉEL « Parler à Igor »
 * ([EcranParler]) montre « Ouvrir dans Deezer » (72 de haut, le texte seul, la palette d'Igor) à côté d'« Arrêter ».
 * Sans numéro, l'écran reste celui d'avant (CapturesDestinationVoix, Captures).
 */
abstract class CapturesParlerDeezer(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    @Test fun reponseDeezer() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Repond("C'est Le Phare, de Lune Rousse.", deezer = "3135556"), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    /** Croquis 101 : le morceau rangé dans les musiques reconnues, la puce « Enregistrée dans Reconnues » sous la réponse. */
    @Test fun reponseEnregistree() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Repond("C'est « Les Néons de minuit », de Clara Vesper.", deezer = "3135556", enregistree = true), "18:38", onArreter = {}, mouvementsReduits = true)
    }

    /** Un long titre : la réponse et la puce tiennent au-dessus des boutons. */
    @Test fun reponseEnregistreeLongue() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Repond("C'est « La très longue chanson du dimanche soir quand il pleut sur la ville », de l'Orchestre des Satellites Doux.", enregistree = true), "18:38", onArreter = {}, mouvementsReduits = true)
    }

    /** Le mode dégradé (le site injoignable) : la réponse de Mistral, et le petit signe dessous. */
    @Test fun reponseDegradee() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Repond("Minuteur lancé pour dix minutes. Je suis en mode dégradé : pas de maison pour l'instant.", degrade = true), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    /** Croquis 83, 1 : Igor écoute le morceau (le disque, l'arc des 10 s, l'égaliseur rouge). */
    @Test fun ecouteMorceau() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Musique(niveau = 0.7f, tick = 5), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    @Test fun chercheMorceau() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Musique(cherche = true), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    /** Le mode essai de « Musique entendue » : ce que le petit modèle entend, sous la jauge. */
    @Test fun ecouteEssai() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Ecoute(LectureMicro(0.5f, 0.3f, faible = false, entendu = true, verdict = Verdict.Continue, tick = 3), essai = "musique 85 % · parole 5 %"), "17:54", onArreter = {}, mouvementsReduits = true)
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class ParlerDeezer1024Shots : CapturesParlerDeezer(gabarit(1024, 600, 160, Density.MEDIUM))
class ParlerDeezer1280Shots : CapturesParlerDeezer(gabarit(1280, 720, 240, Density.HIGH))
