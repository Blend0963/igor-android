package work.igor.explorer.ecrans

import android.content.Context
import android.graphics.Bitmap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import java.io.File
import java.util.TimeZone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.FormeTelephone
import work.igor.commun.explorer.bloc.NomCarte
import work.igor.commun.explorer.bloc.SceneBloc
import work.igor.commun.explorer.bloc.VueBloc
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.Voie
import work.igor.commun.explorer.guidage.AlerteRadar
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.guidage.Limitation
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Restant
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.explorer.ecrans.bloc.FauxMoteurBloc
import work.igor.explorer.ecrans.bloc.LocalPiloteBloc
import work.igor.explorer.ecrans.bloc.MiniBloc
import work.igor.explorer.ecrans.bloc.NomPose
import work.igor.explorer.ecrans.bloc.PiloteBloc
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.carte.RefletCarte
import work.igor.explorer.ecrans.carte.Reflets
import work.igor.explorer.ecrans.etat.ArriveeVue
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.VignettesTrajet
import work.igor.explorer.ecrans.etat.choisisLieu
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

private object RienBloc : ActionsExplorer { override fun parlerAIgor() {}; override fun maison() {} }

/** Où l'on est sur le croquis, et ce qu'il y a autour. */
private val ICI = PointGeo(48.8568, 2.3480)
private fun l(id: String, nom: String, lat: Double, lon: Double, classe: String = "attraction", rang: Int = 1) = Lieu(id, PointGeo(lat, lon), "", classe, nom, rang)
private val THEATRE = l("t", "Théâtre de la Ville", 48.85729, 2.34807, "theatre")
private val AUTOUR = listOf(
    THEATRE, l("p", "Pont au Change", 48.8566, 2.34695, rang = 3), l("j", "Tour Saint-Jacques", 48.85796, 2.34900, "monument", 3),
    l("c", "Théâtre du Châtelet", 48.85779, 2.34626, "theatre"), l("d", "Palais de Justice de Paris", 48.85566, 2.34505), l("s", "Sainte-Chapelle", 48.8554, 2.3450, "monument"),
    l("h", "Hôtel de ville", 48.85643, 2.35253), l("z", "Point zéro des Routes de France", 48.8534, 2.3488, rang = 3), l("n", "Cathédrale Notre-Dame de Paris", 48.85294, 2.35005), l("sa", "La Samaritaine", 48.85921, 2.34235),
    l("b", "Bourse de Commerce", 48.86282, 2.34284), l("e1", "Station des Halles", 48.8590, 2.3500, "fuel"), l("e2", "Relais du Pont", 48.8550, 2.3460, "fuel"),
)
private fun q(nom: String, lat: Double, lon: Double, r: Int = 1) = NomCarte(nom, PointGeo(lat, lon), "settlement_subdivision", "suburb", r, "FR")
private fun v(nom: String, lat: Double, lon: Double, pays: String, r: Int = 1) = NomCarte(nom, PointGeo(lat, lon), "settlement", "city", r, pays)
private val NOMS = listOf(
    NomCarte("Beaubourg", PointGeo(48.8575, 2.3510), "settlement_subdivision", "neighbourhood", 9, "FR"), q("Faubourg Saint-Germain", 48.85626, 2.32331), q("Quartier de l'Odéon", 48.85055, 2.33874, 2), q("Faubourg Saint-Marcel", 48.83689, 2.35187),
    q("Bercy", 48.8368, 2.38085), q("Faubourg Montmartre", 48.87678, 2.33927), q("Faubourg du Temple", 48.87057, 2.37286), q("Montparnasse", 48.84347, 2.3283, 2),
    v("Paris", 48.8539, 2.3483, "FR", 0), v("Londres", 51.507, -.1277, "GB", 0), v("Lyon", 45.7579, 4.8326, "FR"), v("Anvers", 51.2215, 4.4, "BE"), v("Brighton", 50.8216, -.1401, "GB", 2), v("Charleroi", 50.412, 4.444, "BE", 2), v("Le Havre", 49.494, .1085, "FR", 2),
)

/** Le dossier du croquis rendu à part (jamais dans le dépôt) ; absent : la carte dessinée des autres captures. */
private val CROQUIS: File? = System.getenv("CROQUIS_200")?.let(::File)?.takeIf { it.isDirectory }

