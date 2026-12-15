package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.Option
import work.igor.commun.explorer.guidage.SuiviTransports
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.panneaux.FriseTransports
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import java.time.OffsetDateTime
import java.util.TimeZone

private object RienTransports : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

private val MAISON = PointGeo(TrajetExemple.MAISON.lat!!, TrajetExemple.MAISON.lon!!)
private val TRAVAIL = PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!)
private val ROUTES = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option(), TrajetExemple.BUS)).routes
private val DETAIL: DetailTransports = ROUTES[0].transports!!

/** L'écran entier, la carte factice dessinant [trajet] (comme les couches ITINERAIRE_TRANSPORTS et ARRETS_TRAJET). */
@Composable
private fun EcranT(etat: ExplorerEtat, eclairage: Eclairage, trajet: DetailTransports?, ici: PointGeo? = MAISON, zone: ClosedFloatingPointRange<Float> = 0.08f..0.46f) =
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        etat.carte.lumiereMontree(eclairage)
        EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienTransports)) {
            if (trajet != null) FondFactice(eclairage, transports = trajet, zoneTransports = zone, ici = ici) else FondFactice(eclairage)
        }
    }

private fun avecPosition(p: PointGeo = MAISON) = ExplorerEtat().also { it.carte.recoitPosition(PositionCarte(p, null, 0.0, 8.0, 0L)) }

/** Écran 1 : la fiche d'un lieu, « Comment y allez-vous ? », les transports retenus. */
internal fun ficheTransports() = avecPosition().also { e ->
    e.itineraires.retiensMode(ModeTrajet.TRANSPORTS)
    e.lieu.lieu.value = Lieu("w", TRAVAIL, "", "office", "Travail", 5)
    e.panneaux.ouvre(Panneau.LIEU)
}

/** Écran 2 : la liste des options. */
internal fun listeTransports() = avecPosition().also { e ->
    val i = e.itineraires
    i.retiensMode(ModeTrajet.TRANSPORTS)
    i.destination.value = Destination(TRAVAIL, "Travail", emptyList(), emptyList())
    i.mode.value = ModeTrajet.TRANSPORTS
    i.choix.value = ROUTES.map { ChoixVu(Option("", emptyList(), false, it)) }
    i.choisi.value = 0
    e.panneaux.ouvre(Panneau.ITINERAIRES)
}

/** Écran 3 : le détail de la première option. */
internal fun detailTransports() = listeTransports().also { it.itineraires.voirDetail(0) }

/** Écran 5 : en route, dans le métro 7 entre Crimée et Riquet (à 14:09). */
internal fun enRouteTransports(): ExplorerEtat {
    val ici = PointGeo(48.8895, 2.3752)
    return avecPosition(ici).also { e ->
        val suivi = SuiviTransports(DETAIL, "Travail")
        val t = OffsetDateTime.parse("2026-12-12T14:09:00+01:00").toInstant().toEpochMilli()
        val (vu, _) = suivi.avance(ici, t)
        e.guidage.actif.value = true
        e.guidage.nomDestination.value = "Travail"
        e.guidage.detailTransports.value = DETAIL
        e.guidage.transports.value = vu
    }
}

private val ICI_EN_ROUTE = PointGeo(48.8895, 2.3752)

/** Les transports du croquis 122, sur le téléphone (Pixel 5), de jour et de nuit. */
class TransportsShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun ficheJour() = paparazzi.snapshot { EcranT(ficheTransports(), Eclairage.JOUR, null) }
    @Test fun ficheNuit() = paparazzi.snapshot { EcranT(ficheTransports(), Eclairage.NUIT, null) }

    @Test fun listeJour() = paparazzi.snapshot { EcranT(listeTransports(), Eclairage.JOUR, DETAIL, zone = 0.06f..0.36f) }
    @Test fun listeNuit() = paparazzi.snapshot { EcranT(listeTransports(), Eclairage.NUIT, DETAIL, zone = 0.06f..0.36f) }

    @Test fun detailJour() = paparazzi.snapshot { EcranT(detailTransports(), Eclairage.JOUR, DETAIL) }
    @Test fun detailNuit() = paparazzi.snapshot { EcranT(detailTransports(), Eclairage.NUIT, DETAIL) }

    /** Écran 4 : la frise complète du trajet, les arrêts du métro 7 dépliés (les panneaux d'Explorer n'ont qu'une teinte, sombre). */
    @Test fun frise() = paparazzi.snapshot { Frise() }

    /** En route, le panneau du guidage ouvert : « Votre trajet · 38 min ». */
    @Test fun enRoutePanneauNuit() = paparazzi.snapshot {
        EcranT(enRouteTransports().also { it.panneaux.ouvre(Panneau.GUIDAGE) }, Eclairage.NUIT, DETAIL, ICI_EN_ROUTE)
    }

    @Test fun enRouteJour() = paparazzi.snapshot { EcranT(enRouteTransports(), Eclairage.JOUR, DETAIL, ICI_EN_ROUTE, 0.20f..0.80f) }
    @Test fun enRouteNuit() = paparazzi.snapshot { EcranT(enRouteTransports(), Eclairage.NUIT, DETAIL, ICI_EN_ROUTE, 0.20f..0.80f) }

    @Composable
    private fun Frise() = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        Box(Modifier.fillMaxSize().background(Couleurs.carte).padding(20.dp)) {
            FriseTransports(ItineraireTransports.frise(DETAIL, "Travail"), deplies = setOf(1))
        }
    }
}

/** L'autoradio (1024 × 600) : la liste, le détail et en route, pour vérifier que rien ne déborde. */
class TransportsAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun liste() = paparazzi.snapshot { EcranT(listeTransports(), Eclairage.NUIT, DETAIL, zone = 0.08f..0.92f) }
    @Test fun detail() = paparazzi.snapshot { EcranT(detailTransports(), Eclairage.NUIT, DETAIL, zone = 0.08f..0.92f) }
    @Test fun enRoute() = paparazzi.snapshot { EcranT(enRouteTransports(), Eclairage.NUIT, DETAIL, ICI_EN_ROUTE, 0.15f..0.85f) }
}
