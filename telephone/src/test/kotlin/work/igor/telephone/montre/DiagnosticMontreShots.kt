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
    // Croquis 145 : une capture par étape de la synchronisation (les valeurs sont inventées).
    private val heure = 3_600_000L
    private fun etape(e: EtatMontre, eco: Boolean = false) = paparazzi.snapshot { Cadre { DiagnosticMontreVue(diagnostic, e, {}, {}, m.h, eco) } }
    private val aJour = enCharge.copy(installee = true, liee = true, derniereSynchro = m.h - 10 * 60_000, fichiersConnect = 0,
        file = work.igor.commun.montre.EtatFileMontre(0, 0, m.h - 60_000, null))
    @Test fun etapeAJour() = etape(aJour)
    @Test fun etapeIgorNonLie() = etape(aJour.copy(liee = false), eco = true)
    @Test fun etapeSansSynchro() = etape(aJour.copy(derniereSynchro = m.h - 3 * heure))
    @Test fun etapeFichiersChezConnect() = etape(aJour.copy(fichiersConnect = 4))
    @Test fun etapeEnvoiEnEchec() = etape(aJour.copy(file = work.igor.commun.montre.EtatFileMontre(3, 0, m.h - 2 * heure, work.igor.commun.montre.ArretMontre.HorsLigne)))
    @Test fun etapeMontreAbsente() = etape(EtatMontre())

    @Test fun reglagesEnCharge() = paparazzi.snapshot {
        Cadre { MontreReglagesVue(enCharge, ReglagesMontre(), m.site, m.h, m.zone, ActionsMontre(onDiagnostic = {})) }
    }
}
