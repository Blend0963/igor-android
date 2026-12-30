package work.igor.telephone.page205.homelab

import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot as Capture
import app.cash.paparazzi.SnapshotHandler
import java.awt.image.BufferedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import org.junit.Rule
import org.junit.Test
import work.igor.commun.homelab.ElementLab
import work.igor.commun.homelab.EtatLab
import work.igor.commun.homelab.TypeLab
import work.igor.commun.homelab.VueBlocs
import work.igor.commun.homelab.VueLab
import work.igor.commun.maquette.Geometrie
import work.igor.commun.maquette.ImageMaquette
import work.igor.telephone.Pliant
import work.igor.telephone.maquette.LocalOuvreToile
import work.igor.telephone.maquette.MaquettePrete
import work.igor.telephone.maquette.ToileMaquette
import work.igor.theme.SocleIgor

/**
 * Le vrai chemin du téléphone, que les captures ne prennent pas : la vraie [work.igor.telephone.maquette.MaquetteVue], sa vraie
 * TextureView et son écouteur, plusieurs images à la suite. Il manque ici Android et sa carte graphique : l'essai annonce la surface
 * une seule fois par TextureView, comme Android, et retient ce qui serait dessiné au lieu de le dessiner.
 */
class BlocsVivantsTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = object : SnapshotHandler {
        override fun newFrameHandler(snapshot: Capture, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) { horloge.image() }; override fun close() {} }
        override fun close() {}
    })

    /**
     * L'horloge de l'essai : une image de Compose par image dessinée. Celle de l'application est unique dans la JVM, et un essai
     * passé avant peut l'avoir laissée arrêtée.
     */
    private class Horloge : CoroutineDispatcher() {
        private val file = ConcurrentLinkedQueue<Runnable>(); private val images = BroadcastFrameClock()
        private val contexte = this + images + Job()
        val compose = Recomposer(contexte)
        init { CoroutineScope(contexte).launch { compose.runRecomposeAndApplyChanges() } }
        override fun dispatch(context: CoroutineContext, block: Runnable) { file += block }
        private fun vide() { Snapshot.sendApplyNotifications(); while (true) (file.poll() ?: return).run() }
        fun image() { vide(); images.sendFrame(System.nanoTime()); vide() }
    }
    private val horloge = Horloge()
    private fun vueCompose(contenu: @Composable () -> Unit) = ComposeView(paparazzi.context).apply { setParentCompositionContext(horloge.compose); setContent(contenu) }

    private class Toile(val prete: MaquettePrete) : ToileMaquette { var images = 0; var fermee = false; override fun dessine(im: ImageMaquette, l: Int, h: Int, vif: FloatArray, vif2: FloatArray) { images++ }; override fun ferme() { fermee = true } }
    private val toiles = mutableListOf<Toile>()
    private val annoncees = mutableSetOf<TextureView>()
    // Sans Android, une SurfaceTexture ne se construit pas : une coquille vide suffit, rien n'y est dessiné.
    private fun surface() = Class.forName("sun.misc.Unsafe").let { u -> val f = u.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null); u.getMethod("allocateInstance", Class::class.java).invoke(f, SurfaceTexture::class.java) as SurfaceTexture }

    private fun vues(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { vues(v.getChildAt(it)) } else emptyList()
    private fun noeuds(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::noeuds)
    /** Les blocs que le doigt peut toucher : posés à l'écran, à leur place. */
    private fun touchables(racine: View): Set<String> = vues(racine).filterIsInstance<RootForTest>().flatMap { noeuds(it.semanticsOwner.unmergedRootSemanticsNode) }
        .filter { it.layoutInfo.isPlaced && it.size.height > 0 }.mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }.toSet()

    /** Montre [etapes] l'une après l'autre ; rend, pour chacune, les noms touchables et la maquette dessinée. */
    private fun deroule(etapes: List<Pair<VueBlocs, String?>>): List<Pair<Set<String>, MaquettePrete?>> {
        var etape by mutableStateOf(0); val vus = mutableListOf<Pair<Set<String>, MaquettePrete?>>()
        lateinit var racine: ComposeView
        @Composable fun Scene() {
            val (v, choix) = etapes[etape]
            CompositionLocalProvider(LocalOuvreToile provides { _, m -> Toile(m).also { toiles += it } }) { BlocsVue(v, choix, true) {} }
            LaunchedEffect(Unit) {
                for (i in etapes.indices) {
                    etape = i; val attendus = etapes[i].first.blocs.map { it.nom }.toSet(); var n = 0
                    do {
                        withFrameNanos {}; Thread.sleep(25)
                        vues(racine).filterIsInstance<TextureView>().filter { annoncees.add(it) }.forEach { it.surfaceTextureListener!!.onSurfaceTextureAvailable(surface(), 1000, 1000) }
                    } while (++n < 12 || (touchables(racine) != attendus && n < 60))
                    vus += touchables(racine) to toiles.lastOrNull { !it.fermee && it.images > 0 }?.prete
                }
            }
        }
        racine = vueCompose { Scene() }
        paparazzi.gif(racine, end = 9000, fps = 30)
        assertEquals("l'essai va au bout", etapes.size, vus.size)
        return vus
    }

    @Test fun `la toile suit la vue, la taille du socle et une machine de plus`() {
        val h = LabEssai.h
        val neuve = h.copy(elements = h.elements + (1..3).map { ElementLab("h_neuve$it", "vm-neuve-$it", TypeLab.VM, EtatLab.MARCHE, hote = "h_un") })
        val etapes = listOf(VueBlocs.de(h, VueLab.ECHANGES)!!, VueBlocs.de(h, VueLab.EQUIPEMENTS)!!, VueBlocs.de(h, VueLab.SERVEUR)!!, VueBlocs.de(neuve, VueLab.SERVEUR)!!)
        val vus = deroule(etapes.map { it to null })
        etapes.forEachIndexed { i, v -> assertEquals("étape $i", v.blocs.map { it.nom }.toSet(), vus[i].first) }
        for (i in 1..3) assertNotSame("étape $i : la nouvelle maquette est celle qu'on dessine", vus[i - 1].second, vus[i].second)
    }
    @Test fun `choisir un bloc garde la meme toile`() {
        val v = VueBlocs.de(LabEssai.h, VueLab.ECHANGES)!!; val vus = deroule(listOf(v to null, v to "z:30", v to null))
        assertEquals(1, vus.map { it.second }.toSet().size); assertEquals(1, toiles.size)
    }

    /** Joue [contenu] une vingtaine d'images par étape ; [etape] change ce qu'il montre, [vu] regarde le résultat. */
    private fun joue(etapes: Int, contenu: @Composable (Int) -> Unit, vu: (Int, View) -> Unit) {
        var etape by mutableStateOf(0); var faites = 0; lateinit var racine: ComposeView
        racine = vueCompose {
            contenu(etape)
            LaunchedEffect(Unit) { for (i in 0 until etapes) { etape = i; repeat(10) { withFrameNanos {}; Thread.sleep(10) }; vu(i, racine); faites++ } }
        }
        paparazzi.gif(racine, end = 3000L * etapes, fps = 30)
        assertEquals(etapes, faites)
    }
    private fun saisit(racine: View) = vues(racine).filterIsInstance<RootForTest>().flatMap { noeuds(it.semanticsOwner.unmergedRootSemanticsNode) }.any { it.config.getOrNull(SemanticsProperties.Focused) == true && it.config.getOrNull(SemanticsProperties.EditableText) != null }

    /** La page est d'abord là sans recherche, puis la loupe est touchée ; à la fin, elle est regardée de nouveau. */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun loupe(visible: Boolean): List<Boolean> {
        val e = LabEssai.etat(); val focus = mutableListOf<Boolean>(); val clavier = mutableListOf<Boolean>()
        joue(4, { i ->
            androidx.compose.ui.platform.InterceptPlatformTextInput(remember { androidx.compose.ui.platform.PlatformTextInputInterceptor { _, _ -> clavierOuvert = true; try { kotlinx.coroutines.awaitCancellation() } finally { clavierOuvert = false } } }) { SocleIgor { Column { Tete(e, visible || i == 3) } } }
            LaunchedEffect(i) { if (i == 1) e.cherche() }
        }) { _, r -> focus += saisit(r); clavier += clavierOuvert }
        assertEquals("le clavier d'Android suit le champ", focus, clavier)
        return focus
    }
    @Test fun `la loupe ouvre le clavier d'Android`() = assertEquals(listOf(false, true, true, true), loupe(true))
    @Test fun `une page voisine n'ouvre aucun clavier, meme une fois regardee`() = assertEquals(List(4) { false }, loupe(false))
    private var clavierOuvert = false

    @Test fun `une fiche fermee pendant le calcul ne laisse pas son bloc leve`() = runBlocking {
        val v = VueBlocs.de(LabEssai.h, VueLab.ECHANGES)!!; val a = AtelierBlocs(); a.pose(v, null)
        repeat(12) { i ->
            val ouvre = launch(Dispatchers.Default) { a.pose(v, "z:30") }; delay(i.toLong()); ouvre.cancel()
            val p = a.pose(v, null); ouvre.join()
            assertEquals(null, p.choix); assertArrayEquals("bloc reposé, essai $i", Geometrie(v.plan(null), v.volumes(null)).sommets, a.pose(v, null).maquette.geometrie.sommets, 0f)
        }
    }
}