private fun lisImage(f: File): Bitmap = javax.imageio.ImageIO.read(f).let { i ->
    Bitmap.createBitmap(i.getRGB(0, 0, i.width, i.height, null, 0, i.width), i.width, i.height, Bitmap.Config.ARGB_8888)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun Paparazzi.bloc(prefixe: String, nom: String, etat: ExplorerEtat = ExplorerEtat(), lieux: List<Lieu> = AUTOUR, prepare: (PiloteBloc, FauxMoteurBloc) -> Unit = { _, _ -> }) {
    TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
    val deplie = prefixe == "deplie"; val w = if (deplie) 790 else 411; val h = if (deplie) 819 else 914
    val fond = CROQUIS?.let { File(it, "$prefixe-$nom-fond.png") }?.takeIf { it.exists() }?.let { lisImage(it) }
    val mini = CROQUIS?.let { File(it, "$prefixe-$nom.png") }?.takeIf { it.exists() && nom.endsWith("lieu") }?.let { f ->
        val (x, y) = if (deplie) 409 to (if (nom == "ville-lieu") 588 else 152) else (if (nom == "ville-lieu") 12 else 16) to (if (nom == "ville-lieu") 645 else 541)
        // « glissez pour tourner » est écrit par l'application : celui de l'image du croquis est effacé.
        lisImage(f).let { b -> Bitmap.createBitmap(b, x, y, 172, 168).copy(Bitmap.Config.ARGB_8888, true) }.also { m ->
            for (j in 150 until m.height) for (i in 0 until m.width) m.setPixel(i, j, m.getPixel(2, j))
        }
    }
    val moteur = FauxMoteurBloc(VueBloc(ICI, 14.85, -32.0, 52.0, w.toDouble(), h.toDouble()), lieux, NOMS) { c: Context ->
        mini?.let { m -> object : MiniBloc {
            override val vue = ImageView(c).apply { setImageBitmap(m); scaleType = ImageView.ScaleType.FIT_XY }
            override fun montre(position: PointGeo, rouge: Int, vert: Int, bleu: Int) {}
            override fun tourne(degres: Double) {}
            override fun ferme() {}
        } }
    }
    val pilote = PiloteBloc(moteur) { true }
    etat.carte.recoitPosition(PositionCarte(ICI, null, null, null, 0L))
    runTest {
        backgroundScope.launch { pilote.vis { delay(16); currentTime } }
        pilote.telephone(if (deplie) FormeTelephone.DEPLIE else FormeTelephone.PLIE); pilote.position(ICI)
        advanceTimeBy(3_000); runCurrent()
        prepare(pilote, moteur)
        advanceTimeBy(9_000); runCurrent()
        for (n in pilote.noms) println("$prefixe-$nom ${n.nom} ${pilote.montre(n)}")
    }
    val carte = CarteFactice().also { it.bloc = moteur }
    fond?.let { f ->
        val k = 4; val petit = Bitmap.createScaledBitmap(f, w / k, h / k, true)
        Reflets.floute(petit, IntArray(petit.width * petit.height), work.igor.commun.theme.Flou(petit.width, petit.height), work.igor.commun.theme.Flou.rayonPour(18.0 / k).coerceAtLeast(1))
        carte.montreReflet(RefletCarte(petit.asImageBitmap(), w * 2, h * 2))
    }
    snapshot(nom) {
        CompositionLocalProvider(LocalPiloteBloc provides pilote) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF202020))) {
                EcranExplorer(etat, ContexteExplorer(null, carte, RienBloc, null)) {
                    if (fond != null) Image(fond.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) else FondFactice()
                }
            }
        }
    }
}

/** Deux points par dp face au croquis ; un seul dans le dépôt, où ces captures ne servent qu'à voir ce qui bouge. */
private val FIN = if (CROQUIS != null) 2 else 1
private fun config(w: Int, h: Int) = DeviceConfig.PIXEL_5.copy(screenWidth = w * FIN, screenHeight = h * FIN, xdpi = 160 * FIN, ydpi = 160 * FIN, density = if (FIN == 2) Density.XHIGH else Density.MEDIUM, softButtons = false)
private fun deplieConfig() = config(790, 819)
private fun plieConfig() = config(411, 914)

private const val T0 = 1_796_312_220_000L

private fun enRoute() = ExplorerEtat().also { e ->
    val g = e.guidage
    g.actif.value = true; g.nomDestination.value = THEATRE.nom
    e.itineraires.destination.value = Destination(THEATRE.position, THEATRE.nom, emptyList(), emptyList())
    g.bandeau.value = Bandeau("tourner-droite", "37 m", "Tournez à droite, Pont Notre-Dame", "puis à droite, Quai de la Corse - Pasquale Paoli", "",
        emptyList(), VoiesTroncon(0, 3, listOf(Voie(listOf("STRAIGHT"), ""), Voie(listOf("STRAIGHT"), ""), Voie(listOf("RIGHT"), "RIGHT"))), puisPicto = "tourner-droite")
    g.restant.value = Restant(470.0, 120.0, T0 + 120_000, 0, null); g.vitesseKmh.value = 16; g.limitation.value = Limitation(30, "route", false); g.rue.value = "Quai de Gesvres"
    g.radar.value = AlerteRadar(Radar("r", PointGeo(48.85, 2.35), "Radar fixe", false), 190.0, 30, "Radar fixe · 30 · 190 m", "", .3, true)
    e.carte.poseZoomJonction(work.igor.explorer.ecrans.carte.ZoomJonction(1000.0, ICI, ICI, 0.0, 17.0, false, T0))
    g.vignettes.trajet.value = VignettesTrajet.Trajet(TrameGuidage(seq = 0, a = 0, guide = true, reste = ResteTrame(470, 120, T0 + 120_000), devant = listOf(
        PointDevant(SortePoint.Radar, 190, "Radar fixe · 30"), PointDevant(SortePoint.Bouchon, 290, "Bouchon", long = 60, niveau = 2))), System.currentTimeMillis() + 60_000)
}

