package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Portion
import work.igor.commun.explorer.Voie
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.AlerteRadar
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.guidage.Choix
import work.igor.commun.explorer.guidage.LigneStation
import work.igor.commun.explorer.guidage.Limitation
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.Option
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Repere
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.explorer.guidage.StationService
import work.igor.commun.explorer.guidage.TriStations
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ChoixVu
import work.igor.explorer.ecrans.etat.EssaiVoix
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import work.igor.explorer.ecrans.ui.PastilleDepart
import java.util.TimeZone

private object RienGuidage : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

@Composable
private fun EcranG(etat: ExplorerEtat) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienGuidage)) { FondFactice(Eclairage.NUIT) }
}

/** Le 3 décembre 2026, 16 h 37 (heure de Paris, figée pour les captures). */
private const val MAINTENANT = 1_796_312_220_000L

private val PONTOISE = Destination(PointGeo(49.0507, 2.1008), "Pontoise, place du Grand Martroy", emptyList(), emptyList())

private fun route(km: Double, min: Double, retardMin: Double, refs: List<String>, peages: Boolean = false) = Itineraire(
    trace = (0..20).map { PointGeo(48.85 + it * 0.01, 2.3 - it * 0.01) }, distanceM = km * 1000, dureeS = min * 60, retardS = retardMin * 60,
    peageEur = if (peages) 3.4 else null, mode = "car", source = "tomtom",
    etapes = listOf(Etape(1000.0, null, "MOTORWAY_EXIT_RIGHT", "", "", refs, "", "")), bouchons = emptyList(),
    peages = if (peages) listOf(Portion(5, 6)) else emptyList(),
)

/** Le guidage du croquis 59, image 2. */
internal fun enGuidage() = ExplorerEtat().also { e ->
    val g = e.guidage
    g.actif.value = true
    g.nomDestination.value = PONTOISE.nom
    g.bandeau.value = Bandeau("sortie-droite", "1,4 km", "Prenez la sortie 7 · Cergy", "puis à gauche · direction Pontoise", "direction Cergy-Préfecture",
        listOf("A 15"), VoiesTroncon(0, 3, listOf(Voie(listOf("STRAIGHT"), ""), Voie(listOf("STRAIGHT"), ""), Voie(listOf("SLIGHT_RIGHT"), "SLIGHT_RIGHT"))), puisPicto = "tourner-gauche")
    g.restant.value = Restant(214_000.0, 7500.0, MAINTENANT + 7500_000, 6, null)
    g.vitesseKmh.value = 87
    g.limitation.value = Limitation(90, "route", false)
    g.radar.value = AlerteRadar(Radar("r", PointGeo(49.0, 2.1), "Radar fixe", false), 420.0, 90, "Radar fixe · 90", "", 0.58, true)
    g.reperes.value = listOf(
        Repere(0.12, "radar", "Radar"), Repere(0.27, "bouchon", "Bouchon"), Repere(0.45, "carburant", "Relais"),
        Repere(0.62, "peage", "Péage"), Repere(0.8, "meteo", "Pluie"),
    )
    e.voix.choisis(ModeVoix.TOUT)
}

/** À 60 m d'un rond-point, la carte posée à plat (capture du 10 décembre 2026), les parkings proposés d'eux-mêmes. */
private fun auCarrefour() = enGuidage().also { e ->
    e.guidage.radar.value = null
    e.guidage.bandeau.value = Bandeau("rond-point", "60 m", "Au rond-point, prenez la première sortie sur Rue des Rattraits", "puis tournez à gauche · 150 m", rang = 1, angle = 90, puisPicto = "tourner-gauche")
    e.guidage.parkings.value = listOf(work.igor.commun.explorer.guidage.Parking("Parking de la Gare", PointGeo(49.05, 2.1)) to 150.0)
    e.carte.poseZoomJonction(work.igor.explorer.ecrans.carte.ZoomJonction(1000.0, PointGeo(49.05, 2.1), PointGeo(49.05, 2.1), 0.0, 17.0, false, MAINTENANT))
}

