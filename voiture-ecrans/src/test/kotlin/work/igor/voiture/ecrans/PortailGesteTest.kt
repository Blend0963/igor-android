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
import work.igor.voiture.portail.LieuPortail
import work.igor.voiture.portail.PortailVu
import java.awt.image.BufferedImage

/** La fenêtre « Portails » sur l'écran entier de l'autoradio, avec de vrais touchers : ce qui part, et surtout ce qui ne part pas. */
class PortailGesteTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(1024, 600, 160, Density.MEDIUM), snapshotHandler = Rien())
    // Deux lignes, l'une au-dessus de l'autre (croquis 241).
    private val gauche = .27f to .577f
    private val droite = .27f to .75f
    private val bouton = .3f to .925f

    /** Un doigt posé en [sur] pendant [ms], levé en [ou] ; les ordres partis. */
    private fun ordres(ms: Long, etat: EtatEcrans = EtatEcrans().apply { basculePortails() }, message: EtapeMessage? = null, sur: Pair<Float, Float> = gauche, portail: EtatPortail = EtatPortail.Pret, ou: Pair<Float, Float> = sur, reste: Long = 700, lieu: LieuPortail? = null): List<Int> {
        val portes = FaussesPortes(Jeu.LECTURE, reglages = Jeu.REGLAGES.copy(portails = listOf(PortailVu(1, "Nord", portail, lieu), PortailVu(PortailVu.INTERPHONE, "Sud", EtatPortail.Pret))), message = message)
        val vue = ComposeView(paparazzi.context)
        vue.setContent {
            HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE)
            LaunchedEffect(Unit) {
                var t = 1000L
                fun touche(action: Int, p: Pair<Float, Float>) { t += 16; val m = MotionEvent.obtain(1000L, t, action, p.first * vue.width, p.second * vue.height, 0); vue.dispatchTouchEvent(m); m.recycle() }
                delay(200); touche(MotionEvent.ACTION_DOWN, sur)
                if (ou != sur) { delay(50); touche(MotionEvent.ACTION_MOVE, ou) }
                delay(ms); touche(MotionEvent.ACTION_UP, ou)
            }
        }
        paparazzi.gif(vue, "portail", start = 0, end = ms + reste, fps = 20)
        return portes.gestes.filterIsInstance<GesteAutoradio.OuvrirPortail>().map { it.numero }
    }
    private val rien = emptyList<Int>()

    @Test fun `maintenu une seconde, un seul ordre, meme garde plus longtemps`() { assertEquals(listOf(1), ordres(1_300)) }
    @Test fun `garde trois secondes, toujours un seul`() { assertEquals(listOf(1), ordres(3_000)) }
    @Test fun `le meme geste pour l'interphone, sans question`() {
        val e = EtatEcrans().apply { basculePortails() }
        assertEquals(listOf(PortailVu.INTERPHONE), ordres(1_300, e, sur = droite)); assertEquals(null, e.confirmation)
    }
    @Test fun `un appui court n'envoie rien`() { assertEquals(rien, ordres(700)) }
    @Test fun `un appui court sur l'interphone non plus`() { assertEquals(rien, ordres(700, sur = droite)) }
    @Test fun `le doigt qui sort du menu annule`() { assertEquals(rien, ordres(1_500, ou = .31f to .1f)) }
    @Test fun `deconnecte ou pendant l'envoi, rien ne part`() { assertEquals(rien, ordres(1_500, portail = EtatPortail.Deconnecte)) }
    @Test fun `pas deux ordres de suite`() { assertEquals(rien, ordres(1_500, portail = EtatPortail.Envoi)) }
    @Test fun `le bouton de la barre ouvre la fenetre, sans rien envoyer meme garde`() {
        val e = EtatEcrans(); assertEquals(rien, ordres(1_500, e, sur = bouton)); assertTrue(e.portails != null)
    }
    @Test fun `le meme bouton la ferme`() { val e = EtatEcrans().apply { basculePortails() }; ordres(100, e, sur = bouton); assertEquals(null, e.portails) }
    @Test fun `toucher a cote la ferme`() { val e = EtatEcrans().apply { basculePortails() }; assertEquals(rien, ordres(100, e, sur = .02f to .4f)); assertEquals(null, e.portails) }
    @Test fun `un message par-dessus la ferme, rien ne part au travers`() {
        val e = EtatEcrans().apply { basculePortails() }
        assertEquals(rien, ordres(1_500, e, message = EtapeMessage.Question("Camille", QuestionMessage.Lire))); assertEquals(null, e.portails)
    }
    @Test fun `la voix aussi`() { val e = EtatEcrans().apply { basculePortails(); parler = true }; assertEquals(rien, ordres(1_500, e)); assertEquals(null, e.portails) }
    @Test fun `une autre fenetre la remplace`() {
        val e = EtatEcrans().apply { basculePortails(); ouvreChercher(SorteRecherche.Etape) }
        assertEquals(null, e.portails); assertEquals(rien, ordres(1_500, e))
    }
    @Test fun `sur place, l'impulsion part sans question`() { assertEquals(listOf(1), ordres(1_300, lieu = LieuPortail(48.8566, 2.3522))) }
    @Test fun `loin du portail, rien ne part sans Confirmer`() {
        val e = EtatEcrans().apply { basculePortails() }
        assertEquals(rien, ordres(1_300, e, lieu = LieuPortail(47.0, 2.0)))
        assertEquals("Nord semble loin", e.confirmation?.titre); assertTrue(e.confirmation!!.detail.startsWith("À 20"))
        assertEquals(GesteAutoradio.OuvrirPortail(1), e.confirme(Jeu.LECTURE, Jeu.MAINTENANT)); assertEquals(null, e.confirmation)
    }
    @Test fun `le doigt garde pendant la question ne la confirme pas`() {
        val e = EtatEcrans().apply { basculePortails() }
        assertEquals(rien, ordres(3_000, e, lieu = LieuPortail(47.0, 2.0))); assertTrue(e.confirmation != null)
        assertTrue(e.retour()); assertEquals(null, e.confirmation)
    }
    @Test fun `position inconnue ou ancienne - la meme question`() {
        val p = listOf(PortailVu(1, "Nord", EtatPortail.Pret, LieuPortail(48.8566, 2.3522)))
        for (v in listOf(Jeu.LECTURE.copy(position = null), Jeu.LECTURE.copy(position = Jeu.LECTURE.position!!.copy(a = Jeu.MAINTENANT - 90_000)))) {
            val e = EtatEcrans(); assertEquals(null, e.demande(GesteAutoradio.OuvrirPortail(1), v, Jeu.REGLAGES.copy(portails = p), Jeu.MAINTENANT))
            assertEquals("Position inconnue", e.confirmation?.titre)
        }
    }
    @Test fun `le retour d'Android la ferme`() { val e = EtatEcrans().apply { basculePortails() }; assertTrue(e.aRefermer); e.retour(); assertEquals(null, e.portails) }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)