private val LOUVRE = listOf("Louvre - Rivoli" to 48.8608, "Pyramide du Louvre" to 48.8611, "Palais du Louvre" to 48.8606, "Musée du Louvre" to 48.8604, "Palais Royal - Musée du Louvre" to 48.8625, "Comptoir du Louvre" to 48.8612, "Le Louvre Parking" to 48.8609)
    .mapIndexed { i, (nom, lat) -> work.igor.commun.explorer.ResultatRecherche(nom, "", PointGeo(lat, 2.3408 - i * .0008)) }

private fun PiloteBloc.auVolant() { scene(SceneBloc.GUIDAGE) }

class CapturesBlocPlie { @get:Rule val p = Paparazzi(deviceConfig = plieConfig()); @Test fun tout() = tout(p, "plie") }
class CapturesBlocDeplie { @get:Rule val p = Paparazzi(deviceConfig = deplieConfig()); @Test fun tout() = tout(p, "deplie") }

private fun tout(p: Paparazzi, f: String) {
    p.bloc(f, "bloc")
    for ((n, x) in listOf("stations" to Panneau.STATIONS, "calques" to Panneau.CALQUES, "trajets" to Panneau.TRAJETS, "recherche-vide" to Panneau.RECHERCHE))
        p.bloc(f, n, (if (x == Panneau.STATIONS) aLaPompe() else ExplorerEtat()).also { it.panneaux.ouvre(x) })
    p.bloc(f, "recherche", ExplorerEtat().also { it.panneaux.ouvre(Panneau.RECHERCHE); it.recherche.texte.value = "louvre"; it.recherche.resultats.value = LOUVRE })
    if (f == "plie") p.bloc(f, "monte") { b, _ -> b.monte(true) }
    if (f == "plie") p.bloc(f, "calques-monte", ExplorerEtat().also { it.panneaux.ouvre(Panneau.CALQUES) }) { b, _ -> b.monte(true) }
    p.bloc(f, "chips-stations", aLaPompe().also { e -> e.panneaux.fermeTout(); e.stations.lignes.value = e.stations.lignes.value.take(1).map { x -> x.copy(station = x.station.copy(position = PointGeo(48.8590, 2.3500))) } }) { b, _ -> b.famille(work.igor.commun.explorer.bloc.FamilleBloc.STATIONS) }
    // Un quartier où il n'y a presque rien : le volet se fait petit, et le bloc se recentre dans la place rendue.
    p.bloc(f, "presque-rien", lieux = listOf(l("g", "Gare", 48.8600, 2.3560, "station"))) { b, _ -> if (f == "plie") b.basVolet(230.0) }
    p.bloc(f, "vueville") { b, _ -> b.echelle(1) }
    p.bloc(f, "pays") { b, _ -> b.echelle(2) }
    p.bloc(f, "terre") { b, _ -> b.echelle(3) }
    p.bloc(f, "volet-lieu", ExplorerEtat().also { it.choisisLieu(THEATRE) }) { b, _ -> b.choisit(THEATRE) }
    p.bloc(f, "ville") { b, _ -> b.range(true) }
    p.bloc(f, "ville-lieu", ExplorerEtat().also { it.choisisLieu(THEATRE) }) { b, _ -> b.range(true); b.choisit(THEATRE) }
    p.bloc(f, "itineraire", aChoisir()) { b, _ -> b.scene(SceneBloc.ITINERAIRE); b.bouts(listOf(NomPose("Départ", ICI), NomPose(THEATRE.nom, THEATRE.position, but = true))); b.cadre(listOf(PointGeo(48.8580, 2.3462), PointGeo(48.8550, 2.3492))) }
    p.bloc(f, "guidage", enRoute()) { b, _ -> b.auVolant() }
    p.bloc(f, "arrivee", ExplorerEtat().also { it.guidage.arrivee.value = ArriveeVue(THEATRE.nom, THEATRE.position, 490.0) }) { b, _ -> b.arrive(NomPose(THEATRE.nom, THEATRE.position, but = true)) }
}
