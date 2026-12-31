package work.igor.telephone.page205

import android.view.MotionEvent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import java.awt.image.BufferedImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.telephone.Pliant
import work.igor.telephone.page205.musique.Gestes
import work.igor.telephone.page205.musique.PageLecture
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique

/** La vignette de ce qui joue, avec de vrais touchers : le morceau change, le lecteur se range, un petit geste n'y fait rien. */
class VignetteGestesTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = Rien())
    private val vu = mutableListOf<String>(); private var range = 0

    private fun glisse(a: Pair<Float, Float>, de: Pair<Float, Float> = .5f to .3f) {
        val client = ClientMusique { object : Porte { override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { body?.let { vu += it.decodeToString() }; return Answer(200, """{"ok":true}""") } } }
        val m = MusiqueEssai.musique(VueMusique.Lecture); val vue = ComposeView(paparazzi.context)
        vue.setContent {
            MaquetteEssai.Avec { BoxWithConstraints { AuxMesures(maxWidth, maxHeight) { PageLecture({ range++ }, Gestes(m, 0) { f -> runBlocking { f(client) } }) { Spacer(Modifier.height(300.dp)) } } } }
            LaunchedEffect(Unit) {
                var t = 1000L
                fun touche(action: Int, x: Float, y: Float) { t += 16; val e = MotionEvent.obtain(1000L, t, action, x * vue.width, y * vue.height, 0); vue.dispatchTouchEvent(e); e.recycle() }
                delay(100); touche(MotionEvent.ACTION_DOWN, de.first, de.second)
                for (i in 1..10) { delay(20); touche(MotionEvent.ACTION_MOVE, de.first + (a.first - de.first) * i / 10, de.second + (a.second - de.second) * i / 10) }
                delay(20); touche(MotionEvent.ACTION_UP, a.first, a.second)
            }
        }
        paparazzi.gif(vue, "geste", start = 0, end = 900, fps = 20)
    }

    @Test fun `a gauche, le morceau suivant`() { glisse(.1f to .31f); assertEquals("$vu", 1, vu.size); assertTrue("$vu", "suivant" in vu[0]); assertEquals(0, range) }
    @Test fun `a droite, le precedent`() { glisse(.9f to .29f); assertEquals("$vu", 1, vu.size); assertTrue("$vu", "precedent" in vu[0]); assertEquals(0, range) }
    @Test fun `vers le bas, le lecteur se range`() { glisse(.52f to .65f); assertEquals(1, range); assertTrue(vu.isEmpty()) }
    @Test fun `un petit geste, ou vers le haut, n'y change rien`() { glisse(.42f to .3f); glisse(.5f to .1f); assertEquals(0, range); assertTrue("$vu", vu.isEmpty()) }
}
