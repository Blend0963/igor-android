package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Categorie
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FicheLieu
import work.igor.commun.explorer.Incident
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.LieuGarde
import work.igor.commun.explorer.LieuVu
import work.igor.commun.explorer.MesLieux
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ResultatRecherche
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.PhraseIgor
import work.igor.explorer.ecrans.etat.SorteFiche
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.FondFactice
import work.igor.explorer.ecrans.ui.HeureChercher
import java.time.LocalDateTime

// Les captures de l'équipe « chercher » (croquis 59, images 3 et 4) : l'état est rempli à la main, sans moteur
// (pas de geo), à 17 h 42 un mercredi comme le croquis.

private object RienC : ActionsExplorer {
    override fun parlerAIgor() {}
    override fun maison() {}
}

private val HEURE = LocalDateTime.of(2026, 12, 2, 17, 42)
private val ICI = PointGeo(48.8566, 2.3522)

@Composable
private fun EcranC(etat: ExplorerEtat) = CompositionLocalProvider(HeureChercher provides HEURE) {
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        EcranExplorer(etat, ContexteExplorer(null, CarteFactice(), RienC, igor = null)) { FondFactice(Eclairage.NUIT) }
    }
}

/**
 * La fiche seule, avec l'article de Wikipédia qu'igor-geo a trouvé dans une autre langue (le libellé le plus long) et
 * sans phrase d'Igor (il n'a rien à dire : pas de bulle). L'article arrive après la première image : l'écran entier ne le montrerait pas.
 */
@Composable
private fun FicheWiki() = Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
        val page = work.igor.commun.explorer.PageWiki("de", "Exemple", "https://de.wikipedia.org/wiki/Exemple", "", repli = true)
        work.igor.explorer.ecrans.panneaux.VueLieu(
            work.igor.commun.explorer.Fiches.vue(ZINC, FicheLieu(note = 8.8, prix = "€€", ouvert = true, categorie = "Bistrot"), ICI, HEURE, page),
            SorteFiche.LIEU, PhraseIgor.Aucune, false, null, null, null, null, null, false,
        )
    }
}

private fun lieu(id: String, nom: String, sc: String, dLat: Double, dLon: Double, h: String? = null, vararg infos: Pair<String, String>) =
    Lieu(id, PointGeo(ICI.lat + dLat, ICI.lon + dLon), "x", sc, nom, 3, infos = (listOfNotNull(h?.let { "opening_hours" to it }) + infos).toMap())

private fun avecPosition() = ExplorerEtat().also { it.carte.recoitPosition(PositionCarte(ICI, null, 0.0, 8.0, 0L)) }

private val GARDES = MesLieux(
    maison = LieuGarde("home", "Maison", PointGeo(48.85, 2.40)), travail = LieuGarde("work", "Travail", PointGeo(48.89, 2.24)),
    lieux = listOf(LieuGarde("a1b2c3d4e5f6", "Le Petit Zinc", PointGeo(48.8566, 2.357)), LieuGarde("a1b2c3d4e5f7", "Gare de Lyon", PointGeo(48.8443, 2.3744))),
    partage = true,
)

private fun etatRecherche() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES
    e.recherche.texte.value = "pharm"
    e.recherche.resultats.value = listOf(
        ResultatRecherche("Pharmacie du Centre", "3 rue de Rivoli, Paris", PointGeo(48.8597, 2.3536)),
        ResultatRecherche("Pharmacie Voltaire", "boulevard Voltaire, Paris", PointGeo(48.8610, 2.3640)),
        ResultatRecherche("Pharmacie de la Gare", "place Louis-Armand, Paris", PointGeo(48.8450, 2.3740)),
    )
    e.recherche.historique.value = listOf(ResultatRecherche("Gare de Lyon", "Paris 12e", PointGeo(48.8443, 2.3744)))
    e.panneaux.ouvre(Panneau.RECHERCHE)
}

