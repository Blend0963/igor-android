package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.ReglagesMontre
import work.igor.telephone.RetourMurVue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** M2 : les options de la montre (la maison au poignet), « Trouver le téléphone », le retour sur le mur. Valeurs inventées. */
class PoignetShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 5600)))
    private val m = MaquetteMontre
    private val tuiles = listOf(TuileChoix("light.salon", "Salon"), TuileChoix("light.cuisine", "Cuisine"), TuileChoix("cover.volet", "Volet du bureau"),
        TuileChoix("scene.soir", "Soirée"), TuileChoix("switch.cafe", "Cafetière"), TuileChoix("fan.chambre", "Ventilateur"), TuileChoix("light.entree", "Entrée"))

    @Test fun reglagesMaisonAuPoignet() = paparazzi.snapshot {
        Cadre {
            MontreReglagesVue(m.appairee, ReglagesMontre(maisonPoignet = true, maisonTuiles = listOf("light.salon", "cover.volet", "scene.soir")),
                m.site.copy(murRetour = true), m.h, m.zone, ActionsMontre(), null, tuiles)
        }
    }
}

class PoignetEcransShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun trouverLeTelephone() = paparazzi.snapshot { TrouverVue {} }

    /** « Retrouver mon téléphone » depuis l'ordinateur : le même écran, les mots d'Igor et « Je l'ai ». */
    @Test fun igorFaitSonner() = paparazzi.snapshot { TrouverVue(work.igor.commun.CauseSonnerie.IGOR) {} }
}

class RetourMurShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.NEXUS_10))

    // Une boucle inventée, quelque part dans les Alpes.
    private val boucle = (0..120).map { i ->
        val a = i / 120.0 * 2 * PI
        PointGeo(45.2 + 0.01 * sin(a) + 0.003 * sin(3 * a), 6.1 + 0.016 * cos(a))
    }

    @Test fun traceSeul() = paparazzi.snapshot { RetourMurVue(boucle) {} }
}
