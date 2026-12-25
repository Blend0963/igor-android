package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.AnneauSport
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.StyleDepartsSport
import work.igor.explorer.ecrans.ui.EpinglesSport
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.DonneesSport
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.Territoire
import work.igor.connect.contrat.Temps
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ResultatCourse
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice

private object RienSport : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
    override fun montrePossible() = true
}

/** Les données du croquis 148 (planche B) : Les Crêtes, la saison, la fenêtre idéale, la Body Battery. */
private fun etatSport(fiche: Boolean = false, fin: Boolean = false, piste: Boolean = false): ExplorerEtat {
    // 11 h à Paris, le 19 décembre 2026 : la fenêtre idéale de 14 h à 17 h.
    val onze = java.time.ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT), horloge = { onze })
    e.carte.lumiereMontree(Eclairage.CREPUSCULE)
    e.carte.recoitPosition(work.igor.explorer.ecrans.carte.PositionCarte(PointGeo(45.1, 5.8), null, null, 5.0, onze))
    val d = listOf(
        DepartCourse("osm-r12", "Les Crêtes", SportCourse.TRAIL, 14.2, 1120.0, false, true, PointGeo(45.1, 5.8), 4.2, 125, "Balisage jaune", "osm"),
        DepartCourse("osm-r13", "Tour du Lac", SportCourse.TRAIL, 9.4, 320.0, true, true, PointGeo(45.12, 5.81), 6.0, 70, null, "osm"),
        DepartCourse("osm-r14", "Le Belvédère", SportCourse.TRAIL, 21.0, 1640.0, false, true, PointGeo(45.13, 5.82), 9.5, 190, null, "osm"),
    )
    e.sport.departs.value = d
    val h0 = onze
    e.sport.donnees.value = DonneesSport(
        collection = CollectionSommets(emptyList(), 41, 23, 0, false, objectif = 50),
        territoire = Territoire(15, 250, 0.002, 0.003, 1000, 340, 34.0, emptyList(), false),
        casier = listOf(ObjetCasier("o1", "Speedgoat 5", "Hoka", PlaceCasier.PIEDS, Categorie.Course, false, 412.0, 0.0, 31, 55.0, work.igor.commun.montre.Palier.entries.first())),
        energie = 78,
        heures = (0..23).map { Temps(h0 + it * 3_600_000L, 12.0, if (it in 3..5) 1 else 61, pluieProba = if (it in 3..5) 0 else 80) },
    )
    if (fiche) {
        e.sport.choisis(d[0])
        e.sport.fiche.value = FicheCourse("osm-r12", "Les Crêtes", (0..40).map { PointGeo(45.1 + it * 0.001, 5.8 + it * 0.001) },
            (0..40).map { 900.0 + 600 * kotlin.math.sin(it / 7.0) + it * 10 }, 1120.0, 1110.0, 1904, emptyList(), true, true, listOf("© OpenStreetMap", "IGN"), "Balisage jaune")
        e.sport.lieux.value = listOf(LieuMontagne("n1", SorteMontagne.SOMMET, "Pic Saint-Michel", 1966, PointGeo(45.12, 5.82)))
        e.sport.fantomeS.value = 6720
        e.sport.ouvreFiche()
    }
    if (piste) {
        fun pi(id: String, nom: String, n: work.igor.commun.explorer.Piste.Niveau, k: Int) = work.igor.commun.explorer.Piste(id, nom, work.igor.commun.explorer.Piste.Sorte.ALPIN, n, "",
            listOf((0..k).map { PointGeo(45.1 + it * 0.002, 6.0 + it * 0.001) }))
        val l = listOf(pi("p1", "Le Grand Couloir", work.igor.commun.explorer.Piste.Niveau.NOIR, 12), pi("p2", "Les Marmottes", work.igor.commun.explorer.Piste.Niveau.VERT, 4),
            pi("p3", "Les Lièvres", work.igor.commun.explorer.Piste.Niveau.BLEU, 6), pi("p4", "Le Lac", work.igor.commun.explorer.Piste.Niveau.BLEU, 6),
            pi("p5", "La Combe", work.igor.commun.explorer.Piste.Niveau.ROUGE, 8))
        e.sentiers.pistes.value = l
        e.sport.choisis(work.igor.explorer.ecrans.etat.ChoixSport.UnePiste(l[0])); e.sport.ouvreFiche()
    }
    if (fin) e.course.resultat.value = ResultatCourse(6531, 6723, trace = (0..80).map { val a = 2 * Math.PI * it / 80; PointGeo(45.1 + 0.01 * kotlin.math.sin(a), 5.8 + 0.015 * kotlin.math.cos(a)) })
    return e
}

