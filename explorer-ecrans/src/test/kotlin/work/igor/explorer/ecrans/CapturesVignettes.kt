package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Voie
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Limitation
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.frise.DemandePrix
import work.igor.commun.guidage.frise.GroupeFrise
import work.igor.commun.guidage.frise.StationPrix
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.VignettesTrajet
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import java.util.TimeZone

/*
 * Croquis 93 (demande 18) : la barre du trajet en voiture d'Explorer, ses pastilles et leurs vignettes, sur le téléphone
 * et le Pixel Fold (plié, déplié en paysage et en portrait). Lieux, stations et prix inventés.
 */

private object RienVignettes : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

@Composable
private fun Ecran(etat: ExplorerEtat) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienVignettes)) { FondFactice(Eclairage.NUIT) }
}

/** Le 3 décembre 2026, 16 h 37 (heure de Paris, figée). */
private const val MAINTENANT = 1_796_312_220_000L

/** Un trajet de 214 km : un groupe de 3 radars et une station tout près, puis une station, un bouchon, un péage, la pluie, un radar, une étape. */
private val TRAME = TrameGuidage(
    seq = 0, a = 0, guide = true, reste = ResteTrame(214_000, 7_500, MAINTENANT + 7_500_000),
    devant = listOf(
        PointDevant(SortePoint.Radar, 2_600, "Radar fixe 90"),
        PointDevant(SortePoint.Radar, 2_900, "Radar fixe 90"),
        PointDevant(SortePoint.Station, 3_000, "Station A", prix = 1.689, lat = 48.9, lon = 2.2),
        PointDevant(SortePoint.Radar, 3_300, "Radar tronçon 110"),
        PointDevant(SortePoint.Station, 41_000, "Relais des Peupliers", prix = 1.689, lat = 49.1, lon = 2.0),
        PointDevant(SortePoint.Bouchon, 70_000, "+6 min", long = 2_400, niveau = 2),
        PointDevant(SortePoint.Peage, 100_000, "péage"),
        PointDevant(SortePoint.Meteo, 125_000, "Forte pluie", long = 12_000, sorte = "rain", conseil = "Allumez les feux, gardez vos distances."),
        PointDevant(SortePoint.Radar, 160_000, "Radar fixe 90"),
        PointDevant(SortePoint.Etape, 185_000, "Boulangerie du Marché"),
    ),
)

private fun enRoute(ouvre: String? = null, prix: Boolean = false) = ExplorerEtat().also { e ->
    val g = e.guidage
    g.actif.value = true
    g.nomDestination.value = "Pontoise"
    g.bandeau.value = Bandeau("sortie-droite", "1,4 km", "Prenez la sortie 7 · Valombre", "puis à gauche", "direction Saint-Imaginaire",
        listOf("A 15"), VoiesTroncon(0, 3, listOf(Voie(listOf("STRAIGHT"), ""), Voie(listOf("STRAIGHT"), ""), Voie(listOf("SLIGHT_RIGHT"), "SLIGHT_RIGHT"))))
    g.restant.value = Restant(214_000.0, 7500.0, MAINTENANT + 7500_000, 6, null)
    g.vitesseKmh.value = 96
    g.limitation.value = Limitation(90, "route", true)
    g.reperes.value = listOf(Repere(0.9, "zfe", "ZFE"))
    e.voix.choisis(ModeVoix.TOUT)
    val v = g.vignettes
    v.horloge = { MAINTENANT }
    v.trajet.value = VignettesTrajet.Trajet(TRAME, MAINTENANT)
    if (ouvre != null) {
        // Les ids ne dépendent pas de la largeur de la piste ; un groupe est « g| » et son premier point.
        val f = v.frise(MAINTENANT, 96.0, 330.0)
        val d = v.touche(ouvre, f, MAINTENANT)
        if (prix && d != null) {
            v.prix = { q -> listOf(StationPrix(q.lat, q.lon, "12 route des Saules", "Valombre", mapOf("gazole" to 1.689, "e10" to 1.749, "sp98" to 1.859), setOf("gplc"))) }
            runBlocking { v.demandePrix(d) }
        }
    }
}

private const val GROUPE = GroupeFrise.PREFIXE + "c|Radar fixe 90"

/** Le téléphone (Pixel 5). */
class VignettesTelephoneShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun barre() = paparazzi.snapshot { Ecran(enRoute()) }
    @Test fun station() = paparazzi.snapshot { Ecran(enRoute("f|Relais des Peupliers", prix = true)) }
    @Test fun stationSansPrix() = paparazzi.snapshot { Ecran(enRoute("f|Relais des Peupliers")) }
    @Test fun groupe() = paparazzi.snapshot { Ecran(enRoute(GROUPE)) }
}

/** Le Pixel Fold : 2208 × 1840 déplié, 1080 × 2092 plié, à 420 dpi (environ 841 × 701 et 411 × 797 dp). */
private fun fold(largeur: Int, hauteur: Int, o: ScreenOrientation) = DeviceConfig.PIXEL_5.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = 420, ydpi = 420, density = Density.create(420), orientation = o,
)

class VignettesFoldDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = fold(2208, 1840, ScreenOrientation.LANDSCAPE))
    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }
    @Test fun radar() = paparazzi.snapshot { Ecran(enRoute("c|Radar fixe 90''")) }
}

class VignettesFoldPortraitShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = fold(1840, 2208, ScreenOrientation.PORTRAIT))
    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }
    @Test fun meteo() = paparazzi.snapshot { Ecran(enRoute("w|Forte pluie")) }
}

class VignettesFoldPlieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = fold(1080, 2092, ScreenOrientation.PORTRAIT))
    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }
    @Test fun groupe() = paparazzi.snapshot { Ecran(enRoute(GROUPE)) }
}
