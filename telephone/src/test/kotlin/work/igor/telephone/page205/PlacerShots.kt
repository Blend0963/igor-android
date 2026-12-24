package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.maquette.Placable
import work.igor.telephone.Pliant
import work.igor.telephone.maquette.LocalPlacables
import work.igor.theme.LocalFondPose
import work.igor.theme.SocleIgor
import androidx.compose.foundation.layout.BoxWithConstraints

/** « Placer » (croquis 208) sur la maison inventée. */
internal object PlacerEssai {
    val liste = MaquetteEssai.prete.geometrie.plan.places.keys.map { Placable(it, mapOf("light.light_1" to "Séjour", "light.light_2" to "Bureau", "light.light_3" to "Entrée")[it] ?: it.substringAfter('.')) } + Placable("light.veilleuse", "Veilleuse")

    @Composable fun Maison() = CompositionLocalProvider(LocalPlacables provides liste) { MaisonEssai.Vue("commandes") }
    @Composable fun Vue(prepare: EtatPlacer.() -> Unit = {}) = SocleIgor {
        val l = remember { LueurSocle(LueurMaison.lis(MaisonEssai.env.states.values, true).de(work.igor.commun.ecran.RolePage.MAISON)) }
        Box(Modifier.fillMaxSize().fondSocle(l)) {
            CompositionLocalProvider(LocalFondPose provides true, LocalPlacables provides liste) {
                MaquetteEssai.Avec { BoxWithConstraints { AuxMesures(maxWidth, maxHeight) { EcranPlacer(remember { EtatPlacer(MaquetteEssai.prete, "r").apply(prepare) }, MaisonEssai.env) {} } } }
            }
        }
    }
}

class PlacerShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun maison() = paparazzi.snapshot { PlacerEssai.Maison() }
    @Test fun entree() = paparazzi.snapshot { PlacerEssai.Vue() }
    @Test fun tenue() = paparazzi.snapshot { PlacerEssai.Vue { prend("light.veilleuse", duBac = true); mene(640f, 1130f) } }
    @Test fun dehors() = paparazzi.snapshot { PlacerEssai.Vue { prend("light.light_2"); mene(700f, 1500f) } }
    @Test fun choisie() = paparazzi.snapshot { PlacerEssai.Vue { touche("light.light_1"); hauteur("light.light_1", 165f) } }
    @Test fun meubles() = paparazzi.snapshot { PlacerEssai.Vue { outil(true); prendMeuble(2); tourne(); prete.ombres(plan) } }
}

class PlacerDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun maisonDeplie() = paparazzi.snapshot { PlacerEssai.Maison() }
    @Test fun entreeDeplie() = paparazzi.snapshot { PlacerEssai.Vue() }
    @Test fun meublesDeplie() = paparazzi.snapshot { PlacerEssai.Vue { outil(true); prendMeuble(2) } }
}
