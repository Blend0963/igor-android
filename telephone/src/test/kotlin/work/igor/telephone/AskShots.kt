package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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

class AskShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    /** Over another, light application, without a veil (croquis 53): the application stays as it is. */
    @Composable private fun Over(state: AskState, voice: VoiceLevel = VoiceLevel.Quiet) =
        CompositionLocalProvider(LocalInspectionMode provides true) {
            Box(Modifier.fillMaxSize().background(Color(0xFFF1EEE8)), contentAlignment = Alignment.BottomCenter) { AskPanel(state, {}, {}, {}, voice = voice) }
        }

    /** Listening: the bars at the voice's level (a reading of a voice, as the microphone gives it). */
    @Test fun ecoute() = paparazzi.snapshot { Over(AskState.Listening("Baisse la lumière"), VoiceLevel(0.8f, 4)) }
    /** The end of the sentence heard: the ring turns around the eye, the bars rest. */
    @Test fun reflexion() = paparazzi.snapshot { Over(AskState.Thinking("Baisse la lumière du salon")) }
    @Test fun reponse() = paparazzi.snapshot { Over(AskState.Answered("Baisse la lumière du salon", "C'est fait, le salon est à 30 %.", listOf("Salon · 30 %"))) }
    @Test fun clavier() = paparazzi.snapshot { Over(AskState.Typing("")) }
    /** Le bouton clavier touché, la question écrite : « Envoyer » s'allume (le clavier d'Android, sous le volet, n'est pas dessiné). */
    @Test fun ecriture() = paparazzi.snapshot { Over(AskState.Typing("Quelle température dans le salon ?")) }
    @Test fun echec() = paparazzi.snapshot { Over(AskState.Failed("Ouvre la porte", "Ce téléphone n'a pas le droit de le faire.")) }
}

class DisarmShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    @Test fun code() = paparazzi.snapshot { DisarmView("4321", "Code faux. Encore 2 essais." to false, false, {}, {}) }
}
