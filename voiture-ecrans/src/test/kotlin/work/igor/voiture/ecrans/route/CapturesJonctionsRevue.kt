package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.VirageTrame
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.JonctionModele

/*
 * Revue du 20 décembre 2026 : chaque grande vue de jonction (les 13 modèles), à la taille réelle de la vue du milieu
 * de l'écran Route (sans la frise), deux par planche.
 */
abstract class CapturesJonctionsRevue(config: DeviceConfig, private val l: Int, private val h: Int) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private fun v(picto: String, texte: String) = VirageTrame(picto, 0, texte)

    @Composable
    private fun Cadre(titre: String, j: JonctionTrame, virage: VirageTrame) {
        Column {
            Texte(titre, 12, Couleurs.sourd, lignes = 1)
            Box(Modifier.width(l.dp).height(h.dp).clip(RoundedCornerShape(16.dp))) { CadreJonction(JonctionModele.vue(j, j.m.toDouble(), virage.copy(m = j.m))) }
        }
    }

    private fun paire(a: Triple<String, JonctionTrame, VirageTrame>, b: Triple<String, JonctionTrame, VirageTrame>) = paparazzi.snapshot {
        Planche { Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Cadre(a.first, a.second, a.third); Cadre(b.first, b.second, b.third) } }
    }

    @Test fun a01_sortieDroite() = paire(
        Triple("sortie à droite, 2 voies", JonctionTrame("sortie_droite", 400, cote = "d", voies = 3, voiesSortie = 1, codeVoies = "s,s,r*r", sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire", route = listOf("A 99")), v("arrow-right-top", "Sortie 17")),
        Triple("sortie à droite, 2 voies de sortie", JonctionTrame("sortie_droite", 400, cote = "d", voies = 5, voiesSortie = 2, codeVoies = "s,s,s,r*r,r*r", sortieNumero = "8", vers = "Valombre"), v("arrow-right-top", "Sortie 8")),
    )
    @Test fun a02_sortieGaucheEchangeur() = paire(
        Triple("sortie à gauche", JonctionTrame("sortie_gauche", 400, cote = "g", voies = 4, voiesSortie = 1, codeVoies = "l*l,s,s,s", sortieNumero = "4", vers = "Valombre"), v("arrow-left-top", "Sortie 4")),
        Triple("échangeur", JonctionTrame("echangeur", 400, cote = "d", voies = 4, voiesSortie = 2, codeVoies = "s,s,sr*r,r*r", sortieNumero = "8"), v("arrow-right-top", "Échangeur")),
    )
    @Test fun a03_bifurcation() = paire(
        Triple("bifurcation, à gauche", JonctionTrame("bifurcation", 400, cote = "g", voies = 4, codeVoies = "s*s,s*s,s,s"), v("arrow-left-top", "Gardez la gauche")),
        Triple("bifurcation, à droite", JonctionTrame("bifurcation", 400, cote = "d", voies = 4, codeVoies = "s,s,s*s,s*s"), v("arrow-right-top", "Gardez la droite")),
    )
    @Test fun a04_insertionFinDeVoie() = paire(
        Triple("insertion", JonctionTrame("insertion", 300, voies = 3), v("arrow-top-left", "Insérez-vous")),
        Triple("fin de voie", JonctionTrame("fin_de_voie", 300, voies = 3), v("arrow-top-left", "Fin de voie")),
    )
    @Test fun a05_peageDemiTour() = paire(
        Triple("péage", JonctionTrame("peage", 300), v("arrow-up", "Péage")),
        Triple("demi-tour", JonctionTrame("demi_tour", 150), v("arrow-u-left-top", "Faites demi-tour")),
    )
    @Test fun a06_carrefour() = paire(
        Triple("carrefour, à gauche", JonctionTrame("carrefour", 150, angle = -90), v("arrow-left-top", "Tournez à gauche")),
        Triple("carrefour, à droite", JonctionTrame("carrefour", 150, angle = 90), v("arrow-right-top", "Tournez à droite")),
    )
    @Test fun a07_carrefourBras() = paire(
        Triple("carrefour à 5 branches, léger à droite", JonctionTrame("carrefour", 150, angle = 45, bras = listOf(-90, -45, 0, 45, 90)), v("arrow-top-right", "Légèrement à droite")),
        Triple("carrefour, fort à gauche", JonctionTrame("carrefour", 150, angle = -135, bras = listOf(-135, -60, 0, 90)), v("arrow-left-bottom", "Fort à gauche")),
    )
    @Test fun a08_t() = paire(
        Triple("T, à gauche", JonctionTrame("t", 150, angle = -90), v("arrow-left-top", "Tournez à gauche")),
        Triple("T, à droite", JonctionTrame("t", 150, angle = 90), v("arrow-right-top", "Tournez à droite")),
    )
    @Test fun a09_patteOie() = paire(
        Triple("patte d'oie, à droite", JonctionTrame("patte_oie", 150, cote = "d", angle = 30), v("arrow-top-right", "Serrez à droite")),
        Triple("patte d'oie, à gauche", JonctionTrame("patte_oie", 150, cote = "g", angle = -30), v("arrow-top-left", "Serrez à gauche")),
    )
    @Test fun a10_rondPoint() = paire(
        Triple("rond-point 4 branches, 1re sortie", JonctionTrame("rond_point", 120, cote = "d", branches = 4, sortie = 1), v("rotate-right", "1re sortie")),
        Triple("rond-point 4 branches, 2e sortie", JonctionTrame("rond_point", 120, cote = "d", branches = 4, sortie = 2), v("rotate-right", "2e sortie")),
    )
    @Test fun a11_rondPointLoin() = paire(
        Triple("rond-point 5 branches, 3e sortie", JonctionTrame("rond_point", 120, cote = "d", branches = 5, sortie = 3), v("rotate-left", "3e sortie")),
        Triple("rond-point 4 branches, 4e sortie (demi-tour)", JonctionTrame("rond_point", 120, cote = "d", branches = 4, sortie = 4), v("rotate-left", "4e sortie")),
    )
    @Test fun a12_preselection() = paire(
        Triple("présélection, à gauche", JonctionTrame("preselection", 200, angle = -90, codeVoies = "l*l,s,r"), v("arrow-left-top", "Tournez à gauche")),
        Triple("présélection, à droite", JonctionTrame("preselection", 200, angle = 90, codeVoies = "l,s,s,sr*r"), v("arrow-right-top", "Tournez à droite")),
    )
    @Test fun a13_carrefourReel() = paire(
        Triple("carrefour réel, à gauche à -75°", JonctionTrame("carrefour", 150, angle = -75), v("arrow-left-top", "Tournez à gauche")),
        Triple("carrefour réel, à droite à 110°", JonctionTrame("carrefour", 150, angle = 110), v("arrow-right-top", "Tournez à droite")),
    )
    @Test fun a14_carrefourReel2() = paire(
        Triple("carrefour réel, à droite à 70°", JonctionTrame("carrefour", 150, angle = 70), v("arrow-right-top", "Tournez à droite")),
        Triple("carrefour réel, à gauche à -120°", JonctionTrame("carrefour", 150, angle = -120), v("arrow-left-top", "Tournez à gauche")),
    )
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

/** 1024 × 600 : la vue du milieu fait environ 478 × 446 dp ; deux côte à côte, un peu réduites en hauteur pour le titre. */
class JonctionsRevue1024 : CapturesJonctionsRevue(gabarit(1024, 600, 160, Density.MEDIUM), 496, 420)
/** 1280 × 720 (853 × 480 dp) : la vue du milieu fait environ 307 × 326 dp. */
class JonctionsRevue1280 : CapturesJonctionsRevue(gabarit(1280, 720, 240, Density.HIGH), 307, 326)
