package work.igor.telephone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import work.igor.theme.verreEntreDeux
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.coeur.Interrupteur
import work.igor.telephone.montre.OngletsSante
import work.igor.theme.fondIgor

/**
 * Croquis 176 : les mouvements branchés, vus sans horloge (une image fixe ne montre pas un mouvement). Chaque pièce est
 * dessinée au DÉBUT puis au MILIEU de sa course, à la place exacte que lui donne l'animation à cet instant.
 */
class MouvementShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 700))
    private val titres = listOf("Aujourd'hui", "Sommeil", "Semaine")

    /** La pastille du sélecteur glisse d'« Aujourd'hui » vers « Sommeil » : au départ, à mi-course, arrivée. */
    @Test fun selecteurQuiGlisse() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            OngletsSante(titres, 0, position = 0f) {}
            OngletsSante(titres, 1, position = 0.5f) {}
            OngletsSante(titres, 1, position = 1f) {}
        }
    }

    /** La bille de l'interrupteur roule dans son creux et s'allume en arrivant : à l'arrêt, à mi-course, en marche. */
    @Test fun interrupteurQuiRoule() = paparazzi.snapshot {
        Row(Modifier.fillMaxSize().fondIgor().padding(32.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Interrupteur(false, course = 0f)
            Interrupteur(true, course = 0.5f)
            Interrupteur(true, course = 1f)
        }
    }

    /** La tuile qui devient du verre (220 ms, à la confirmation de la maison) : en relief, à mi-fondu, en verre. */
    @Test fun tuileQuiDevientVerre() = paparazzi.snapshot {
        Row(Modifier.fillMaxSize().fondIgor().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            for (part in listOf(0f, 0.5f, 1f)) androidx.compose.foundation.layout.Box(
                Modifier.weight(1f).height(96.dp).then(Modifier.verreEntreDeux(20.dp, IgorColors.ambre, part)),
            )
        }
    }

    /** Le bouton plein sous le doigt : au repos, puis enfoncé (il rétrécit et sa lueur s'éteint presque). */
    @Test fun boutonPleinEnfonce() = paparazzi.snapshot {
        Row(Modifier.fillMaxSize().fondIgor().padding(40.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            for (echelle in listOf(1f, work.igor.commun.theme.Mouvement.ENFONCE)) androidx.compose.foundation.layout.Box(
                Modifier.width(130.dp).height(48.dp).graphicsLayer { scaleX = echelle; scaleY = echelle }
                    .then(with(work.igor.telephone.coeur.PleinPourCapture) { Modifier.pleinFige(24.dp, work.igor.commun.theme.Mouvement.partEnfoncee(echelle)) }),
            )
        }
    }
}
