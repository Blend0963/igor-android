package work.igor.voiture.ecrans.route

import work.igor.frise.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.Vignettes
import java.time.ZoneOffset

/**
 * La frise du croquis 79 (variante A) sur les cinq cas chargés du croquis, aux deux gabarits de l'autoradio : la frise
 * à sa largeur de l'écran Route, puis l'écran avec la liste d'un groupe ouverte, la vignette du
 * brouillard, et la légende (« ? »). Données inventées.
 */
abstract class CapturesFrise(config: DeviceConfig, private val largeurPx: Int, large: Int) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)
    private val t0 = Jeu.MAINTENANT
    /** La largeur vraie de la frise : le milieu de l'écran, entre les deux colonnes. */
    private val place = (large - 652).dp
    private fun trame(reste: Int, vararg d: PointDevant) = TrameGuidage(
        seq = 1, a = t0, guide = true, destination = DestinationTrame("Bureau", 48.9, 2.3),
        reste = ResteTrame(reste, reste / 25, t0 + reste / 25 * 1000L), meteoArrivee = MeteoArriveeTrame(4, "brouillard", "fog"), devant = d.toList(),
    )
    private fun r(m: Int) = PointDevant(SortePoint.Radar, m, "Radar fixe 90")
    private fun s(m: Int, n: String, p: Double) = PointDevant(SortePoint.Station, m, n, prix = p, lat = 48.8, lon = 2.3)

    private val cas = listOf(
        "1 · brouillard sur 9 km (de 2 à 11 km), un radar à la fin de la zone" to trame(45_000,
            PointDevant(SortePoint.Meteo, 2_000, "Brouillard", long = 9_000, sorte = "fog"), r(11_000), PointDevant(SortePoint.Etape, 20_000, "Boulangerie")),
        "2 · 5 radars et 3 stations entre 3 et 4,5 km" to trame(45_000,
            r(3_000), s(3_200, "Station A", 1.689), r(3_300), r(3_600), s(3_800, "Station B", 1.702), r(3_900), s(4_100, "Station C", 1.715), r(4_400)),
        "3 · bouchon long (9 km) avec un radar dedans, puis ralenti" to trame(45_000,
            PointDevant(SortePoint.Bouchon, 5_000, "+14 min", long = 9_000, niveau = 2), r(8_000), PointDevant(SortePoint.Bouchon, 15_000, "ralenti", long = 2_000, niveau = 1)),
        "4 · pluie et péage ensemble, une station à côté" to trame(45_000,
            PointDevant(SortePoint.Meteo, 12_000, "Forte pluie", long = 8_000, sorte = "rain"), PointDevant(SortePoint.Peage, 12_000, "péage"), s(12_400, "Station du Péage", 1.749)),
        "5 · tout ensemble, arrivée à 24 km" to trame(24_000,
            r(1_200), PointDevant(SortePoint.Meteo, 1_500, "Brouillard", long = 7_500, sorte = "fog"), r(2_600), r(2_900), s(3_000, "Station A", 1.689), r(3_300),
            PointDevant(SortePoint.Bouchon, 9_000, "+6 min", long = 3_000, niveau = 2), PointDevant(SortePoint.Peage, 13_000, "péage", prix = 3.5, estime = true),
            PointDevant(SortePoint.Meteo, 13_000, "Neige", long = 5_000, sorte = "snow"), PointDevant(SortePoint.Meteo, 19_000, "Verglas", long = 3_000, sorte = "ice")),
    )

    private fun vue(t: TrameGuidage) = Frise.vue(t, t0, t0, 92.0, ZoneOffset.UTC, pisteDp = PlaceFrise.pisteDp(largeurPx), groupeDp = PlaceFrise.GROUPE_DP)!!

    @Test fun cas() = paparazzi.snapshot {
        Planche {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((nom, t) in cas) {
                    Texte(nom, 11, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 264.dp))
                    Row { Spacer(Modifier.width(260.dp)); FriseRoute(vue(t), Modifier.width(place).height(PlaceFrise.HAUTEUR)) }
                }
            }
        }
    }

    /** Le montage de l'écran route : cas 5, la liste du groupe le plus proche ouverte au-dessus de lui. */
    @Test fun groupe() = ecran { v, t ->
        val g = v.groupes.first { !it.seul }
        g.id to Vignettes().also { it.touchePoint(g.id, v, t0) }.vue(v, t, 92.0, t0, ZoneOffset.UTC)!!
    }

    /** La vignette du brouillard, ouverte par son étiquette de la rangée météo. */
    @Test fun brouillard() = ecran { v, t ->
        val id = v.bandes.first().pointId
        id to Vignettes().also { it.touchePoint(id, v, t0) }.vue(v, t, 92.0, t0, ZoneOffset.UTC)!!
    }

    /** La légende des icônes (« ? »). */
    @Test fun legende() = paparazzi.snapshot {
        Planche {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Spacer(Modifier.weight(1f))
                Row { Spacer(Modifier.width(260.dp)); FriseRoute(vue(cas[4].second), Modifier.width(place).height(PlaceFrise.HAUTEUR), legendeOuverte = true) }
                Spacer(Modifier.height(90.dp))
            }
        }
    }

    private fun ecran(ouvre: (work.igor.commun.guidage.frise.VueFrise, TrameGuidage) -> Pair<String, work.igor.commun.guidage.frise.VueVignette>) = paparazzi.snapshot {
        val t = cas[4].second
        val v = vue(t)
        val (id, vv) = ouvre(v, t)
        val x = v.place(id)!!
        Planche {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Spacer(Modifier.weight(1f))
                    Row { Spacer(Modifier.width(260.dp)); FriseRoute(v, Modifier.width(place).height(PlaceFrise.HAUTEUR), choisi = id) }
                    Spacer(Modifier.height(82.dp))
                }
                Column(Modifier.fillMaxSize().padding(start = (274 + 15 + 706 * x - 131).dp.coerceAtLeast(274.dp), bottom = (82 + 14 + PlaceFrise.HAUTEUR.value - 46).dp)) {
                    Spacer(Modifier.weight(1f))
                    Vignette(vv, HABILLAGE_AUTORADIO, flecheX = 0.5f, onToucher = {})
                }
            }
        }
    }
}

private fun g(l: Int, h: Int, dpi: Int, d: Density) = DeviceConfig.NEXUS_7.copy(screenWidth = l, screenHeight = h, xdpi = dpi, ydpi = dpi, density = d, orientation = ScreenOrientation.LANDSCAPE)
class CapturesFrise1024 : CapturesFrise(g(1024, 600, 160, Density.MEDIUM), 1024, 1190)
class CapturesFrise1280 : CapturesFrise(g(1280, 720, 240, Density.HIGH), 1280, 1280)
