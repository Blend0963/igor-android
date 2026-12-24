package work.igor.voiture.ecrans

import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot as Prise
import app.cash.paparazzi.SnapshotHandler
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import java.awt.image.BufferedImage
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** Les deux écrans de l'autoradio. */
internal fun ecranAutoradio(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)
internal val ECRAN_1024 = ecranAutoradio(1024, 600, 160, Density.MEDIUM)
internal val ECRAN_1280 = ecranAutoradio(1280, 720, 240, Density.HIGH)

/** Garde les images au lieu de les écrire, et relève à chacune combien d'images Compose a demandées jusque-là ([demandes]). */
internal class Garde : SnapshotHandler {
    val images = mutableListOf<BufferedImage>()
    val demandes = mutableListOf<Int>()
    var horloge: HorlogeComptee? = null
    /** Une empreinte et la clarté du centre de chaque image : une longue suite ne garde que sa dernière image. */
    val empreintes = mutableListOf<Int>()
    val centres = mutableListOf<Int>()
    var apres: (() -> Unit)? = null
    override fun newFrameHandler(snapshot: Prise, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler {
        override fun handle(image: BufferedImage) {
            empreintes += image.getRGB(0, 0, image.width, image.height, null, 0, image.width).contentHashCode()
            centres += image.clarte(image.width / 2, image.height / 2)
            images.clear()
            images += BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(image, 0, 0, null); dispose() } }
            horloge?.let { demandes += it.demandes }
            apres?.invoke()
        }
        override fun close() {}
    }
    override fun close() {}
    fun vide() { images.clear(); demandes.clear(); horloge = null; empreintes.clear(); centres.clear() }
}

/**
 * Le temps du banc : une horloge et une file de tâches à lui, avancées juste avant de dessiner chaque image. Celles
 * d'Android appartiennent au premier essai du processus et ne battent plus pour les suivants. [demandes] : le nombre
 * d'images où Compose avait quelque chose à faire ; il n'en demande aucune quand rien n'est animé ni changé.
 */
internal class HorlogeComptee : CoroutineDispatcher() {
    val battement = BroadcastFrameClock()
    private val file = ConcurrentLinkedQueue<Runnable>()
    var demandes = 0; private set

    override fun dispatch(context: CoroutineContext, block: Runnable) { file += block }
    private fun vide() { Snapshot.sendApplyNotifications(); while (true) (file.poll() ?: return).run() }
    fun avance(ms: Long) {
        vide(); if (!battement.hasAwaiters) return
        demandes++; battement.sendFrame(ms * 1_000_000); vide()
    }
}

/** Joue [contenu] pendant [ms], à [fps] images par seconde. */
internal fun Paparazzi.joue(garde: Garde, ms: Int, fps: Int = 30, contenu: @Composable () -> Unit) {
    val horloge = HorlogeComptee().also { garde.horloge = it }
    val portee = CoroutineScope(horloge + horloge.battement + Job())
    val moteur = Recomposer(portee.coroutineContext)
    portee.launch { moteur.runRecomposeAndApplyChanges() }
    val scene = FrameLayout(context)
    var image = 0
    // Entre deux images : le temps avance, puis la scène se redessine.
    garde.apres = { image++; horloge.avance(1_000L + image * 1_000L / fps); scene.invalidate() }
    scene.addView(ComposeView(context).apply { setParentCompositionContext(moteur); setContent(contenu) }, FrameLayout.LayoutParams(-1, -1))
    try { gif(scene, "mouvement", start = 0, end = ms.toLong(), fps = fps) } finally { garde.apres = null; moteur.cancel(); portee.cancel() }
}

internal fun ecart(a: Int, b: Int): Int = max(abs((a shr 16 and 255) - (b shr 16 and 255)), max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))))
internal fun BufferedImage.clarte(x: Int, y: Int): Int = getRGB(x, y).let { ((it shr 16 and 255) * 2 + (it shr 8 and 255) * 5 + (it and 255)) / 8 }
internal fun pareilles(a: BufferedImage, b: BufferedImage, seuil: Int = 0): Boolean {
    for (y in 0 until a.height) for (x in 0 until a.width) if (ecart(a.getRGB(x, y), b.getRGB(x, y)) > seuil) return false
    return true
}
