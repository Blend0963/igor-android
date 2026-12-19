package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.ReglagesMontre
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.CheminAgps
import work.igor.connect.contrat.ResultatAgps

/** « Données satellites (AGPS) » : chemins et dates inventés. */
class AgpsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val t = 1_796_500_000_000L
    private val h = 3_600_000L
    private val etat = AgpsEtat(listOf(
        CheminAgps("/ephemeris/cpe/sony/lle-7day.bin", demande = t - h, resultat = ResultatAgps.SERVI, taille = 61_440,
            recu = t - 2 * 24 * h, date = t - 2 * 24 * h, servi = t - h),
        CheminAgps("/rxnetworks/rto/7day.gz", demande = t - 2 * h, resultat = ResultatAgps.TROP_VIEUX, taille = 40_000, date = t - 9 * 24 * h),
        CheminAgps("/ephemeris/cpe", demande = t - 3 * h, resultat = ResultatAgps.ABSENT, refus = ResultatAgps.FORMAT),
        CheminAgps("/ephemeris/v2/cpe", demande = t - 5 * h, resultat = ResultatAgps.ABSENT),
    ))

    @Test fun aucunChemin() = paparazzi.snapshot { Cadre { AgpsVue(emptyList(), null, ActionsAgps()) } }
    @Test fun chemins() = paparazzi.snapshot { Cadre { AgpsVue(AgpsRegles.lignes(etat, t), null, ActionsAgps()) } }
    @Test fun message() = paparazzi.snapshot {
        Cadre { AgpsVue(AgpsRegles.lignes(etat, t).take(1), "Igor Connect ne répond pas : ouvrez-la une fois, puis recommencez.", ActionsAgps()) }
    }
}

/** Le bouton, dans les réglages de la montre (la page entière). */
class AgpsReglagesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 7000)))

    @Test fun boutonDansLesReglages() = paparazzi.snapshot {
        Cadre { MontreReglagesVue(MaquetteMontre.appairee, ReglagesMontre(), MaquetteMontre.site, MaquetteMontre.h, MaquetteMontre.zone, ActionsMontre(onImporter = {}, onAgps = {})) }
    }
}
