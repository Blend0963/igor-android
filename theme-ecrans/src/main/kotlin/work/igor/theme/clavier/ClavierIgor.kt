package work.igor.theme.clavier

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.theme.Teintes
import work.igor.theme.verre

private fun chemin(trace: String): Path = PathParser().parsePathString(trace).toPath()
private val MAJUSCULE by lazy { chemin("M12 4 4.500 12H9v7h6v-7h4.500z") }
private val EFFACER by lazy { chemin("M9 6h11v12H9l-6-6zM12 9.500l5 5M17 9.500l-5 5") }
private val RANGER by lazy { chemin("M4 5h16v9H4zM8 9.500h8M9 18l3 3 3-3") }
private val AMBRE = listOf(Color(0xFFF0BD62), Color(0xFFC98F33))

/** Le clavier d'Igor ; [valider] : le mot de la touche pleine, de la couleur [teinte] ; [rangeable] : avec la touche qui le range. */
@Composable
fun ClavierIgor(clavier: EtatClavier, valider: String, rangeable: Boolean = false, ecart: Dp = 6.dp, teinte: List<Color> = AMBRE, onTouche: (Touche) -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        for (rang in clavier.rangees(rangeable)) {
            Row(Modifier.fillMaxWidth().height(48.dp), Arrangement.spacedBy(ecart)) { for (t in rang) Cle(t, clavier, valider, teinte) { onTouche(t) } }
        }
    }
}

@Composable
private fun RowScope.Cle(t: Touche, clavier: EtatClavier, motValider: String, teinte: List<Color>, onClick: () -> Unit) {
    val (mot, nom, largeur) = when (t) {
        is Touche.Lettre -> Triple(if (clavier.majuscule) t.l.uppercase() else t.l, t.l, 1f)
        Touche.Majuscule -> Triple("", "Majuscule", 1.4f)
        Touche.Effacer -> Triple("", "Effacer", 1.4f)
        Touche.Ranger -> Triple("", "Ranger le clavier", 1.2f)
        Touche.Espace -> Triple("espace", "Espace", 3.6f)
        Touche.Valider -> Triple(motValider, motValider, 2.4f)
        is Touche.Page -> when (t.page) {
            PageClavier.Lettres -> Triple("abc", "Lettres", 1.4f)
            PageClavier.Accents -> Triple("é è à", "Accents", 1.4f)
            PageClavier.Chiffres -> Triple("123", "Chiffres", 1.4f)
            PageClavier.Symboles -> Triple("{ } €", "Symboles", 1.4f)
        }
    }
    val valide = t == Touche.Valider
    val allumee = t == Touche.Majuscule && clavier.majuscule
    val k = if (allumee) Teintes.ambre else if (t == Touche.Espace) Teintes.pale else if (valide) Teintes.encre else Teintes.texte
    Box(
        Modifier.weight(largeur).fillMaxHeight()
            .verre(10.dp, allume = if (allumee) Teintes.ambre else null)
            .then(if (valide) Modifier.drawBehind { drawRect(Brush.linearGradient(teinte, Offset.Zero, Offset(size.width, size.height))) } else Modifier)
            .then(if (t == Touche.Effacer) Modifier.repete(onClick) else Modifier)
            .clickable(onClickLabel = nom, role = Role.Button, onClick = onClick)
            .semantics { if (mot.isEmpty()) contentDescription = nom },
        Alignment.Center,
    ) {
        when (t) {
            Touche.Majuscule -> Trace(MAJUSCULE, k)
            Touche.Effacer -> Trace(EFFACER, k)
            Touche.Ranger -> Trace(RANGER, k)
            else -> Text(
                mot, maxLines = 1, softWrap = false,
                style = TextStyle(color = k, fontFamily = work.igor.theme.Lettres.barlow, fontSize = if (t is Touche.Lettre) 22.sp else 15.sp, fontWeight = if (valide) FontWeight.Medium else FontWeight.Normal),
            )
        }
    }
}

@Composable
private fun Trace(p: Path, k: Color) = Canvas(Modifier.size(24.dp)) {
    scale(size.width / 24f, Offset.Zero) { drawPath(p, k, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/** Le doigt laissé sur « Effacer » : la touche se répète après un temps. */
@Composable
private fun Modifier.repete(f: () -> Unit): Modifier {
    val encore by rememberUpdatedState(f)
    val portee = rememberCoroutineScope()
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val suite = portee.launch { delay(450); while (true) { encore(); delay(60) } }
            try { waitForUpOrCancellation() } finally { suite.cancel() }
        }
    }
}