private fun etatCategorie() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES
    e.recherche.categorie.value = Categorie.PHARMACIES
    e.recherche.genre.value = work.igor.commun.explorer.ZoneRecherche.deCategorie(Categorie.PHARMACIES)
    e.recherche.lieuxCategorie.value = listOf(
        lieu("n1", "Pharmacie du Centre", "pharmacy", 0.004, 0.0, "Mo-Su 08:00-21:00"),
        lieu("n2", "Pharmacie Voltaire", "pharmacy", 0.006, 0.007, "Mo-Sa 09:00-20:00"),
        lieu("n3", "Pharmacie de la Gare", "pharmacy", -0.011, 0.002, "Mo-Fr 09:00-17:00"),
    )
    e.panneaux.ouvre(Panneau.RECHERCHE)
}

/** Travail pas encore défini, sa case touchée : la recherche l'attend (12 décembre). */
private fun etatTravailADefinir() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES.copy(travail = null)
    e.recherche.aDefinir.value = work.igor.commun.explorer.PlaceNommee.TRAVAIL
    e.panneaux.ouvre(Panneau.RECHERCHE)
}

/** Travail défini, sa case appuyée longtemps : « Changer » ou « Retirer ». */
private fun etatMenuTravail() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES
    e.recherche.menuMonLieu.value = work.igor.commun.explorer.PlaceNommee.TRAVAIL
    e.panneaux.ouvre(Panneau.RECHERCHE)
}

private val ZINC = lieu("n42", "Le Petit Zinc", "restaurant", 0.0, 0.0048, "Mo-Su 12:00-23:00",
    "addr:housenumber" to "12", "addr:street" to "rue Voltaire", "cuisine" to "burger", "phone" to "+33 1 23 45 67 89", "website" to "https://example.org")

private fun etatFiche() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES.copy(lieux = emptyList())
    e.lieu.lieu.value = ZINC
    e.lieu.fiche.value = FicheLieu(note = 8.8, prix = "€€", ouvert = true, categorie = "Bistrot")
    e.lieu.phrase.value = PhraseIgor.Dite("Burgers maison et tartare réputés, ambiance de quartier. Peu d'attente avant 20 h, c'est le bon moment.")
    e.panneaux.ouvre(Panneau.LIEU)
}

private fun etatCePoint() = avecPosition().also { e ->
    e.lieu.lieu.value = Lieu("pt", PointGeo(48.8571, 2.3581), "", "", "Ce point", 5)
    e.lieu.sorte.value = SorteFiche.CE_POINT
    e.lieu.pres.value = "près de Le Petit Zinc (40 m)"
    e.panneaux.ouvre(Panneau.LIEU)
}

private fun etatIncident() = avecPosition().also { e ->
    val i = Incident("a", "closed", "Route fermée", true, "Travaux sur la chaussée", "rue de Rivoli", "rue du Louvre", listOf("D 7"), 0,
        listOf(PointGeo(48.858, 2.345), PointGeo(48.859, 2.341)))
    e.lieu.lieu.value = Lieu("a", i.trace.first(), "", "", i.libelle, 5)
    e.lieu.incident.value = i
    e.lieu.sorte.value = SorteFiche.INCIDENT
    e.panneaux.ouvre(Panneau.LIEU)
}

private fun etatMaison() = avecPosition().also { e ->
    e.lieu.lieu.value = Lieu("maison", ICI, "", "", "Maison", 1)
    e.lieu.sorte.value = SorteFiche.MAISON
    e.chercher.aLaMaison.value = true
    e.panneaux.ouvre(Panneau.LIEU)
}

private fun etatLieux() = avecPosition().also { e ->
    e.chercher.mesLieux.value = GARDES
    e.chercher.couche.eteintes.value = setOf(Famille.SERVICES, Famille.HEBERGEMENT)
    e.panneaux.ouvre(Panneau.LIEUX)
}

private fun etatAutour() = avecPosition().also { e ->
    e.chercher.autour.actif.value = true
    e.chercher.autour.cap.value = 80.0
    e.chercher.autour.vus.value = listOf(
        LieuVu(lieu("c1", "Café des Arts", "cafe", 0.0004, 0.0025), 185.0, 82.0, 2.0),
        LieuVu(lieu("c2", "Boulangerie Martin", "bakery", 0.001, 0.002), 190.0, 54.0, -26.0),
        LieuVu(lieu("c3", "Square du Temple", "park", 0.003, 0.0), 330.0, 0.0, -80.0),
        LieuVu(lieu("c4", "Musée Carnavalet", "museum", -0.002, -0.003), 330.0, 225.0, 145.0),
    )
    e.panneaux.ouvre(Panneau.LIEUX)
}

