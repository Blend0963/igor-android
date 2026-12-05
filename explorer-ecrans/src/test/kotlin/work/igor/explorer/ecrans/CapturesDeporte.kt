package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Restant
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

private object RienDeporte : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

@Composable
private fun EcranD(etat: ExplorerEtat) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienDeporte)) { FondFactice(Eclairage.NUIT) }
}

/** Le téléphone sur le socle, un autoradio qui écoute, en plein guidage : tout ce que le guidage montrerait est là, dans l'état. */
private fun deporte(e: ExplorerEtat) = e.also {
    val maintenant = 1_796_312_220_000L
    e.trajetEnCours.maintenant = { maintenant }
    e.trajetEnCours.debut.value = maintenant - 18 * 60_000
    e.trajetEnCours.distanceM.value = 12_400.0
    e.carte.recoitPosition(PositionCarte(PointGeo(48.89, 2.24), 90.0, 47 / 3.6, 5.0, maintenant))
    e.passeEnMode(ModeExplorer.TRAJET)
    e.guidage.actif.value = true
    e.guidage.bandeau.value = Bandeau("arrow-right-top", "300 m", "Tournez à droite")
    e.guidage.restant.value = Restant(14_200.0, 1320.0, maintenant + 1_320_000, 6, null)
    e.guidage.message.value = "Péage · dans 1,8 km"
    e.guidage.autoradioEcoute.value = true
}

/** L'écran déporté « carte seule » (inventaire du 5 décembre 2026, § 3) : le téléphone (Pixel 5). */
class DeporteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** La carte suit la voiture : rien d'autre que la carte. */
    @Test fun carteSeule() = paparazzi.snapshot { EcranD(deporte(ExplorerEtat())) }
    /** La carte a été déplacée à la main : le seul bouton, « recentrer ». */
    @Test fun carteDeplacee() = paparazzi.snapshot { EcranD(deporte(ExplorerEtat()).also { it.carte.arreteSuivi() }) }
    /** Les itinéraires proposés : la feuille n'est pas montrée (c'est l'autoradio qui les propose), la carte seule. */
    @Test fun itinerairesProposes() = paparazzi.snapshot {
        EcranD(deporte(ExplorerEtat()).also { it.guidage.actif.value = false; it.panneaux.ouvre(Panneau.ITINERAIRES) })
    }
    /** L'autoradio n'écoute plus : le téléphone reprend son écran du trajet. */
    @Test fun autoradioMuet() = paparazzi.snapshot { EcranD(deporte(ExplorerEtat()).also { it.guidage.autoradioEcoute.value = false }) }
}