@Composable
private fun EcranSport(e: ExplorerEtat, regard: work.igor.explorer.ecrans.sport.appli.RegardSport = work.igor.explorer.ecrans.sport.appli.RegardSport(work.igor.explorer.ecrans.sport.appli.PlaceVolet.POSE)) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    CarteSportEnCadre(e, regard, RienSport) { FondFactice(Eclairage.CREPUSCULE) }
}

/** Croquis 148 au téléphone : la carte Sport (B), la fiche d'une course (C), la course terminée (F). */
class CapturesIgorSport {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = PLANCHE_207)
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun carteSport() = paparazzi.snapshot { EcranSport(etatSport()) }
    @Test fun carteEnGrand() = paparazzi.snapshot { EcranSport(etatSport(), enGrand()) }
    @Test fun ficheCourse() = paparazzi.snapshot { EcranSport(etatSport(fiche = true)) }
    @Test fun courseTerminee() = paparazzi.snapshot { EcranSport(etatSport(fin = true)) }
    @Test fun fichePiste() = paparazzi.snapshot { EcranSport(etatSport(piste = true)) }
}

/** Les images des épingles de la carte, telles que la carte les reçoit : par famille, choisie, faite, neutre (croquis 175, planche G). */
class CapturesEpinglesSport {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = PLANCHE_207)

    @Test fun epingles() = paparazzi.snapshot {
        val densite = LocalDensity.current.density
        val noms = FamilleSport.entries.flatMap { listOf(StyleDepartsSport.nomEpingle(it.cle, false), StyleDepartsSport.nomEpingle(it.cle, true), StyleDepartsSport.nomEpingleNeutre(it.cle)) }
        val groupes = listOf(false, true).map { fait ->
            StyleDepartsSport.nomGroupe(AnneauSport.cle(mapOf(FamilleSport.COURSE to 3, FamilleSport.RANDO to 2, FamilleSport.VELO to 1)), fait)
        }
        Column(Modifier.fillMaxSize().background(Couleurs.fond).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            (noms.chunked(3) + listOf(groupes + StyleDepartsSport.NOM_GROUPE_NEUTRE)).forEach { paire ->
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Bottom) {
                    paire.forEach { nom ->
                        val image = EpinglesSport.image(nom, densite)!!
                        Image(image.asImageBitmap(), null, Modifier.size((image.width / densite).dp, (image.height / densite).dp))
                    }
                }
            }
        }
    }
}

/** Croquis 148 sur l'autoradio, 1024 × 600 : la carte Sport et la fiche, à largeur de téléphone. */
class CapturesIgorSportAutoradio {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = com.android.resources.Density.MEDIUM,
        orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun carteSport() = paparazzi.snapshot { EcranSport(etatSport()) }
    @Test fun ficheCourse() = paparazzi.snapshot { EcranSport(etatSport(fiche = true)) }
}

/** L'autoradio en 1280 × 720 : la fiche de course tient, ses deux boutons restent au pied de la feuille. */
class CapturesIgorSportAutoradio1280 {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 160, ydpi = 160, density = com.android.resources.Density.MEDIUM,
        orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
    ))
    @org.junit.Before fun heure() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris")) }

    @Test fun ficheCourse() = paparazzi.snapshot { EcranSport(etatSport(fiche = true)) }
}

