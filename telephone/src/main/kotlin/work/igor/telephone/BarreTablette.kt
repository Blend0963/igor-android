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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** L'information du jour de la tablette : l'heure (en haut à droite du tableau) et la date, en français. */
object JourTablette {
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
    private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    fun heure(t: LocalDateTime): String = t.format(HEURE)
    fun date(t: LocalDateTime): String = t.format(DATE)
}

/**
 * La barre du bas de la tablette (croquis 172, planche B) : « Demander à Igor… » seule, sur toute la largeur (l'œil
 * plein, la phrase, le micro), si la tablette parle. L'heure est en haut à droite du tableau. « Éteindre l'écran » (⏻,
 * le voile noir ; un toucher le lève) n'est pas sur le croquis mais reste : un rond de verre discret au bout droit de
 * la barre, seul à droite quand la tablette ne parle pas.
 */
@Composable
fun BarreTablette(onEteindre: () -> Unit, demander: (() -> Unit)? = null) {
    val texte = TextStyle(fontFamily = Barlow, color = IgorColors.texte)
    Row(
        Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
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
