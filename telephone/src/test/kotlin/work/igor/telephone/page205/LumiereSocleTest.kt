package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.telephone.Pliant
import work.igor.theme.SocleIgor
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * La lumière sous les onglets (vigilance du propriétaire, 23 décembre 2026 : « une espèce de barre invisible à cet
 * endroit-là »). On compare les lignes de points autour des onglets, de la barre du bas, et des bords de deux pages en
 * train de glisser : d'une ligne à la suivante, la lumière ne saute jamais.
 */
class LumiereSocleTest {
    private class Garde : SnapshotHandler {
        val images = mutableListOf<BufferedImage>()
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
            override fun handle(image: BufferedImage) { images += BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(image, 0, 0, null); dispose() } } }
            override fun close() {}
        }
        override fun close() {}
    }
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = garde)
    private fun image(contenu: @Composable () -> Unit): BufferedImage {
        garde.images.clear()
        paparazzi.gif(ComposeView(paparazzi.context).apply { setContent { CompositionLocalProvider(work.igor.theme.LocalAnimationsReduites provides true) { SocleIgor(contenu = contenu) } } }, "lumiere", start = 0, end = 300, fps = 10)
        return garde.images.last()
    }

    /** Une page faite d'une seule carte, plus haute que l'écran : tout ce qui coupe la lumière s'y voit. */
    @Composable private fun Page(defile: Int, carte: Boolean) = PageObjet(null, rememberScrollState(defile)) {
        if (carte) Carte(null, Modifier.height(1600.dp)) {} else Spacer(Modifier.fillMaxWidth().height(1600.dp))
    }
    @Composable private fun Ecran(defile: Int = 0, carte: Boolean = true, glissement: Float = 0f, titres: Boolean = false) {
        // (La lueur est posée d'avance : une seconde image du même essai ne laisse pas le temps à son fondu.)
        val l = remember { LueurSocle(Color(184, 127, 66)) }
        Box(Modifier.fillMaxSize().fondSocle(l)) {
            CompositionLocalProvider(LocalLueurSocle provides l) {
                Socle(listOf("a", "b").map { PageSocle(it, if (titres) "Page $it" else " ", Traits205.maison, Color(184, 127, 66)) { Page(defile, carte) } }, "a", {}, BarreSocle(null, null, null) {}, glissement = glissement)
            }
        }
    }
    private fun BufferedImage.gris(x: Int, y: Int): Float { val p = getRGB(x, y); return ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3f }
    /** La lumière moyenne de la ligne [y], entre deux abscisses. */
    private fun BufferedImage.ligne(y: Int, x0: Float, x1: Float): Float { val a = (width * x0).toInt(); val b = (width * x1).toInt(); return (a until b).map { gris(it, y) }.average().toFloat() }
    private fun BufferedImage.colonne(x: Int, y0: Float, y1: Float): Float { val a = (height * y0).toInt(); val b = (height * y1).toInt(); return (a until b).map { gris(x, it) }.average().toFloat() }
    /** Un trait : une ligne qui s'écarte de la moyenne de ses voisines (une pente, elle, n'en est pas un). */
    private fun saut(v: List<Float>): Float = (1 until v.size - 1).maxOf { abs(v[it] - (v[it - 1] + v[it + 1]) / 2) }

    @Test fun `le fond et la lueur sont d'un seul tenant, du haut de l'ecran a la barre`() {
        val i = image { Ecran(carte = false) }
        assertTrue("la lueur est bien là", i.gris(i.width / 2, 2) > i.gris(i.width / 2, i.height / 2) + 8)
        val s = saut((0 until (i.height * .86f).toInt()).map { i.ligne(it, .02f, .98f) })
        assertTrue("une ligne coupe la lueur ($s)", s < 0.6f)
    }

    @Test fun `au repos, l'ombre d'une carte n'est pas coupee sous les onglets`() {
        val i = image { Ecran() }
        // De la barre d'état jusqu'au bord de la carte (au-dessus de lui : rien que la lumière et l'ombre claire).
        val s = saut((0 until (i.height * .087f).toInt()).map { i.ligne(it, .1f, .9f) })
        assertTrue("l'ombre est coupée ($s)", s < 0.8f)
    }

    @Test fun `une carte qui defile s'efface sous les onglets et sur la barre, sans arete`() {
        val i = image { Ecran(defile = 900) }
        val haut = (0 until (i.height * .3f).toInt()).map { i.ligne(it, .1f, .9f) }
        assertTrue("une arête sous les onglets (${saut(haut)})", saut(haut) < 0.8f)
        val bas = ((i.height * .75f).toInt() until (i.height * .895f).toInt()).map { i.ligne(it, .1f, .9f) }
        assertTrue("une arête au-dessus de la barre (${saut(bas)})", saut(bas) < 0.8f)
        // La carte a bien disparu derrière les onglets : on y retrouve le fond nu.
        val nu = image { Ecran(carte = false) }
        val y = (i.height * .045f).toInt()
        val e = i.ligne(y, .1f, .9f) to nu.ligne(y, .1f, .9f)
        assertTrue("la carte se voit encore derrière les onglets $e", abs(e.first - e.second) < 1f)
    }

    @Test fun `pendant un glissement, aucune ombre n'est coupee au bord des pages`() {
        for (defile in listOf(0, 900)) {
            val i = image { Ecran(defile = defile, glissement = 0.3f) }
            val bord = (i.width * .7f).toInt()
            // Entre les deux cartes : 28 points du croquis de chaque côté du bord commun.
            val marge = (i.width * 24f / 680f).toInt()
            val s = saut((bord - marge..bord + marge).map { i.colonne(it, .3f, .7f) })
            assertTrue("une ombre est coupée au bord des pages, défilée de $defile ($s)", s < 1.2f)
        }
    }
}