/** La mise en page a dit à la carte ce qui la masque, et la zone libre qui reste convient. */
private fun zoneMesuree(vue: work.igor.explorer.ecrans.carte.ZoneVisible?, bonne: (work.igor.explorer.ecrans.carte.RectDp, Double) -> Boolean) {
    val z = vue!!
    org.junit.Assert.assertTrue("${z.obstacles}", z.obstacles.size >= 3)
    val l = z.libre()
    org.junit.Assert.assertTrue("$l dans ${z.largeurDp} × ${z.hauteurDp}", bonne(l, z.hauteurDp))
}

internal fun aChoisir() = ExplorerEtat().also { e ->
    val i = e.itineraires
    i.destination.value = PONTOISE
    val a = route(21.7, 34.0, 6.0, listOf("A 15"))
    val b = route(19.9, 41.0, 0.0, listOf("D 14"))
    val c = route(24.3, 37.0, 2.0, listOf("A 86", "A 15"), peages = true)
    val prix = 1.789
    val ca = Choix.cout(a, prix); val cb = Choix.cout(b, prix); val cc = Choix.cout(c, prix)
    i.choix.value = listOf(
        ChoixVu(Option("Le plus rapide", emptyList(), false, a), ca, ca?.let { Choix.texteCout(it, ca) }, radars = 1, gazoleMin = 1.789, meteo = "Pluie vers 17:10", meteoMauvaise = true),
        ChoixVu(Option("Sans autoroute", listOf("motorways"), false, b), cb, cb?.let { Choix.texteCout(it, ca) }, radars = 0),
        ChoixVu(Option("Le plus court", emptyList(), true, c), cc, cc?.let { Choix.texteCout(it, ca) }, radars = 2),
    )
    i.choisi.value = 0
    e.panneaux.ouvre(Panneau.ITINERAIRES)
}

internal fun aLaPompe() = ExplorerEtat().also { e ->
    val s = e.stations
    fun st(m: String, ville: String) = StationService(m, PointGeo(48.9, 2.3), m, m, ville = ville)
    s.tri.value = TriStations.PRIX
    s.lignes.value = listOf(
        LigneStation(st("Intermarché", "Cergy"), 2400.0, null, 1.719, null, true),
        LigneStation(st("Relais", "Pontoise"), 850.0, null, 1.789, null, false),
        LigneStation(st("Total", "Osny"), 3100.0, null, null, "depuis hier", false),
    )
    s.note.value = "prix du ministère · 3 stations"
    e.panneaux.ouvre(Panneau.STATIONS)
}

/** Croquis 157, planche A : « Sur le trajet », lieux et prix inventés. */
private fun surLeTrajet(fiche: Boolean = false) = enGuidage().also { e ->
    e.guidage.trace.value = (0..40).map { PointGeo(48.85 + it * 0.02, 2.3) }
    fun l(id: String, nom: String, km: Double, detour: Double, ouvert: Boolean?, prix: Double?, aire: String? = null, ouvre: String? = null) =
        work.igor.commun.explorer.LieuLeLong(id, work.igor.commun.explorer.GenreLeLong.CARBURANT, nom, "", PointGeo(49.0, 2.3), km, 50.0, detour, aire != null, aire,
            MAINTENANT + (km * 60_000).toLong(), ouvert, "22:00".takeIf { ouvert == true }, ouvre, prix?.let { mapOf("gazole" to it, "sp98" to it + 0.12) }.orEmpty())
    val s = e.surLeTrajet
    s.cherche = { _ -> work.igor.commun.explorer.ReponseLeLong(MAINTENANT, listOf(
        l("a", "Aire de Saint-Rambert", 18.0, 0.0, true, 1.82, aire = "Aire de Saint-Rambert"),
        l("b", "Station du Rond-Point", 27.0, 4.2, true, 1.69),
        l("c", "Station des Vignes", 61.0, 6.0, false, 1.66, ouvre = "16:00"),
        l("d", "Relais du Moulin", 74.0, 0.6, null, null),
    ), listOf("maison", "ministere"), false, false) }
    e.panneaux.ouvre(Panneau.SUR_LE_TRAJET)
    kotlinx.coroutines.runBlocking { s.tic(e.guidage.trace.value, null, 25.0) }
    if (fiche) s.choisi.value = s.lieux.value[1]
}

