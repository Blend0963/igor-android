package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalGraphicsContext
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** Le passage d'une page à l'autre (croquis 176), rendu image par image : la page rouge, puis la page bleue plus profonde. */
class PageQuiGlisseTest {
    private class Garde : SnapshotHandler {
        val images = mutableListOf<BufferedImage>()
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
            override fun handle(image: BufferedImage) {
                images += BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(image, 0, 0, null); dispose() } }
            }
            override fun close() {}
        }
        override fun close() {}
    }
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = garde)

    /**
     * Le passage de [depart] à [arrivee], arrêté à [reste] : la première page est dessinée, la page change, la seconde est
     * dessinée. (Tout dans un seul dessin : l'horloge de Paparazzi est commune à tous les essais et ne recule pas, rien ici
     * ne dépend d'elle.)
     */
    private fun image(depart: Int, arrivee: Int, reste: Float?, reduit: Boolean = false): BufferedImage {
        garde.images.clear()
        paparazzi.snapshot {
            val g = LocalGraphicsContext.current
            val p = remember { Passage(depart, depart, g.createGraphicsLayer(), g.createGraphicsLayer()) }
            Box(Modifier.fillMaxSize().background(Color.Black).drawWithContent {
                page = depart; with(p) { dessine() }
                page = arrivee; p.change(arrivee, arrivee, reduit); if (reste != null) p.reste = reste
                drawRect(Color.Black); with(p) { dessine() }
            }) { Canvas(Modifier.fillMaxSize()) { drawRect(if (page == 0) Color.Red else Color.Blue) } }
        }
        return garde.images.last()
    }
    private var page = 0
    private fun BufferedImage.rouge(x: Float) = getRGB((width * x).toInt().coerceAtMost(width - 1), height / 2) shr 16 and 255
    private fun BufferedImage.bleu(x: Float) = getRGB((width * x).toInt().coerceAtMost(width - 1), height / 2) and 255

    @Test fun `la page plus profonde arrive par la droite et l'ancienne s'efface dessous`() {
        val m = image(0, 1, 0.5f)
        assertEquals("la nouvelle, à droite", 255, m.bleu(0.99f)); assertEquals(0, m.rouge(0.52f))
        assertTrue("l'ancienne, à gauche, à demi effacée", m.rouge(0.05f) in 100..155 && m.bleu(0.05f) == 0)
    }

    @Test fun `le retour fait l'inverse`() {
        val m = image(1, 0, 0.8f)
        assertEquals("l'ancienne s'en va à droite", 255, m.bleu(0.99f)); assertEquals(255, m.bleu(0.25f))
        assertTrue("le tableau revient dessous", m.rouge(0.05f) in 30..80)
    }

    @Test fun `en place il ne reste que la nouvelle page`() {
        val m = image(0, 1, 0f)
        for (x in listOf(0.01f, 0.5f, 0.99f)) { assertEquals(255, m.bleu(x)); assertEquals(0, m.rouge(x)) }
    }

    @Test fun `animations supprimees, la page change d'un coup`() {
        val m = image(0, 1, null, reduit = true)
        for (x in listOf(0.01f, 0.5f, 0.99f)) { assertEquals(255, m.bleu(x)); assertEquals(0, m.rouge(x)) }
    }
}
