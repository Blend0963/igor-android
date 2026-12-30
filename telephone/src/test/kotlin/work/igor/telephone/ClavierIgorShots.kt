package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import work.igor.theme.SocleIgor
import work.igor.theme.clavier.placeDuClavier
import work.igor.theme.clavier.auDessusDuClavier

/**
 * Un champ ordinaire prend la main. À l'autoradio, le clavier d'Igor s'ouvre sous lui et y écrit, sans demander à Android ;
 * au téléphone et à la tablette, la demande va à Android et rien d'Igor ne se dessine.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ClavierIgorShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    /** Les demandes de clavier qui sortent du socle vers Android, et la place prise en bas. */
    private fun versAndroid(autoradio: Boolean): Pair<Int, Int> {
        var demandes = 0; var bas = 0
        paparazzi.gif(androidx.compose.ui.platform.ComposeView(paparazzi.context).apply {
            setContent {
                InterceptPlatformTextInput(remember { PlatformTextInputInterceptor { _, _ -> demandes++; kotlinx.coroutines.awaitCancellation() } }) {
                    SocleIgor(clavierIgor = autoradio) {
                        val foyer = remember { FocusRequester() }
                        LaunchedEffect(Unit) { foyer.requestFocus() }
                        bas = placeDuClavier().getBottom(LocalDensity.current)
                        Box(Modifier.fillMaxSize().auDessusDuClavier(), Alignment.TopCenter) { BasicTextField("", {}, Modifier.fillMaxWidth().height(56.dp).focusRequester(foyer)) }
                    }
                }
            }
        }, end = 600, fps = 20)
        return demandes to bas
    }
    @Test fun auTelephoneLeChampDemandeLeClavierDAndroid() = assertEquals(1 to 0, versAndroid(autoradio = false))
    @Test fun aLAutoradioRienNeSortVersAndroid() { val (n, bas) = versAndroid(autoradio = true); assertEquals(0, n); assertTrue(bas > 0) }

    @Test fun unChampOuvreLeClavierDIgor() {
        var texte = ""
        val vues = mutableSetOf<String>()
        paparazzi.gif(androidx.compose.ui.platform.ComposeView(paparazzi.context).apply {
            setContent {
                SocleIgor(clavierIgor = true) {
                    var t by remember { mutableStateOf("") }
                    val foyer = remember { FocusRequester() }
                    val racine = LocalView.current
                    LaunchedEffect(Unit) {
                        foyer.requestFocus()
                        suspend fun touche(nom: String) {
                            repeat(40) {
                                kotlinx.coroutines.delay(20)
                                val n = (racine as RootForTest).semanticsOwner.getAllSemanticsNodes(true).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.label == nom } ?: return@repeat
                                vues += nom; n.config[SemanticsActions.OnClick].action?.invoke(); return
                            }
                        }
                        for (k in listOf("i", "g", "o", "r", "e", "Effacer", "Espace", "Accents", "é")) touche(k)
                    }
                    Box(Modifier.fillMaxSize().background(Color(0xFF272727)).auDessusDuClavier().padding(16.dp), Alignment.BottomCenter) {
                        BasicTextField(t, { t = it; texte = it }, Modifier.fillMaxWidth().height(56.dp).background(Color(0xFF1C1C1C)).padding(12.dp).focusRequester(foyer), textStyle = TextStyle(Color.White, 20.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, capitalization = KeyboardCapitalization.Sentences))
                    }
                }
            }
        }, end = 2_500, fps = 20)
        assertTrue("touches vues : $vues", vues.containsAll(listOf("Effacer", "é")))
        assertEquals("Igor é", texte)
    }

    /** Un doigt qui glisse un peu (une route cabossée) tape quand même sa lettre. */
    @Test fun unDoigtQuiGlisseTapeSaLettre() {
        var texte = ""
        paparazzi.gif(androidx.compose.ui.platform.ComposeView(paparazzi.context).apply {
            val vue = this
            setContent {
                SocleIgor(clavierIgor = true) {
                    var t by remember { mutableStateOf("") }
                    val foyer = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        foyer.requestFocus()
                        var h = 1_000L
                        fun doigt(action: Int, dx: Float) { h += 16; val m = android.view.MotionEvent.obtain(1_000L, h, action, vue.width * .149f + dx, vue.height * .77f + dx, 0); vue.dispatchTouchEvent(m); m.recycle() }
                        kotlinx.coroutines.delay(600)
                        doigt(android.view.MotionEvent.ACTION_DOWN, 0f); kotlinx.coroutines.delay(40)
                        doigt(android.view.MotionEvent.ACTION_MOVE, 3f); kotlinx.coroutines.delay(40)
                        doigt(android.view.MotionEvent.ACTION_MOVE, 5f); kotlinx.coroutines.delay(40)
                        doigt(android.view.MotionEvent.ACTION_UP, 5f)
                    }
                    Box(Modifier.fillMaxSize().auDessusDuClavier(), Alignment.TopCenter) {
                        BasicTextField(t, { t = it; texte = it }, Modifier.fillMaxWidth().height(56.dp).focusRequester(foyer))
                    }
                }
            }
        }, end = 1_200, fps = 20)
        assertEquals("z", texte)
    }
}
