package work.igor.voiture.ecrans.parler

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.coeur.BoutonPiece
import work.igor.commun.coeur.ChoixQuestion
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreBouton
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.Sorte

/** Les pièces d'Igor en roulant : une question (4 grands boutons) ; la musique (son ⚡ et une demande). */
abstract class CapturesParlerPieces(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    @Test fun question() = paparazzi.snapshot {
        val q = PieceIgor(
            "p0000000001", "question", Sorte.QUESTION, "Quelle lumière ?",
            ContenuPiece.Question("Quelle lumière ?", listOf("Salon", "Cuisine", "Chambre", "Toutes").map { ChoixQuestion(it) }, multiple = false),
        )
        ZoneParlerSeule(EtatParler.Repond("Quelle lumière voulez-vous éteindre ?", pieces = listOf(q)), "17:54", onArreter = {}, mouvementsReduits = true)
    }

    @Test fun musique() = paparazzi.snapshot {
        val m = PieceIgor(
            "p0000000002", "musique", Sorte.NATIVE, "Musique",
            ContenuPiece.Musique("Les Néons de minuit", "Clara Vesper", null, "Salon", enLecture = true),
            boutons = listOf(
                BoutonPiece("b1", "Pause", GenreBouton.ACTION, jeton = "A".repeat(22)),
                BoutonPiece("b2", "Morceau suivant", GenreBouton.DEMANDE, texte = "Passe au morceau suivant dans le salon."),
            ),
        )
        ZoneParlerSeule(EtatParler.Repond("Dans le salon, c'est Clara Vesper.", pieces = listOf(m)), "17:54", onArreter = {}, mouvementsReduits = true)
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class ParlerPieces1024Shots : CapturesParlerPieces(gabarit(1024, 600, 160, Density.MEDIUM))
class ParlerPieces1280Shots : CapturesParlerPieces(gabarit(1280, 720, 240, Density.HIGH))
