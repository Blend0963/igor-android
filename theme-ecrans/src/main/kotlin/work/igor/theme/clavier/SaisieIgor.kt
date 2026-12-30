package work.igor.theme.clavier

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.awaitCancellation
import work.igor.theme.Teintes

/** À quel clavier s'écrit cet appareil : celui d'Igor à l'autoradio seulement, celui d'Android au téléphone et à la tablette. */
object Saisie { var clavierIgor by mutableStateOf(false) }

/** Ce qu'un champ demande au clavier, lu dans ce qu'il annonce à Android. */
internal data class DemandeSaisie(val nombre: Boolean, val action: Int, val ligne: Boolean) {
    /** La touche ambre. */
    val mot: String get() = if (ligne) "À la ligne" else when (action) {
        EditorInfo.IME_ACTION_SEARCH -> "Chercher"
        EditorInfo.IME_ACTION_SEND -> "Envoyer"
        EditorInfo.IME_ACTION_NEXT -> "Suivant"
        else -> "Valider"
    }

    companion object {
        fun de(inputType: Int, imeOptions: Int): DemandeSaisie {
            val classe = inputType and android.text.InputType.TYPE_MASK_CLASS
            return DemandeSaisie(
                classe == android.text.InputType.TYPE_CLASS_NUMBER || classe == android.text.InputType.TYPE_CLASS_PHONE,
                imeOptions and EditorInfo.IME_MASK_ACTION, imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0,
            )
        }
    }
}

/** Le clavier d'Igor ouvert sous un champ : un seul par fenêtre. */
internal class SaisieEnCours : SoftwareKeyboardController {
    val clavier = EtatClavier()
    var demande by mutableStateOf<DemandeSaisie?>(null)
        private set
    private var rangee by mutableStateOf(false)
    private var champ: InputConnection? = null
    private var inputType = 0
    /** La hauteur du clavier posé, en pixels. */
    var hauteur by mutableIntStateOf(0)

    val ouverte: Boolean get() = demande != null && !rangee

    fun ouvre(c: InputConnection, info: EditorInfo) {
        champ = c
        inputType = info.inputType
        val d = DemandeSaisie.de(info.inputType, info.imeOptions)
        clavier.ouvre(d.nombre, cible.debutDePhrase())
        demande = d
        rangee = false
    }

    /** [c] n'est plus le champ en main ; un autre, ouvert entre-temps, reste. */
    fun ferme(c: InputConnection) { if (champ === c) { champ = null; demande = null } }

    override fun show() { rangee = false }
    override fun hide() { rangee = true }

    val cible = object : CibleSaisie {
        override fun tape(texte: String) { champ?.commitText(texte, 1) }
        override fun efface() {
            val c = champ ?: return
            if (c.getSelectedText(0).isNullOrEmpty()) c.deleteSurroundingTextInCodePoints(1, 0) else c.commitText("", 1)
        }
        override fun valide() { val d = demande ?: return; if (d.ligne) champ?.commitText("\n", 1) else champ?.performEditorAction(d.action) }
        override fun range() = hide()
        override fun debutDePhrase() = inputType and MAJUSCULES != 0 && (champ?.getCursorCapsMode(inputType) ?: 0) != 0
    }

    private companion object {
        const val MAJUSCULES = android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
    }
}

private val LocalSaisie = staticCompositionLocalOf<SaisieEnCours?> { null }

private class PlaceClavier(private val s: SaisieEnCours) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
    override fun getTop(density: Density) = 0
    override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0
    override fun getBottom(density: Density) = if (s.ouverte) s.hauteur else 0
}

/** La place que prend le clavier en bas de la fenêtre, celui d'Igor ou celui d'Android : à employer partout au lieu de `WindowInsets.ime`. */
@Composable
fun placeDuClavier(): WindowInsets {
    val s = LocalSaisie.current ?: return WindowInsets.ime
    val ime = WindowInsets.ime
    return remember(s, ime) { PlaceClavier(s).union(ime) }
}

/** Le contenu se tient au-dessus du clavier : au lieu d'`imePadding()`. */
@Composable
fun Modifier.auDessusDuClavier(): Modifier = windowInsetsPadding(placeDuClavier())

/**
 * L'autoradio seulement ([Saisie]) : tout champ de saisie de [contenu] s'écrit au clavier d'Igor, jamais à celui d'Android. La
 * demande du champ est interceptée avant le système. Posé une fois autour de chaque fenêtre par [work.igor.theme.SocleIgor].
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SaisieIgor(contenu: @Composable () -> Unit) {
    val s = remember { SaisieEnCours() }
    val prise = remember(s) {
        PlatformTextInputInterceptor { demande, _ ->
            val info = EditorInfo()
            val c = demande.createInputConnection(info)
            s.ouvre(c, info)
            try { awaitCancellation() } finally { s.ferme(c); c.closeConnection() }
        }
    }
    CompositionLocalProvider(LocalSaisie provides s, LocalSoftwareKeyboardController provides s) {
        Box {
            InterceptPlatformTextInput(prise, contenu)
            AnimatedVisibility(
                s.ouverte, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(180)) { it }, exit = slideOutVertically(tween(140)) { it },
            ) { ClavierOuvert(s) }
        }
        if (s.ouverte) BackHandler { s.hide() }
    }
}

@Composable
internal fun ClavierOuvert(s: SaisieEnCours) {
    // Gardé pendant qu'il descend : le mot de la touche ambre ne change pas en route.
    var mot by remember { mutableStateOf("Valider") }
    s.demande?.let { mot = it.mot }
    BoxWithConstraints(
        Modifier.fillMaxWidth().onSizeChanged { s.hauteur = it.height }
            .background(Teintes.fondBas, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            // Un doigt entre deux touches ne touche rien de ce qui est derrière. Rien n'est consommé : un doigt qui glisse un peu
            // en roulant (route cabossée) tape quand même sa lettre.
            .pointerInput(Unit) {}
            .navigationBarsPadding(),
        Alignment.Center,
    ) {
        val serre = maxWidth < 480.dp
        Box(Modifier.padding(horizontal = if (serre) 5.dp else 12.dp, vertical = 9.dp)) {
            ClavierIgor(s.clavier, mot, rangeable = true, ecart = if (serre) 4.dp else 6.dp) { s.clavier.frappe(it, s.cible) }
        }
    }
}
