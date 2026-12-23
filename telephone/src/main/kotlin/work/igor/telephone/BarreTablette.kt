package work.igor.telephone

import work.igor.theme.verre
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** L'information du jour de la tablette : l'heure (en bas à gauche) et la date, en français. */
object JourTablette {
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
    private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    fun heure(t: LocalDateTime): String = t.format(HEURE)
    fun date(t: LocalDateTime): String = t.format(DATE)
}

/**
 * La barre du bas de la tablette : l'heure à gauche, « Demander à Igor… » (l'œil plein, la phrase, le micro) si la
 * tablette parle, et « Éteindre l'écran » (⏻) au bout droit. [maintenant] : l'heure des captures ; sinon, celle de
 * l'appareil, relue à chaque minute.
 */
@Composable
fun BarreTablette(onEteindre: () -> Unit, demander: (() -> Unit)? = null, maintenant: LocalDateTime? = null) {
    val texte = TextStyle(fontFamily = Barlow, color = IgorColors.texte)
    var lue by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(maintenant) { while (maintenant == null) { lue = LocalDateTime.now(); delay(60_000L - System.currentTimeMillis() % 60_000L) } }
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(JourTablette.heure(maintenant ?: lue), maxLines = 1, modifier = Modifier.padding(end = 14.dp),
            style = TextStyle(fontFamily = work.igor.theme.Lettres.rubik, color = IgorColors.texte, fontSize = 34.sp, lineHeight = 40.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Light, letterSpacing = (-0.6).sp))
        if (demander != null) Row(
            Modifier.weight(1f).height(58.dp).verre(29.dp)
                .clickable(role = Role.Button, onClickLabel = "Demander à Igor", onClick = demander)
                .semantics { contentDescription = "Demander à Igor" }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EyePlein(42.dp)
            Spacer(Modifier.width(12.dp))
            Text("Demander à Igor…", style = texte.copy(color = IgorColors.pale, fontSize = 16.sp), modifier = Modifier.weight(1f), maxLines = 1)
            MdiIcon("microphone", IgorColors.pale, 22.dp, Modifier.padding(end = 12.dp))
        } else Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(58.dp).verre(29.dp)
                .clickable(role = Role.Button, onClickLabel = "Éteindre l'écran", onClick = onEteindre)
                .semantics { contentDescription = "Éteindre l'écran" },
            contentAlignment = Alignment.Center,
        ) { SigneMarche(IgorColors.pale) }
    }
}

/** Le signe « marche/arrêt » : un cercle ouvert en haut et un trait. */
@Composable
private fun SigneMarche(couleur: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = 1.9.dp.toPx()
        drawArc(couleur, startAngle = -60f, sweepAngle = 300f, useCenter = false, style = Stroke(w, cap = StrokeCap.Round))
        drawLine(couleur, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.45f), w, StrokeCap.Round)
    }
}