private fun etatLieuxIgor() = avecPosition().also { e ->
    e.lieuxIgor.question.value = "Un resto ouvert ce soir, pas trop cher ?"
    e.lieuxIgor.phrase.value = "Le Petit Zinc est ouvert jusqu'à 23 h, à 5 minutes à pied ; sinon Chez Paul, un peu plus loin."
    e.lieuxIgor.lieux.value = listOf(ZINC, lieu("n43", "Chez Paul", "restaurant", 0.004, 0.009))
    e.panneaux.ouvre(Panneau.LIEUX_IGOR)
}

/** Le téléphone (Pixel 5). */
class ChercherShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Croquis 59, image 4 : la recherche en cours de frappe, Mes lieux, Autour de vous, les résultats. */
    @Test fun recherche() = paparazzi.snapshot { EcranC(etatRecherche()) }
    /** Image 4 : une tuile touchée (Pharmacies), ouvert / fermé et la distance. */
    @Test fun rechercheCategorie() = paparazzi.snapshot { EcranC(etatCategorie()) }
    /** Travail à définir : l'invite sous Mes lieux ; Travail défini, appuyé longtemps : Changer, Retirer. */
    @Test fun rechercheTravailADefinir() = paparazzi.snapshot { EcranC(etatTravailADefinir()) }
    @Test fun rechercheMenuTravail() = paparazzi.snapshot { EcranC(etatMenuTravail()) }
    /** Croquis 59, image 3 : la fiche d'un lieu et la phrase d'Igor (« Garder comme Maison · Travail », même pas gardé). */
    @Test fun ficheLieu() = paparazzi.snapshot { EcranC(etatFiche()) }
    /** Wikipédia quand l'article n'existe pas en français : le bouton dit sa langue ; Igor n'a rien à dire : pas de bulle. */
    @Test fun ficheLieuWikiPasEnFrancais() = paparazzi.snapshot { FicheWiki() }
    @Test fun fichePoint() = paparazzi.snapshot { EcranC(etatCePoint()) }
    @Test fun ficheIncident() = paparazzi.snapshot { EcranC(etatIncident()) }
    @Test fun ficheMaison() = paparazzi.snapshot { EcranC(etatMaison()) }
    /** L'onglet Lieux : Mes lieux, Autour de moi, les familles montrées sur la carte. */
    @Test fun panneauLieux() = paparazzi.snapshot { EcranC(etatLieux()) }
    @Test fun autourDeMoi() = paparazzi.snapshot { EcranC(etatAutour()) }
    /** « Autour de moi » sans position : dit tel quel, ce n'est pas « rien trouvé ». */
    @Test fun autourSansPosition() = paparazzi.snapshot {
        EcranC(ExplorerEtat().also { e ->
            e.chercher.autour.actif.value = true; e.chercher.autour.positionConnue.value = false; e.panneaux.ouvre(Panneau.LIEUX)
        })
    }
    /** Les épingles d'Igor comme sur la carte du site : neuf familles, la voiture en trajet, le prix, les stations. */
    @Test fun epingles() = paparazzi.snapshot { work.igor.explorer.ecrans.ui.PlancheEpingles(Modifier.fillMaxSize()) }
    /** Le calque des sentiers pendant qu'igor-geo les télécharge : l'écran le dit. */
    @Test fun sentiersEnChargement() = paparazzi.snapshot {
        EcranC(avecPosition().also { it.sentiers.avis.value = work.igor.commun.explorer.Sentiers.CHARGEMENT })
    }
    /** « Demander à Igor » sur la carte. */
    @Test fun lieuxIgor() = paparazzi.snapshot { EcranC(etatLieuxIgor()) }
}

/** L'autoradio, 1024 × 600 (160 dpi). */
class ChercherAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun recherche() = paparazzi.snapshot { EcranC(etatCategorie()) }
    @Test fun ficheLieu() = paparazzi.snapshot { EcranC(etatFiche()) }
}

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp, le plus serré). */
class ChercherAutoradio1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(
        screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
    ))

    @Test fun ficheLieu() = paparazzi.snapshot { EcranC(etatFiche()) }
}
