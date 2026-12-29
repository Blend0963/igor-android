package work.igor.voiture.ecrans

import android.view.MotionEvent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.messages.EtapeMessage
import work.igor.voiture.ecrans.messages.QuestionMessage
import work.igor.voiture.guidage.SorteRecherche
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu
import java.awt.image.BufferedImage

/** Le bouton « Portail » sur l'écran entier de l'autoradio, avec de vrais touchers : ce qui part, et surtout ce qui ne part pas. */
class PortailGesteTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(1024, 600, 160, Density.MEDIUM), snapshotHandler = Rien())
    private val tuile = .238f to .925f

    /** Un doigt posé sur la tuile [ms], levé en [ou] ; le nombre d'ordres partis. */
    private fun ordres(ms: Long, etat: EtatEcrans = EtatEcrans(), message: EtapeMessage? = null, tuile: Pair<Float, Float> = this.tuile, portail: EtatPortail = EtatPortail.Pret, ou: Pair<Float, Float> = tuile, second: PortailVu = PortailVu(2, "Sud", EtatPortail.EnAttente), avant: () -> Unit = {}): Int {
        avant()
        val portes = FaussesPortes(Jeu.LECTURE, reglages = Jeu.REGLAGES.copy(portails = listOf(PortailVu(1, "Nord", portail), second)), message = message)
        val vue = ComposeView(paparazzi.context)
        vue.setContent {
            HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE)
            LaunchedEffect(Unit) {
                var t = 1000L
                fun touche(action: Int, p: Pair<Float, Float>) { t += 16; val m = MotionEvent.obtain(1000L, t, action, p.first * vue.width, p.second * vue.height, 0); vue.dispatchTouchEvent(m); m.recycle() }
                delay(200); touche(MotionEvent.ACTION_DOWN, tuile)
                if (ou != tuile) { delay(50); touche(MotionEvent.ACTION_MOVE, ou) }
                delay(ms); touche(MotionEvent.ACTION_UP, ou)
            }
        }
        paparazzi.gif(vue, "portail", start = 0, end = ms + 700, fps = 20)
        return portes.gestes.count { it is GesteAutoradio.OuvrirPortail }
    }

    @Test fun `tenu une demi-seconde, un seul ordre, meme garde plus longtemps`() { assertEquals(1, ordres(700)) }
    @Test fun `garde deux secondes, toujours un seul`() { assertEquals(1, ordres(2_000)) }
    @Test fun `un appui court n'ouvre rien`() { assertEquals(0, ordres(250)) }
    @Test fun `le doigt qui sort de la tuile annule`() { assertEquals(0, ordres(900, ou = .238f to .5f)) }
    @Test fun `deconnecte ou pendant l'envoi, rien ne part`() { assertEquals(0, ordres(900, portail = EtatPortail.Deconnecte)) }
    @Test fun `le second, en attente de construction, ne se commande pas`() { assertEquals(0, ordres(900, tuile = .335f to .925f)) }
    @Test fun `celui de l'interphone attend un oui`() {
        val e = EtatEcrans()
        assertEquals(0, ordres(100, e, second = PortailVu(PortailVu.INTERPHONE, "Sud", EtatPortail.Pret), tuile = .335f to .925f))
        assertEquals("Ouvrir le portail « Sud » ?", e.confirmation?.titre)
        assertEquals(GesteAutoradio.OuvrirPortail(PortailVu.INTERPHONE, "Sud"), e.confirme(Jeu.LECTURE, Jeu.MAINTENANT))
    }
    @Test fun `sa question s'en va seule`() {
        val e = EtatEcrans()
        assertEquals(0, ordres(15_500, e, second = PortailVu(PortailVu.INTERPHONE, "Sud", EtatPortail.Pret), tuile = .335f to .925f, ou = .335f to .5f, avant = { e.demande(GesteAutoradio.OuvrirPortail(PortailVu.INTERPHONE), Jeu.LECTURE) }))
        assertEquals(null, e.confirmation)
    }
    @Test fun `sa question ne reste pas sous un message`() {
        val e = EtatEcrans().apply { demande(GesteAutoradio.OuvrirPortail(PortailVu.INTERPHONE), Jeu.LECTURE) }
        ordres(300, e, message = EtapeMessage.Question("Camille", QuestionMessage.Lire))
        assertEquals(null, e.confirmation)
    }
    @Test fun `celui de l'interphone, pendant l'envoi, ne demande rien`() {
        val e = EtatEcrans()
        assertEquals(0, ordres(100, e, second = PortailVu(PortailVu.INTERPHONE, "Sud", EtatPortail.Envoi), tuile = .335f to .925f))
        assertEquals(null, e.confirmation)
    }
    @Test fun `pas deux ordres de suite`() { assertEquals(0, ordres(900, portail = EtatPortail.Envoi)) }
    @Test fun `une question en plein ecran le cache, il ne s'ouvre pas au travers`() { assertEquals(0, ordres(900, message = EtapeMessage.Question("Camille", QuestionMessage.Lire))) }
    @Test fun `une fenetre non plus`() {
        val e = EtatEcrans().apply { ouvreChercher(SorteRecherche.Etape) }
        assertTrue(e.fenetresOuvertes().isNotEmpty()); assertEquals(0, ordres(900, e))
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)
