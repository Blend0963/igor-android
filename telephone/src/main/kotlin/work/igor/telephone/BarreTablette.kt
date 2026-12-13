package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** L'information du jour de la barre de la tablette : l'heure et la date, en français. */
object JourTablette {
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
    private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    fun heure(t: LocalDateTime): String = t.format(HEURE)
    fun date(t: LocalDateTime): String = t.format(DATE)
}

/**
 * La barre du bas de la tablette (mur complet, L6), comme celle du mur : à gauche l'information du jour (l'heure, la
 * date) ; à droite « Demander à Igor » (l'œil, si la tablette parle) et ⏻ « Éteindre l'écran », un vrai bouton de 56 dp
 * (le voile noir ; un toucher le lève). Elle remplace le petit rond posé par-dessus les tuiles : rien n'est plus caché
 * sous lui, et les tableaux de l'utilisateur ne bougent pas (ils perdent seulement la hauteur de la barre). Les
 * boutons passent à la ligne si la largeur manque, jamais coupés au bord.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BarreTablette(onEteindre: () -> Unit, demander: (() -> Unit)? = null, maintenant: LocalDateTime? = null) {
    var t by remember { mutableStateOf(maintenant ?: LocalDateTime.now()) }
    LaunchedEffect(maintenant) {
        while (maintenant == null) { delay(60_000L - System.currentTimeMillis() % 60_000L); t = LocalDateTime.now() }
    }
    val texte = TextStyle(fontFamily = Barlow, color = IgorColors.texte)
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // L'information du jour.
        Row(Modifier.heightIn(min = 56.dp).weight(1f, fill = true), verticalAlignment = Alignment.CenterVertically) {
            Text(JourTablette.heure(t), style = texte.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
            Spacer(Modifier.width(12.dp))
            Text(JourTablette.date(t), style = texte.copy(color = IgorColors.pale, fontSize = 16.sp))
        }
        if (demander != null) Pastille("Demander à Igor", demander, "Demander à Igor") { Eye(30.dp) }
        Pastille("Éteindre l'écran", onEteindre, "Éteindre l'écran") { SigneMarche(IgorColors.texte) }
    }
}

/** Une pastille de la barre : 56 dp de haut, un dessin et un mot, couleurs des cartes. */
@Composable
private fun Pastille(mot: String, onClick: () -> Unit, description: String, dessin: @Composable () -> Unit) {
    Row(
        Modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(IgorColors.carte)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(start = 14.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dessin()
        Spacer(Modifier.width(10.dp))
        Text(mot, style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 17.sp, fontWeight = FontWeight.Medium))
    }
}

/** Le signe « marche/arrêt » : un cercle ouvert en haut et un trait. */
@Composable
private fun SigneMarche(couleur: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = 2.4.dp.toPx()
        drawArc(couleur, startAngle = -60f, sweepAngle = 300f, useCenter = false, style = Stroke(w, cap = StrokeCap.Round))
        drawLine(couleur, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.45f), w, StrokeCap.Round)
    }
}
