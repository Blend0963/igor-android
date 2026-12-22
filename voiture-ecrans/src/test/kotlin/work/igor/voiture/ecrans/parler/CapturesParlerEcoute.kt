package work.igor.voiture.ecrans.parler

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test

/**
 * L'écran RÉEL « Parler à Igor » de l'autoradio ([EcranParler], celui que ParlerAutoradio montre sur le micro) en
 * écoute, avec l'œil à paupière du croquis 74 (2.1) : la voix porte (la pupille au-delà du cercle du seuil), puis
 * « trop faible » (cercle et texte ambre). Mouvements réduits : la paupière est posée grande ouverte (une capture ne
 * fait pas avancer l'horloge de l'ouverture ; les instants de l'ouverture sont dans CapturesPaupiere).
 */
abstract class CapturesParlerEcoute(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private fun micro(niveau: Float, seuil: Float, faible: Boolean = false) =
        LectureMicro(niveau = niveau, seuil = seuil, faible = faible, entendu = niveau > 0f, verdict = Verdict.Continue, tick = 5)

    @Test fun ecouteVoixPorte() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Ecoute(micro(0.72f, 0.4f), "quel temps fera-t-il demain"), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    /** Demande 13 : une longue phrase qui s'écrit en direct ; deux lignes au plus, la fin lisible. */
    @Test fun ecoutePhraseLongue() = paparazzi.snapshot {
        ZoneParlerSeule(
            EtatParler.Ecoute(micro(0.6f, 0.4f), "rappelle-moi demain matin d'appeler le garage pour la révision de la voiture et de passer prendre le pain en rentrant du travail"),
            "17:54", onArreter = {}, mouvementsReduits = true,
        )
    }

    @Test fun ecouteDiagnostic() = paparazzi.snapshot {
        ZoneParlerSeule(
            EtatParler.Ecoute(micro(0.3f, 0.24f), diagnostic = EssaiMicro.diagnostic(EssaiMicro.MIC, 87, 240, 6.0, listOf(EssaiMicro.VOICE_COMMUNICATION to "muet"))),
            "17:54", onArreter = {}, mouvementsReduits = true,
        )
    }

    @Test fun ecouteTropFaible() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Ecoute(micro(0.22f, 0.45f, faible = true)), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    /** Croquis 158, A : de la musique jouait ; « Envoyer » prêt (une phrase entendue). */
    @Test fun ecouteEnvoyerMusique() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Ecoute(micro(0.6f, 0.4f), "Trouve-moi une station essence sur la route"), "17:54", onArreter = {}, mouvementsReduits = true, musiqueJouait = true)
    }

    /** Croquis 158, A : rien entendu encore, « Envoyer » pâle. */
    @Test fun ecouteRienEncore() = paparazzi.snapshot {
        ZoneParlerSeule(EtatParler.Ecoute(LectureMicro.REPOS), "17:54", onArreter = {}, mouvementsReduits = true)
    }
}

private fun gabaritParler(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class ParlerEcoute1024Shots : CapturesParlerEcoute(gabaritParler(1024, 600, 160, Density.MEDIUM))
class ParlerEcoute1280Shots : CapturesParlerEcoute(gabaritParler(1280, 720, 240, Density.HIGH))
