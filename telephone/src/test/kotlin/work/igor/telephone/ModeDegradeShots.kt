package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Said
import work.igor.commun.degrade.ApercuDegrade
import work.igor.telephone.horsligne.CleDegradeeActions
import work.igor.telephone.horsligne.CleDegradeeUi
import work.igor.telephone.horsligne.CleDegradeeVue

/** Le mode dégradé avec Mistral (11 décembre 2026) : la ligne de la clé dans les réglages, et le signe dans la conversation. */
class ModeDegradeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private fun reglage(ui: CleDegradeeUi) = paparazzi.snapshot {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).padding(16.dp)) { CleDegradeeVue(ui, CleDegradeeActions()) }
    }

    @Test fun cleEnregistree() = reglage(CleDegradeeUi(ApercuDegrade(ApercuDegrade.Sorte.SAISIE, "1234", false), saisie = true, dit = "Clé enregistrée : le site la donnera aussi à l'autoradio."))
    @Test fun cleEnAttente() = reglage(CleDegradeeUi(ApercuDegrade(ApercuDegrade.Sorte.SAISIE, "1234", true), saisie = true, confirmeEffacer = true))
    @Test fun cleSaisie() = reglage(CleDegradeeUi(ApercuDegrade(ApercuDegrade.Sorte.SITE, null, false), saisie = true, edition = true, tape = "cle-inventee-pour-la-capture"))
    @Test fun cleAucuneAutoradio() = reglage(CleDegradeeUi(ApercuDegrade(ApercuDegrade.Sorte.AUCUNE, null, false), saisie = false))

    @Test fun conversationDegradee() = paparazzi.snapshot {
        ConversationView(
            lines = listOf(
                Said(true, "Lance un minuteur de dix minutes"),
                Said(false, "C'est parti pour dix minutes. Je suis en mode dégradé : pas de maison pour l'instant.", listOf("Minuteur"), degrade = true),
                Said(true, "Allume le salon"),
                Said(false, "Le mode dégradé a atteint sa limite du jour (60 appels à Mistral). Il reprendra demain, ou dès que le site d'Igor répondra.", failed = true, degrade = true),
            ),
            busy = null, recording = false, typed = "", onTyped = {}, onSend = {}, onEye = {}, onBack = {}, env = Maquette.env, icons = Maquette.icons,
        )
    }

    @Test fun voletDegrade() = paparazzi.snapshot {
        Box(Modifier.fillMaxSize().background(Color(0xFFF1EEE8)), contentAlignment = Alignment.BottomCenter) {
            AskPanel(AskState.Answered("Il pleut demain ?", "D'après la météo gardée ce matin, un peu de pluie demain après-midi.", emptyList(), degrade = true), {}, {}, {})
        }
    }
}
