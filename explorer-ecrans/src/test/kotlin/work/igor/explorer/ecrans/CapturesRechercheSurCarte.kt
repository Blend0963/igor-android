package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Cadrage
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.NatureLieu
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.RechercheSurCarte
import work.igor.commun.explorer.ResultatRecherche
import work.igor.commun.explorer.ZoneRecherche
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.MoteurChercher
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.Epingle
import work.igor.explorer.ecrans.ui.FondFactice
import work.igor.explorer.ecrans.ui.HeureChercher
import java.time.LocalDateTime

// La recherche montrée sur la carte (22 décembre) : « Orléans » puis Entrée (le lieu, son épingle, sa fiche), et
// « boulangerie » puis Entrée (les épingles du secteur, la feuille repliée sur la liste). L'état est rempli à la main,
// sans moteur ; la carte est factice : les épingles (celles d'Explorer, EpinglesIgor) sont posées là où la caméra
// calculée (RechercheSurCarte, Cadrage) les met à l'écran. Villes publiques, lieux inventés.

private object RienR : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

private val ORLEANS = PointGeo(47.9029, 1.9093)

private class Scene(val etat: ExplorerEtat, val epingles: List<Lieu>, val grande: Lieu?, val camera: (Int, Int) -> Cadrage.Camera?)

/** « Orléans » validé : la carte y est, l'épingle au milieu de ce que la fiche laisse voir. */
private fun sceneLieu(): Scene {
    val r = ResultatRecherche("Orléans", "Loiret, Centre-Val de Loire", ORLEANS, NatureLieu.VILLE)
    val l = MoteurChercher.lieuDe(r)
    val e = ExplorerEtat().also {
        it.recherche.texte.value = "Orléans"; it.recherche.resultats.value = listOf(r); it.recherche.montre.value = r
        it.panneaux.ouvre(Panneau.RECHERCHE)
        it.lieu.lieu.value = l
        it.panneaux.ouvre(Panneau.LIEU)
    }
    return Scene(e, emptyList(), l) { w, h -> RechercheSurCarte.camera(ORLEANS, r.nature.zoom, w, h, RechercheSurCarte.marges(w, h, RechercheSurCarte.Dessous.FICHE)) }
}

/** « boulangerie » validé : sept boulangeries du secteur, la carte cadrée sur elles, la liste sous la saisie. */
private fun sceneGenre(): Scene {
    val g = ZoneRecherche.genreDuMot("boulangerie")!!
    val noms = listOf("Boulangerie du Martroi", "Au Fournil de la Loire", "Boulangerie Jeanne", "La Mie Dorée", "Boulangerie des Carmes", "Le Pétrin d'Olivet", "Maison Bannier")
    val ou = listOf(0.0012 to -0.0020, -0.0031 to 0.0042, 0.0050 to 0.0015, -0.0062 to -0.0048, 0.0085 to -0.0061, -0.0110 to 0.0022, 0.0131 to 0.0070)
    val lieux = noms.mapIndexed { i, n ->
        Lieu("b$i", PointGeo(ORLEANS.lat + ou[i].first, ORLEANS.lon + ou[i].second), "x", "bakery", n, 3, infos = mapOf("opening_hours" to "Mo-Sa 07:00-19:30"))
    }
    val e = ExplorerEtat().also {
        it.recherche.texte.value = "boulangerie"; it.recherche.genre.value = g; it.recherche.lieuxCategorie.value = lieux
        it.recherche.origine.value = ORLEANS; it.recherche.repliee.value = true
        it.panneaux.ouvre(Panneau.RECHERCHE)
    }
    return Scene(e, lieux, null) { w, h ->
        Cadrage.camera(RechercheSurCarte.aCadrer(lieux.map { it.position }, ORLEANS), w.toDouble(), h.toDouble(), RechercheSurCarte.marges(w, h, RechercheSurCarte.Dessous.LISTE))
    }
}

@Composable
private fun EcranR(s: Scene, lumiere: Eclairage) = CompositionLocalProvider(HeureChercher provides LocalDateTime.of(2026, 12, 2, 17, 42)) {
    s.etat.carte.lumiereMontree(lumiere)
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        EcranExplorer(s.etat, ContexteExplorer(null, CarteFactice(), RienR, igor = null)) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                FondFactice(lumiere)
                val w = maxWidth.value.toInt(); val h = maxHeight.value.toInt()
                val cam = s.camera(w, h)
                @Composable fun pose(l: Lieu, hauteur: Int) {
                    val (x, y) = Cadrage.projette(l.position, cam ?: return, w.toDouble(), h.toDouble()) ?: return
                    val g = Genres.de(l)
                    // La pointe de l'épingle sur le lieu (elle est large des 30/45 de sa hauteur).
                    Epingle(g.famille, g.picto, hauteur.dp, Modifier.offset((x - hauteur / 3.0).dp, (y - hauteur).dp))
                }
                s.epingles.forEach { pose(it, 30) }
                s.grande?.let { pose(it, 45) }
            }
        }
    }
}

class RechercheSurCarteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Entrée sur un lieu précis : l'épingle au-dessus de sa fiche. */
    @Test fun lieuTrouveNuit() = paparazzi.snapshot { EcranR(sceneLieu(), Eclairage.NUIT) }
    @Test fun lieuTrouveJour() = paparazzi.snapshot { EcranR(sceneLieu(), Eclairage.JOUR) }
    /** Entrée sur un genre de lieu : les épingles du secteur, la feuille repliée sur la liste. */
    @Test fun genreNuit() = paparazzi.snapshot { EcranR(sceneGenre(), Eclairage.NUIT) }
    @Test fun genreJour() = paparazzi.snapshot { EcranR(sceneGenre(), Eclairage.JOUR) }
}

/** L'autoradio, 1024 × 600 (160 dpi) : la feuille est à gauche, la carte et ses épingles à droite. */
class RechercheSurCarteAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun lieuTrouve() = paparazzi.snapshot { EcranR(sceneLieu(), Eclairage.NUIT) }
    @Test fun genre() = paparazzi.snapshot { EcranR(sceneGenre(), Eclairage.NUIT) }
}

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le plus serré). */
class RechercheSurCarteAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun genre() = paparazzi.snapshot { EcranR(sceneGenre(), Eclairage.NUIT) }
}
