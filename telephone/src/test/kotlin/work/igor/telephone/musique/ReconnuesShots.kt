package work.igor.telephone.musique

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Favorite
import work.igor.commun.MusicCard
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.LecteurMontre
import work.igor.commun.musique.Reconnue
import work.igor.commun.musique.VueReconnues
import work.igor.telephone.IgorColors
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Les musiques reconnues (croquis 101, disposition A) : la carte sous le vrai lecteur (A1), juste après une
 * reconnaissance (A2), l'état vide (A4), la page « Tout voir » (A3), la recherche, la fiche, « Tout effacer ? » et le
 * bandeau. Titres et artistes inventés (ceux du croquis), heure figée au 11 décembre 2026, 18:50.
 */
class ReconnuesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(t: String) = LocalDateTime.parse(t).atZone(zone).toInstant().toEpochMilli()
    private val maintenant = ms("2026-12-11T18:50")
    private var n = 0
    private fun r(t: String, titre: String, artiste: String, a: AppareilReconnu, fois: Int = 1, album: String? = null, duree: Int? = null, deezer: String? = null) =
        Reconnue("0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f%02d".format(++n), ms(t), titre, artiste, album, duree, deezer, a, fois)

    private val liste = listOf(
        r("2026-12-11T18:38", "Les Néons de minuit", "Clara Vesper", AppareilReconnu.VOITURE, album = "Lumières lentes", duree = 222, deezer = "3135556"),
        r("2026-12-11T10:05", "Marée basse", "Les Phares Lointains", AppareilReconnu.MAISON),
        r("2026-12-11T08:40", "Sur la ligne 7", "Nour & Basile", AppareilReconnu.TELEPHONE, fois = 2),
        r("2026-12-10T18:22", "Poussière d'or", "Malo Rinaldi", AppareilReconnu.VOITURE),
        r("2026-12-10T13:10", "Café tropical", "Orchestre Saturne", AppareilReconnu.MAISON),
        r("2026-12-09T21:47", "Ciel de craie", "Inès Mareuil", AppareilReconnu.TELEPHONE),
        r("2026-12-09T17:05", "Vertige", "Les Satellites Doux", AppareilReconnu.VOITURE),
        r("2026-12-09T09:12", "Une chanson au titre vraiment beaucoup trop long pour tenir sur une ligne", "Un artiste au nom très long lui aussi", AppareilReconnu.MAISON, fois = 3),
    )

    private val lecteur = "media_player.salon"
    private val salon = LecteurMontre(lecteur, "Enceinte du salon")
    private val etats = mapOf(lecteur to EntityState(lecteur, "paused", JsonObject(mapOf("friendly_name" to JsonPrimitive("Enceinte du salon"), "media_title" to JsonPrimitive("FIP")))))
    private val carteMusique = MusicCard("musique", listOf(lecteur), listOf(
        Favorite("Deezer · Top France", "deezer://top-france", "playlist", null), Favorite("Deezer · Top Monde", "deezer://top-monde", "playlist", null),
    ))

    @Composable private fun SousLeLecteur(l: List<Reconnue>?, nouvelle: String? = null) =
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Le vrai chemin du tableau : la carte musique, puis ce que CardEnv.sousLecteur pose dessous.
            AnyCard(carteMusique, CardEnv(etats, sousLecteur = { CarteReconnuesVue(l, maintenant, zone, nouvelle) }), 360.dp)
        }

    /** A1 : la carte pleine sous le lecteur. */
    @Test fun carte() = paparazzi.snapshot { SousLeLecteur(liste) }

    /** A2 : juste après une reconnaissance faite ici, la nouvelle ligne en tête, bord pointillé violet. */
    @Test fun carteNouvelle() = paparazzi.snapshot {
        SousLeLecteur(listOf(r("2026-12-11T18:50", "Les Néons de minuit", "Clara Vesper", AppareilReconnu.TELEPHONE)) + liste.drop(1), nouvelle = "0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f%02d".format(n))
    }

    /** A4 : rien de reconnu encore. */
    @Test fun carteVide() = paparazzi.snapshot { SousLeLecteur(emptyList()) }

    /** Des titres trop longs : coupés proprement, le bouton Deezer reste entier. */
    @Test fun carteLongue() = paparazzi.snapshot { SousLeLecteur(liste.takeLast(3).reversed()) }

    /** A3 : la page « Tout voir », groupée par jour. */
    @Test fun page() = paparazzi.snapshot {
        PageReconnuesVue(VueReconnues.jours(liste, maintenant, zone), zone, null, {}, null, {}, suite = true)
    }

    @Test fun pageRecherche() = paparazzi.snapshot {
        PageReconnuesVue(VueReconnues.jours(VueReconnues.filtre(liste, "les", AppareilReconnu.VOITURE), maintenant, zone), zone, "les", {}, AppareilReconnu.VOITURE, {}, horsLigne = true)
    }

    @Test fun pageVideRecherche() = paparazzi.snapshot { PageReconnuesVue(emptyList(), zone, "xyz", {}, null, {}) }

    @Composable private fun SurLaPage(contenu: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        PageReconnuesVue(VueReconnues.jours(liste, maintenant, zone), zone, null, {}, null, {})
        Box(Modifier.fillMaxSize().background(Color(0x990C0B0A)))
        Box(Modifier.align(Alignment.BottomCenter)) { contenu() }
    }

    /** La fiche d'un morceau (commun au croquis). */
    @Test fun fiche() = paparazzi.snapshot { SurLaPage { FicheReconnueVue(liste[0], maintenant, zone, listOf(salon), onFavori = {}, onFile = {}) } }

    /** Plusieurs lecteurs montrés : l'appui sur « Jouer à la maison » déplie le choix. */
    @Test fun ficheChoixLecteur() = paparazzi.snapshot {
        SurLaPage { FicheReconnueVue(liste[0], maintenant, zone, listOf(salon, LecteurMontre("media_player.cuisine", "Radio de la cuisine")), choix = true, onFavori = {}, onFile = {}) }
    }

    /** Sans numéro Deezer : la recherche ; aucun lecteur montré : pas de « Jouer ». */
    @Test fun ficheSansDeezer() = paparazzi.snapshot { SurLaPage { FicheReconnueVue(liste[7], maintenant, zone, emptyList()) } }

    /** Après « Jouer sur … » : le bandeau. */
    @Test fun bandeauLecture() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize()) {
            PageReconnuesVue(VueReconnues.jours(liste, maintenant, zone), zone, null, {}, null, {})
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) { BandeauReconnues(Bandeau("Lecture lancée sur Enceinte du salon")) }
        }
    }

    @Test fun confirmeToutEffacer() = paparazzi.snapshot { SurLaPage { ConfirmeToutEffacer(8, {}, {}) } }

    @Test fun bandeau() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize()) {
            PageReconnuesVue(VueReconnues.jours(liste.drop(1), maintenant, zone), zone, null, {}, null, {})
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) { BandeauReconnues(Bandeau("Morceau supprimé", annuler = true)) }
        }
    }
}

