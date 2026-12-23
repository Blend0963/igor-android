package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.VoiceLevel
import work.igor.voiture.ecrans.parler.SpecPaupiere

/**
 * L'écran réel de [AskActivity] ([AskVolet], ce que sa fenêtre montre), par-dessus une autre application claire : la
 * fente de l'écoute (croquis 74, 2.1) branchée, la réflexion, la réponse, et la fin « téléphone » en cours.
 */
class AskVoletShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Composable private fun Ecran(state: AskState, voice: VoiceLevel = VoiceLevel.Quiet, finFige: Long? = null, reduit: Boolean = false) =
        // Paparazzi n'avance pas l'horloge : le dessin est posé tel qu'il finit (le ressort posé, la paupière ouverte).
        CompositionLocalProvider(LocalInspectionMode provides true) { Box(Modifier.fillMaxSize().background(Color(0xFFF1EEE8)), contentAlignment = Alignment.BottomCenter) {
            AskVolet(
                state, voice, seuil = Micro.seuil(autoradio = false), reduit = reduit, clavier = true,
                onTyped = {}, onSend = {}, onListen = {}, onKeyboard = {}, onTouch = {}, onDragDown = {}, finFige = finFige,
            )
        } }

    /**
     * Croquis 183 : le volet translucide, tel que l'appareil le dessine quand Android floute derrière lui. Paparazzi ne sait
     * pas flouter entre deux fenêtres : ce qui se voit ici à travers est NET, le vrai flou ne se voit que sur un appareil.
     */
    @Test fun verreTranslucideSansSonFlou() = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true) { Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.BottomCenter) {
            AskVolet(AskState.Listening("Baisse la lumière du salon"), VoiceLevel(0.6f, 4), seuil = Micro.seuil(autoradio = false), reduit = false, clavier = true,
                onTyped = {}, onSend = {}, onListen = {}, onKeyboard = {}, onTouch = {}, onDragDown = {}, palier = work.igor.commun.theme.PalierVerre.Flou, verreFige = 1f)
        } }
    }

    /** L'écoute, voix forte : la pupille dilatée au-delà du cercle pointillé du seuil. */
    @Test fun ecouteVoix() = paparazzi.snapshot { Ecran(AskState.Listening(""), VoiceLevel(0.8f, 4)) }
    /** L'écoute, en silence : la pupille au plus petit, le cercle du seuil autour. */
    @Test fun ecouteSilence() = paparazzi.snapshot { Ecran(AskState.Listening("")) }
    /** Les mots arrivent : l'onde reste, le trait rouge au bout du dernier mot. Le volet a la même hauteur qu'au silence. */
    @Test fun ecouteVoixEtTexte() = paparazzi.snapshot { Ecran(AskState.Listening("Baisse la lumière du salon"), VoiceLevel(0.6f, 4)) }
    /** Une longue phrase : ses deux dernières lignes, le volet ne grandit pas. */
    @Test fun ecouteLonguePhrase() = paparazzi.snapshot { Ecran(AskState.Listening("Baisse la lumière du salon, ferme les volets de la chambre et dis à Camille que le dîner est prêt dans dix minutes"), VoiceLevel(0.3f, 4)) }
    @Test fun reflexion() = paparazzi.snapshot { Ecran(AskState.Thinking("Baisse la lumière du salon")) }
    /** Croquis 83, 1 : le mode essai de « Musique entendue » (ce que le petit modèle entend, en cyan). */
    @Test fun ecouteEssai() = paparazzi.snapshot { Ecran(AskState.Listening("", essai = "musique 85 % · parole 5 %"), VoiceLevel(0.6f, 3)) }
    /** Croquis 83, 1 : le morceau écouté (le disque, l'arc des 10 s, l'égaliseur rouge). */
    @Test fun musique() = paparazzi.snapshot { Ecran(AskState.Musique(), VoiceLevel(0.7f, 5)) }
    @Test fun musiqueCherche() = paparazzi.snapshot { Ecran(AskState.Musique(cherche = true), VoiceLevel(0.7f, 5)) }
    @Test fun reponse() = paparazzi.snapshot { Ecran(AskState.Answered("Baisse la lumière du salon", "C'est fait, le salon est à 30 %.", listOf("Salon · 30 %"))) }
    /** « C'est quoi cette chanson ? » reconnue, avec son numéro chez Deezer : le bouton « Ouvrir dans Deezer ». */
    @Test fun reponseDeezer() = paparazzi.snapshot { Ecran(AskState.Answered("C'est quoi cette chanson ?", "C'est Le Phare, de Lune Rousse.", emptyList(), deezer = "3135556")) }
    /** Une réponse encore en Markdown (un tableau) : rien de brut n'est montré. */
    @Test fun reponseMarkdown() = paparazzi.snapshot { Ecran(AskState.Answered("La consommation ?", "**Hier** : 12 kWh.\n| Pièce | kWh |\n|---|---|\n| Salon | 5 |", emptyList())) }
    /** La fin : la paupière se ferme sur place. */
    @Test fun finFermeture() = paparazzi.snapshot { Ecran(AskState.Answered("Baisse la lumière du salon", "C'est fait.", emptyList()), finFige = SpecPaupiere.FERME_DUREE / 2) }
    /** La fin : le trait descend vers la barre de geste, le volet s'efface. */
    @Test fun finDescente() = paparazzi.snapshot { Ecran(AskState.Answered("Baisse la lumière du salon", "C'est fait.", emptyList()), finFige = SpecPaupiere.DESCENTE_DEBUT + SpecPaupiere.DESCENTE_DUREE / 2) }
}

/** Le même volet sur l'autoradio (1024 × 600), sans clavier. */
class AskVoletAutoradioShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = ECRAN_1024)
    @Composable private fun Ecran(state: AskState, voice: VoiceLevel) = CompositionLocalProvider(LocalInspectionMode provides true) {
        Box(Modifier.fillMaxSize().background(Color(0xFF22262C)), contentAlignment = Alignment.BottomCenter) {
            AskVolet(state, voice, seuil = Micro.seuil(autoradio = true), reduit = false, clavier = false,
                onTyped = {}, onSend = {}, onListen = {}, onKeyboard = {}, onTouch = {}, onDragDown = {})
        }
    }
    @Test fun ecouteSilence() = paparazzi.snapshot { Ecran(AskState.Listening(""), VoiceLevel.Quiet) }
    @Test fun ecouteVoixEtTexte() = paparazzi.snapshot { Ecran(AskState.Listening("Emmène-moi à la maison"), VoiceLevel(0.6f, 4)) }
}