/** Le téléphone (Pixel 5). */
class GuidageShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    /** Croquis 59, image 2 : le guidage. */
    @Test fun guidage() = paparazzi.snapshot { EcranG(enGuidage()) }

    /** Croquis 176 : sous le kilomètre, le bandeau montre le mètre exact (« 437 m »), pas l'arrondi (« 450 m »). */
    @Test fun guidageDecompteAuMetre() = paparazzi.snapshot {
        EcranG(enGuidage().also { e ->
            e.guidage.bandeau.value = e.guidage.bandeau.value!!.copy(distance = "450 m", cle = "1000")
            e.guidage.distance.value = work.igor.commun.explorer.guidage.DistanceVive("1000", 437.6, 0.0)
        })
    }

    /** Croquis 157, A1 : le volet « Sur le trajet ». */
    @Test fun surLeTrajetListe() = paparazzi.snapshot { EcranG(surLeTrajet()) }

    /** Croquis 157, A2 : la fiche d'un lieu, « Ajouter comme étape ». */
    @Test fun surLeTrajetFiche() = paparazzi.snapshot { EcranG(surLeTrajet(fiche = true)) }

    /** La vitesse au-delà de la limite, un péage annoncé, les parkings près de l'arrivée. */
    @Test fun guidageAlertes() = paparazzi.snapshot {
        EcranG(enGuidage().also { e ->
            e.guidage.radar.value = null
            e.guidage.vitesseKmh.value = 104
            e.guidage.limitation.value = Limitation(90, "route", true)
            e.guidage.message.value = "Péage · dans 1,8 km"
            e.guidage.parkings.value = listOf(work.igor.commun.explorer.guidage.Parking("Parking du Grand Martroy", PointGeo(49.05, 2.1)) to 180.0,
                work.igor.commun.explorer.guidage.Parking("Parking de la gare", PointGeo(49.05, 2.1)) to 640.0)
        })
    }

    /**
     * Le zoom de jonction (capture du 10 décembre 2026) : « 2D carrefour », et les parkings, montrés d'eux-mêmes,
     * repliés pour laisser voir le carrefour. La mise en page dit à la carte ce qui la masque.
     */
    @Test fun guidageZoomCarrefour() {
        val e = auCarrefour()
        var vue: work.igor.explorer.ecrans.carte.ZoneVisible? = null
        e.carte.obstacles.aChaqueMesure = { e.carte.obstacles.zone()?.let { vue = it } }
        paparazzi.snapshot { EcranG(e) }
        // Le Pixel 5 (393 × 851 dp) : la zone libre est sous le bandeau et au-dessus du panneau du bas.
        zoneMesuree(vue) { l, h -> l.haut > 100 && l.bas < h - 100 && l.hauteur > 250 && l.largeur > 250 }
    }

    /** Croquis 59, image 6 : les itinéraires à choisir. */
    @Test fun itineraires() = paparazzi.snapshot { EcranG(aChoisir()) }

    /** Le départ automatique compté (« Départ dans 8 s », Attendre), Annuler et Partir. */
    @Test fun itinerairesCompteARebours() = paparazzi.snapshot { EcranG(aChoisir().also { it.itineraires.departDans.value = 8 }) }

    /** Retour pendant le guidage : « Arrêter le guidage ? ». */
    @Test fun arreterLeGuidage() = paparazzi.snapshot { EcranG(enGuidage().also { it.guidage.confirmeArret.value = true }) }

    /** L'onglet « Voix ». */
    @Test fun voix() = paparazzi.snapshot { EcranG(ExplorerEtat().also { it.voix.choisis(ModeVoix.ALERTES); it.panneaux.ouvre(Panneau.VOIX) }) }

    /** L'onglet « Voix » quand la voix ne peut pas parler : la raison est écrite. */
    @Test fun voixEnPanne() = paparazzi.snapshot {
        EcranG(ExplorerEtat().also {
            it.voix.essai.value = EssaiVoix.Echec("La voix française n'est pas installée dans le moteur de synthèse vocale " +
                "(Paramètres d'Android → Synthèse vocale → installer les données vocales en français).")
            it.panneaux.ouvre(Panneau.VOIX)
        })
    }

    /** L'onglet « Voix » quand Igor n'a pas de voix réglée : le téléphone parle, et l'onglet dit pourquoi. */
    @Test fun voixDuTelephone() = paparazzi.snapshot {
        EcranG(ExplorerEtat().also {
            it.voix.refus.value = work.igor.commun.explorer.guidage.RefusVoix.SANS_VOIX
            it.voix.essai.value = EssaiVoix.Dit
            it.panneaux.ouvre(Panneau.VOIX)
        })
    }

    /** L'onglet « Stations ». */
    @Test fun stations() = paparazzi.snapshot { EcranG(aLaPompe()) }

    /** La pastille « Partir à l'heure » (heure figée). */
    @Test fun partirALHeure() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
            FondFactice(Eclairage.NUIT)
            val d = ProchainDepart(MAINTENANT + 25 * 60_000, PointGeo(48.9, 2.4), "Dîner chez Paul", "", MAINTENANT + 45 * 60_000, 20, false)
            Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) { PastilleDepart(d, MAINTENANT, {}, {}) }
            Box(Modifier.align(Alignment.Center).padding(12.dp)) { PastilleDepart(d, MAINTENANT + 22 * 60_000, {}, {}) }
        }
    }
}

