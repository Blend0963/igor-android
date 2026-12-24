package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.AskState
import work.igor.telephone.AskVolet
import work.igor.telephone.Pliant
import work.igor.voiture.ecrans.parler.SpecPaupiere
import work.igor.commun.VoiceLevel

/** Le volet d'Igor posé sur l'accueil, à la place que lui donne sa fenêtre ([PlaceVolet]). Le flou d'Android ne se capture pas. */
@Composable
private fun Volet(state: AskState, voix: VoiceLevel = VoiceLevel.Quiet, finFige: Long? = null) = MaquetteEssai.Avec {
    EcranEssai.Vue("pieces", SuiteEssai.env, board = SuiteEssai.board, barreVisible = false, dessus = {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val p = PlaceVolet.de(maxWidth.value, 0f)
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = p.bas.dp).width(p.largeur.dp)) {
                    AskVolet(state, voix, seuil = .3f, reduit = false, clavier = true, onTyped = {}, onSend = {}, onListen = {}, onKeyboard = {}, onTouch = {}, onDragDown = {},
                        ecran = DpSize(this@BoxWithConstraints.maxWidth, this@BoxWithConstraints.maxHeight), onDiscussion = {}, finFige = finFige)
                }
            }
        }
    })
}

private const val DEMANDE = "Mets une ambiance de lecture"
private val REPONSE = AskState.Answered(DEMANDE, "C'est fait. J'ai baissé le séjour à 40 % et éteint le bureau.", emptyList())

class VoletIgorShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun ecoute() = paparazzi.snapshot { Volet(AskState.Listening(DEMANDE), VoiceLevel(.6f, 4)) }
    @Test fun ecouteSilence() = paparazzi.snapshot { Volet(AskState.Listening("")) }
    @Test fun longuePhrase() = paparazzi.snapshot { Volet(AskState.Listening("Baisse la lumière du salon, ferme les volets de la chambre et dis à Camille que le dîner est prêt dans dix minutes"), VoiceLevel(.3f, 4)) }
    @Test fun reflexion() = paparazzi.snapshot { Volet(AskState.Thinking(DEMANDE)) }
    @Test fun reponse() = paparazzi.snapshot { Volet(REPONSE) }
    @Test fun reponseLongue() = paparazzi.snapshot { Volet(REPONSE.copy(answer = List(30) { "Une ligne de la réponse." }.joinToString("\n"), done = listOf("Séjour · 40 %", "Bureau · éteint"))) }
    @Test fun reponseDeezer() = paparazzi.snapshot { Volet(AskState.Answered("C'est quoi cette chanson ?", "C'est Le Phare, de Lune Rousse.", emptyList(), deezer = "3135556")) }
    @Test fun clavier() = paparazzi.snapshot { Volet(AskState.Typing("Baisse la lumière")) }
    @Test fun erreur() = paparazzi.snapshot { Volet(AskState.Failed(DEMANDE, "Igor ne répond pas. Réessayez.")) }
    @Test fun musique() = paparazzi.snapshot { Volet(AskState.Musique(), VoiceLevel(.7f, 5)) }
    @Test fun fin() = paparazzi.snapshot { Volet(REPONSE, finFige = SpecPaupiere.FERME_DUREE / 2) }
}

class VoletIgorDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun ecouteDeplie() = paparazzi.snapshot { Volet(AskState.Listening(DEMANDE), VoiceLevel(.6f, 4)) }
    @Test fun reponseDeplie() = paparazzi.snapshot { Volet(REPONSE) }
}

class PlaceVoletTest {
    @Test fun `la carte tient dans l'ecran, pliee comme depliee, et passe au-dessus de la barre d'Android`() {
        val plie = PlaceVolet.de(411f, 24f); val deplie = PlaceVolet.de(790f, 0f)
        assertEquals(411f * 636 / 680, plie.largeur, .6f); assertTrue(plie.bas >= 28f)
        assertEquals(790f * 760 / 1420, deplie.largeur, 1f); assertTrue(deplie.bas > 10f)
    }
}
