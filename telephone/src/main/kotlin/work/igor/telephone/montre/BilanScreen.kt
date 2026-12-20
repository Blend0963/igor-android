package work.igor.telephone.montre

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.BilanMontre
import work.igor.commun.montre.ClientSport
import work.igor.commun.montre.Formats
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import java.time.LocalDate

/*
 * Le bilan de l'année (croquis 145 C), ouvert depuis Sport : ce que la montre a mesuré, additionné par le cœur. Les
 * années se choisissent en remontant ; une année sans séance le dit.
 */

/** La page du bilan : charge l'année choisie (l'année en cours d'abord). */
@Composable
internal fun BilanPage(client: ClientSport) {
    var annee by remember { mutableStateOf(LocalDate.now().year) }
    var bilan by remember { mutableStateOf<BilanMontre?>(null) }
    var erreur by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(annee) {
        bilan = null; erreur = null
        try { bilan = client.bilan(annee) ?: run { erreur = "Le site ne connaît pas encore le bilan."; null } }
        catch (e: Exception) { erreur = e.message?.takeIf { it.isNotBlank() } ?: "Le site ne répond pas." }
    }
    BilanVue(annee, bilan, erreur, onAnnee = { annee = it })
}

/** Le bilan d'une année, tel que le site l'a calculé. */
@Composable
fun BilanVue(annee: Int, b: BilanMontre?, erreur: String?, onAnnee: (Int) -> Unit) {
    // Pliant ouvert ou tablette : la colonne reste à la largeur de lecture, centrée.
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
    Column(Modifier.widthIn(max = work.igor.telephone.READING).fillMaxWidth().padding(bottom = 16.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            listOf(annee - 1, annee).plus(if (annee < LocalDate.now().year) listOf(annee + 1) else emptyList()).forEach { a ->
                Puce(a.toString(), a == annee) { onAnnee(a) }
                Box(Modifier.padding(4.dp))
            }
        }
        erreur?.let { Text(it, style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)); return@Column }
        if (b == null) { Sous("    Chargement…"); return@Column }
        if (b.total.seances == 0) {
            work.igor.telephone.coeur.Vide("Aucune séance en ${b.annee}", "Les séances de la montre de cette année arrivent ici.")
            return@Column
        }
        Tuile("${b.annee} en chiffres", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.weight(1f)) { Chiffre(Formats.entier(b.total.km.toInt()), "km", 30.sp); Sous("distance") }
                Column(Modifier.weight(1f)) { Chiffre("+" + Formats.entier(b.total.montee), "m", 30.sp); Sous("montée") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) { Chiffre(b.total.seances.toString(), "séances", 30.sp) }
                Column(Modifier.weight(1f)) { Chiffre(Formats.entier((b.total.dureeS / 3600).toInt()), "h", 30.sp); Sous("en mouvement") }
            }
        }
        Tuile("Par sport", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            val max = b.parSport.maxOfOrNull { it.km }?.takeIf { it > 0 } ?: 1.0
            b.parSport.forEach { l ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(l.sport.nom, style = txt.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                    Text("${l.seances} · ${Formats.entier(l.km.toInt())} km", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
                }
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(IgorColors.carte2)) {
                    Box(Modifier.fillMaxWidth((l.km / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(couleurCategorie(l.sport)))
                }
            }
        }
        Tuile("Records de l'année", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.weight(1f)) { Chiffre(Formats.km(b.plusLongueKm * 1000), "km", 26.sp); Sous("plus longue sortie") }
                Column(Modifier.weight(1f)) { Chiffre("+" + Formats.entier(b.plusGrandeMontee), "m", 26.sp); Sous("plus grande montée") }
            }
        }
        if (b.defis.isNotEmpty()) Tuile("Défis", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            b.defis.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(d.nom, style = txt.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                    Text("${Formats.entier(d.fait.toInt())} / ${Formats.entier(d.kmAn.toInt())} km", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
                }
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(IgorColors.carte2)) {
                    Box(Modifier.fillMaxWidth(d.part.toFloat().coerceAtLeast(0.02f)).fillMaxHeight().background(if (d.part >= 1.0) vertSante else IgorColors.cyan))
                }
            }
        }
    }
    }
}