/** L'autoradio, 1024 × 600 (croquis 59, image 12). */
class GuidageAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun guidage() = paparazzi.snapshot { EcranG(enGuidage()) }

    /** Croquis 176 : sous le kilomètre, le bandeau montre le mètre exact (« 437 m »), pas l'arrondi (« 450 m »). */
    @Test fun guidageDecompteAuMetre() = paparazzi.snapshot {
        EcranG(enGuidage().also { e ->
            e.guidage.bandeau.value = e.guidage.bandeau.value!!.copy(distance = "450 m", cle = "1000")
            e.guidage.distance.value = work.igor.commun.explorer.guidage.DistanceVive("1000", 437.6, 0.0)
        })
    }
    @Test fun itineraires() = paparazzi.snapshot { EcranG(aChoisir()) }
    @Test fun itinerairesCompteARebours() = paparazzi.snapshot { EcranG(aChoisir().also { it.itineraires.departDans.value = 8 }) }
    @Test fun arreterLeGuidage() = paparazzi.snapshot { EcranG(enGuidage().also { it.guidage.confirmeArret.value = true }) }

    /** Le zoom de jonction sur l'autoradio : la zone libre est sous le virage, à côté de la vitesse, avant l'arrivée et les boutons (à droite). */
    @Test fun guidageZoomCarrefour() {
        val e = auCarrefour()
        var vue: work.igor.explorer.ecrans.carte.ZoneVisible? = null
        e.carte.obstacles.aChaqueMesure = { e.carte.obstacles.zone()?.let { vue = it } }
        paparazzi.snapshot { EcranG(e) }
        zoneMesuree(vue) { l, h -> l.largeur > 500 && l.droite <= 1024 - 250 && l.bas <= h - 56 && l.hauteur > 300 }
    }
}

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le plus serré). */
class GuidageAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Before fun heure() { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun guidage() = paparazzi.snapshot { EcranG(enGuidage()) }

    /** Croquis 176 : sous le kilomètre, le bandeau montre le mètre exact (« 437 m »), pas l'arrondi (« 450 m »). */
    @Test fun guidageDecompteAuMetre() = paparazzi.snapshot {
        EcranG(enGuidage().also { e ->
            e.guidage.bandeau.value = e.guidage.bandeau.value!!.copy(distance = "450 m", cle = "1000")
            e.guidage.distance.value = work.igor.commun.explorer.guidage.DistanceVive("1000", 437.6, 0.0)
        })
    }
    /** Le choix des itinéraires au plus serré : « Annuler » et « Partir » fixés en bas, sans défiler. */
    @Test fun itineraires() = paparazzi.snapshot { EcranG(aChoisir()) }
    @Test fun itinerairesCompteARebours() = paparazzi.snapshot { EcranG(aChoisir().also { it.itineraires.departDans.value = 8 }) }
    /** L'onglet « Voix » au plus serré : les modes, qui parle, l'essai. */
    @Test fun voix() = paparazzi.snapshot { EcranG(ExplorerEtat().also { it.panneaux.ouvre(Panneau.VOIX) }) }
}
