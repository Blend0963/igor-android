package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.parcours.PointsParcours
import work.igor.commun.montre.parcours.ResumeParcours
import kotlin.math.cos
import kotlin.math.sin

/** « Envoyer à la montre » : un tracé inventé (une boucle au hasard des Alpes), aucune donnée réelle. */
class EnvoiParcoursShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val boucle = PointsParcours(
        DoubleArray(300) { 45.2 + 0.01 * sin(it / 300.0 * 2 * Math.PI) + 0.002 * sin(it / 7.0) },
        DoubleArray(300) { 5.9 + 0.015 * cos(it / 300.0 * 2 * Math.PI) },
        DoubleArray(300) { Double.NaN },
    )
    private val apercu = EtatEnvoi.Apercu(ResumeParcours(14_200.0, 860.0, 860.0, 300), "Tour du lac Bla", true, 1,
        listOf(0..299), false, false, true, EnvoiParcours.dessin(boucle))

    @Test fun apercu() = paparazzi.snapshot { Cadre { EnvoiParcoursVue(apercu, ActionsEnvoi()) } }

    @Test fun proposeDesEtapes() = paparazzi.snapshot {
        Cadre {
            EnvoiParcoursVue(apercu.copy(resume = ResumeParcours(412_000.0, 18_400.0, 18_100.0, 45_000), traces = 3,
                etapes = listOf(0..15_000, 15_000..30_000, 30_000..44_999), choixEtapes = true, couper = true), ActionsEnvoi())
        }
    }

    @Test fun envoi() = paparazzi.snapshot { Cadre { EnvoiParcoursVue(EtatEnvoi.Envoi(40, 2, 3), ActionsEnvoi()) } }

    @Test fun refus() = paparazzi.snapshot {
        Cadre { EnvoiParcoursVue(EtatEnvoi.Refus(EnvoiParcours.texteRaison("coupure"), true), ActionsEnvoi()) }
    }
}
