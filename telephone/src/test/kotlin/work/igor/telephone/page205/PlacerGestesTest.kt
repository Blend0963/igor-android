package work.igor.telephone.page205

import android.view.MotionEvent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.maquette.Placable
import work.igor.commun.maquette.Placer
import work.igor.telephone.Pliant
import work.igor.telephone.maquette.LocalPlacables
import work.igor.theme.LocalFondPose
import work.igor.theme.SocleIgor
import java.awt.image.BufferedImage

/** Les gestes de « Placer » (croquis 208), avec de vrais touchers, sur la maison inventée, téléphone plié. */
class PlacerGestesTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = Rien())
    private val plan = MaquetteEssai.prete.geometrie.plan
    private var fini = false
    private var liste = PlacerEssai.liste

    /** Un doigt posé en [de], glissé jusqu'en [a], puis levé ; des parts de l'écran, lues sur la capture. */
    private fun joue(e: EtatPlacer, vararg gestes: Pair<Pair<Float, Float>, Pair<Float, Float>>): EtatPlacer {
        val vue = ComposeView(paparazzi.context)
        vue.setContent {
            SocleIgor { CompositionLocalProvider(LocalFondPose provides true, LocalPlacables provides liste) {
                MaquetteEssai.Avec { BoxWithConstraints { AuxMesures(maxWidth, maxHeight) { EcranPlacer(e, MaisonEssai.env) { fini = true } } } }
            } }
            LaunchedEffect(Unit) {
                var t = 1000L
                fun touche(action: Int, x: Float, y: Float) { t += 16; val m = MotionEvent.obtain(1000L, t, action, x * vue.width, y * vue.height, 0); vue.dispatchTouchEvent(m); m.recycle() }
                for ((de, a) in gestes) {
                    delay(100); touche(MotionEvent.ACTION_DOWN, de.first, de.second)
                    if (de != a) for (i in 1..8) { delay(20); touche(MotionEvent.ACTION_MOVE, de.first + (a.first - de.first) * i / 8, de.second + (a.second - de.second) * i / 8) }
                    delay(20); touche(MotionEvent.ACTION_UP, a.first, a.second)
                }
            }
        }
        paparazzi.gif(vue, "geste", start = 0, end = 200L + gestes.size * 400, fps = 20)
        return e
    }
    private fun etat() = EtatPlacer(MaquetteEssai.prete, "r")
    private val bac = .145f to .776f; private val sejour = .424f to .285f; private val table = .715f to .31f

    @Test fun `du bac au plan, la lampe est posee au plafond`() {
        val e = joue(etat(), bac to (.62f to .62f)); val p = e.plan.places["light.veilleuse"]!!
        assertEquals(Placer.AU_PLAFOND, p.z); assertEquals("light.veilleuse", e.choisi); assertNull(e.tenu)
        assertTrue("$p", p.x in 550f..750f && p.y in 700f..1150f); assertTrue(e.change)
    }
    @Test fun `le bac qu'on fait defiler ne pose rien`() {
        liste = liste + (1..9).map { Placable("switch.prise_$it", "Une prise $it") }
        val e = joue(etat(), (.6f to .776f) to (.1f to .776f)); assertEquals(plan.places, e.plan.places); assertNull(e.choisi) }
    @Test fun `une pastille suit le doigt, un peu au-dessus de lui`() {
        val e = joue(etat(), sejour to (sejour.first to .45f)); val a = plan.places["light.light_1"]!!; val p = e.plan.places["light.light_1"]!!
        assertTrue("$p", p.y > a.y + 100 && kotlin.math.abs(p.x - a.x) < 40); assertEquals(a.z, p.z)
        assertEquals("les autres n'ont pas bougé", plan.places - "light.light_1", e.plan.places - "light.light_1")
    }
    @Test fun `touchee sans bouger, elle est choisie et reste la`() { val e = joue(etat(), sejour to sejour); assertEquals("light.light_1", e.choisi); assertEquals(plan, e.plan); assertFalse(e.change) }
    @Test fun `lachee loin du plan, elle retourne au bac`() { val e = joue(etat(), sejour to (.42f to .97f)); assertFalse("light.light_1" in e.plan.places); assertNull(e.choisi); assertFalse(e.dehors) }
    @Test fun `un meuble glisse, l'original ne bouge pas`() {
        val e = joue(etat().apply { outil(true) }, table to (.6f to .33f)); assertEquals("Table à manger", e.plan.groupes[e.meuble!!].nom)
        assertTrue(Placer.tour(e.plan, 2).x0 < Placer.tour(plan, 2).x0 - 30); assertEquals("la maquette de la maison garde sa place", plan, MaquetteEssai.prete.geometrie.plan)
    }
    @Test fun `en mode meubles, les lampes ne se prennent pas`() { val e = joue(etat().apply { outil(true) }, sejour to (.42f to .97f)); assertEquals(plan.places, e.plan.places) }
    @Test fun `Annuler ferme, meme apres un changement`() {
        joue(etat().apply { retire("light.light_1") }, (.63f to .056f) to (.63f to .056f)); assertTrue(fini)
    }
    @Test fun `Termine sans changement ferme`() { joue(etat(), (.86f to .056f) to (.86f to .056f)); assertTrue(fini) }
}