/** La même carte et la fiche sur un petit téléphone (360 × 640 dp). */
class ReconnuesPetitShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, density = com.android.resources.Density.XHIGH, xdpi = 320, ydpi = 320)))

    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = LocalDateTime.parse("2026-12-11T18:50").atZone(zone).toInstant().toEpochMilli()
    private val l = listOf(
        Reconnue("0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f01", maintenant - 12 * 60_000, "Les Néons de minuit", "Clara Vesper", null, null, "1", AppareilReconnu.VOITURE, 1),
        Reconnue("0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f02", maintenant - 8 * 3_600_000, "Marée basse", "Les Phares Lointains", null, null, null, AppareilReconnu.MAISON, 1),
        Reconnue("0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f03", maintenant - 10 * 3_600_000, "Sur la ligne 7", "Nour & Basile", null, null, null, AppareilReconnu.TELEPHONE, 2),
    )

    @Test fun carte() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp)) { CarteReconnuesVue(l, maintenant, zone) }
    }

    @Test fun fiche() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(IgorColors.fond), contentAlignment = Alignment.BottomCenter) {
            FicheReconnueVue(l[0].copy(album = "Lumières lentes", dureeS = 222), maintenant, zone, listOf(LecteurMontre("media_player.salon", "Enceinte du salon")))
        }
    }
}
