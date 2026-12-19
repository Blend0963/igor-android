package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.ReglagesMontre
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.FichierMontre

/** « Diagnostic de la montre » et l'état « en charge » dans les réglages : des valeurs inventées, aucune donnée réelle. */
class DiagnosticMontreShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val m = MaquetteMontre

    private val diagnostic = Diagnostic(
        protocole = 2,
        capacites = listOf("CONNECTIQ_HTTP", "CONNECT_MOBILE_FIT_LINK", "COURSE_DOWNLOAD", "DEVICE_INITIATES_SYNC", "GNCS", "SYNC", "WEATHER_CONDITIONS"),
        fichiers = listOf(
            FichierMontre(128, 4, 48_212), FichierMontre(128, 32, 6_410), FichierMontre(128, 44, 1_204, archive = true),
            FichierMontre(128, 49, 3_390), FichierMontre(128, 68, 2_048), FichierMontre(255, 245, 512),
        ),
        agps = listOf("/agps/donnees-satellites.ept"),
    )
    private val enCharge = m.appairee.copy(enCharge = true, micrologiciel = "15.20")

    @Test fun diagnostic() = paparazzi.snapshot { Cadre { DiagnosticMontreVue(diagnostic, enCharge, {}, {}) } }
    @Test fun diagnosticVide() = paparazzi.snapshot { Cadre { DiagnosticMontreVue(null, m.aPreparer, {}, {}) } }
    @Test fun reglagesEnCharge() = paparazzi.snapshot {
        Cadre { MontreReglagesVue(enCharge, ReglagesMontre(), m.site, m.h, m.zone, ActionsMontre(onDiagnostic = {})) }
    }
}
