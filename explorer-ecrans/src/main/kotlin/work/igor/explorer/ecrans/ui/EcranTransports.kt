package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.guidage.EnRouteTransports
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.panneaux.PastilleLigne

/*
 * En route en transports (croquis 122, écran 5) : en haut, la consigne (« Descendez à Gare de l'Est », « dans 2 arrêts
 * · 4 min »), la pastille de la ligne, l'avancée dans l'étape et ce qui vient ensuite ; en bas, l'heure d'arrivée, ce
 * qui reste et les correspondances, la voix et Arrêter. Pas de bandeau voiture, ni vitesse, ni limitation.
 */

/** L'écran du guidage en transports ; [vu] null tant que la première position n'est pas arrivée. */
@Composable
fun EcranTransports(etat: ExplorerEtat, vu: EnRouteTransports?, large: Boolean, haut: Modifier, bas: Modifier, boutons: @Composable (Modifier) -> Unit) {
    val o = etat.carte.obstacles
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        Column(haut.widthIn(max = if (large) 420.dp else 520.dp)) {
            BandeauTransports(vu, Modifier.masqueLaCarte(o, "bandeau"))
        }
        boutons(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).masqueLaCarte(o, "boutons"))
        Row(bas.widthIn(max = if (large) 560.dp else maxWidth).fillMaxWidth().masqueLaCarte(o, "bas")
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Couleurs.carte)
            .clickable(role = Role.Button, onClickLabel = "Voir tout le trajet") { etat.panneaux.ouvre(Panneau.GUIDAGE) }
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Texte(vu?.arrivee?.ifBlank { null } ?: "–", Couleurs.texte, 28.sp, poids = FontWeight.Light, lignes = 1)
                    Texte("  arrivée", Couleurs.pale, 13.sp, Modifier.padding(bottom = 5.dp))
                }
                Texte(vu?.let { restant(it) } ?: "", Couleurs.pale, 13.sp, lignes = 1)
            }
            BoutonsDuGuidage(etat, 48.dp)
        }
    }
}

/** « 31 min · 2 correspondances restantes ». */
internal fun restant(v: EnRouteTransports): String {
    val c = when (v.correspondancesRestantes) { 0 -> "plus de correspondance"; 1 -> "1 correspondance restante"; else -> "${v.correspondancesRestantes} correspondances restantes" }
    return if (v.arrive) "arrivé" else "${Formats.duree(v.restantS)} · $c"
}

/** La consigne en grand, la pastille de la ligne (ou la marche), l'avancée dans l'étape, « Ensuite : … ». */
@Composable
fun BandeauTransports(v: EnRouteTransports?, modifier: Modifier = Modifier) {
    val k = v?.couleur?.let(::hex) ?: Couleurs.accent
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Couleurs.carte.copy(alpha = 0xF5 / 255f)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val p = v?.pastille
            when {
                p != null -> PastilleLigne(p)
                v?.arrive == true -> Picto("flag-checkered", Couleurs.accent, 26.dp)
                else -> Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Couleurs.teinte(Couleurs.accent, 0.22f)), contentAlignment = Alignment.Center) {
                    Picto("walk", Couleurs.accent, 20.dp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Texte(v?.consigne ?: "En attente de votre position…", Couleurs.texte, 20.sp, poids = FontWeight.Medium, lignes = 2)
                if (!v?.detail.isNullOrBlank()) Texte(v!!.detail, Couleurs.pale, 13.5.sp, lignes = 2)
            }
        }
        if (v != null && !v.arrive) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(v.progression.toFloat().coerceIn(0f, 1f), 0f..1f) }) {
                Box(Modifier.fillMaxWidth(v.progression.toFloat().coerceIn(0.02f, 1f)).height(4.dp).background(k))
            }
        }
        if (!v?.ensuite.isNullOrBlank()) Texte(v!!.ensuite, Couleurs.sourd, 13.sp, Modifier.padding(top = 8.dp), lignes = 1)
    }
}
