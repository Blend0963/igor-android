package work.igor.telephone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density as Dpi
import org.junit.Rule
import org.junit.Test
import work.igor.theme.fondIgor

/**
 * La VRAIE barre du bas, assemblée comme sur le tableau (la pilule, « Téléphone », les réglages) : photographiée
 * seule, la pilule n'avait pas montré que son micro et les « ⋯ » étaient dessinés au même endroit.
 */
class BarreDuTableauShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1024, screenHeight = 1000, xdpi = 160, ydpi = 160, density = Dpi.MEDIUM))

    @Composable private fun Barre(largeur: Int, police: Float = 1f, telephone: Boolean = false) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, police)) {
            Box(Modifier.width(largeur.dp)) { BarreDuTableau(onAsk = {}, onReglages = {}, onTelephone = if (telephone) ({}) else null) }
        }
    }

    /** Un téléphone de 360 et de 412, le pliant ouvert (790), puis une grande police. */
    @Test fun telephones() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor().padding(8.dp)) {
            Barre(360); Barre(412); Barre(790); Barre(360, police = 2f); Barre(412, police = 1.5f)
        }
    }

    /** Le haut de l'accueil et son bouton de la carte (croquis 182) : 360, un long bonjour, une grande police. */
    @Test fun accueilCarte() = paparazzi.snapshot {
        val court = work.igor.commun.Welcome("mercredi 23 décembre · 11:37", "Bonjour.", "Pas de lumières allumées, le volet est fermé. 21,8° dedans, 7° dehors.", null, "21,8°", "45 %", emptyList(), emptyList(), emptyList())
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().fondIgor()) {
            for ((w, police) in listOf(court to 1f, court.copy(greeting = "Bon après-midi, Marie-Camille.") to 1f, court.copy(greeting = "Bon après-midi, Camille.") to 1.6f)) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, police)) {
                    Box(Modifier.width(340.dp).padding(14.dp)) { HomeHead(w, Maquette.env.copy(onExplorer = {}, onBourse = null)) }
                }
            }
        }
    }

    /** « Téléphone » (l'autoradio) : en entier à 1024, réduit à son icône quand la place manque. */
    @Test fun autoradio() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().fondIgor()) {
            Barre(1024, telephone = true); Barre(1024, police = 2f, telephone = true); Barre(600, telephone = true)
            Barre(412, telephone = true); Barre(360, telephone = true); Barre(360, police = 2f, telephone = true)
        }
    }
}
