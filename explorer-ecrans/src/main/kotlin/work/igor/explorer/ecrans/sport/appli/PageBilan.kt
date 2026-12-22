package work.igor.explorer.ecrans.sport.appli

import work.igor.theme.defileSansCouper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.BilanMontre
import work.igor.commun.montre.Formats
import java.time.LocalDate

/*
 * Le bilan de l'année dans Igor Sport (repris de l'ancien onglet Sport, croquis 145 C) : ce que la montre a mesuré,
 * additionné par le cœur. Les années se choisissent en remontant ; une année sans séance le dit.
 */

/** L'état d'une lecture du bilan : en cours, lu, ou pas lisible. */
internal sealed interface LectureBilan {
    data object EnCours : LectureBilan
    data class Lu(val b: BilanMontre) : LectureBilan
    data object Rien : LectureBilan
}

@Composable
internal fun PageBilan(appli: EtatAppliSport, moteur: MoteurAppliSport) {
    val cetteAnnee = remember { LocalDate.now().year }
    var annee by remember { mutableIntStateOf(cetteAnnee) }
    val lecture by produceState<LectureBilan>(LectureBilan.EnCours, annee) {
        value = LectureBilan.EnCours
        value = moteur.bilan(annee)?.let { LectureBilan.Lu(it) } ?: LectureBilan.Rien
    }
    BilanSport(annee, cetteAnnee, lecture, { annee = it }) { appli.bilanOuvert.value = false }
}

@Composable
internal fun BilanSport(annee: Int, cetteAnnee: Int, lecture: LectureBilan, onAnnee: (Int) -> Unit, onRetour: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().defileSansCouper().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onRetour).padding(end = 12.dp, top = 4.dp, bottom = 4.dp)) {
                    TexteSport("‹", TeintesAppli.texte, 34.sp)
                }
                TexteSport("BILAN ", TeintesAppli.texte, 36.sp)
                TexteSport("$annee", TeintesAppli.orange, 36.sp, Modifier.weight(1f), lignes = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val annees = listOf(annee - 1, annee) + if (annee < cetteAnnee) listOf(annee + 1) else emptyList()
                for (a in annees) PuceSport("$a", a == annee) { onAnnee(a) }
            }
            when (lecture) {
                LectureBilan.EnCours -> TexteCourant("Lecture du bilan…", TeintesAppli.pale, 14.sp, Modifier.padding(top = 16.dp))
                LectureBilan.Rien -> TexteCourant("Le bilan n'a pas pu se lire : le cœur d'Igor ne répond pas, ou ne le connaît pas encore.", TeintesAppli.pale, 14.sp, Modifier.padding(top = 16.dp))
                is LectureBilan.Lu -> Bilan(lecture.b)
            }
        }
    }
}

@Composable
private fun Bilan(b: BilanMontre) {
    if (b.total.seances == 0) {
        Panneau(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Column {
                TexteSport("AUCUNE SÉANCE EN ${b.annee}", TeintesAppli.texte, 18.sp)
                TexteCourant("Les séances de la montre de cette année arrivent ici.", TeintesAppli.pale, 14.sp)
            }
        }
        return
    }
    val ligne = Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min)
    Row(ligne, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TuileChiffre("Distance", "${Formats.entier(b.total.km.toInt())} km", Modifier.weight(1f).fillMaxHeight(), TeintesAppli.or)
        TuileChiffre("Montée", "+${Formats.entier(b.total.montee)} m", Modifier.weight(1f).fillMaxHeight(), TeintesAppli.menthe)
    }
    Row(ligne, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TuileChiffre("Séances", "${b.total.seances}", Modifier.weight(1f).fillMaxHeight())
        TuileChiffre("En mouvement", "${Formats.entier((b.total.dureeS / 3600).toInt())} h", Modifier.weight(1f).fillMaxHeight())
    }
    if (b.parSport.isNotEmpty()) {
        Section("Par sport")
        val max = b.parSport.maxOfOrNull { it.km }?.takeIf { it > 0 } ?: 1.0
        for (l in b.parSport) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TexteSport(l.sport.nom.uppercase(), TeintesAppli.texte, 15.sp, Modifier.weight(1f), lignes = 1)
                TexteCourant("${l.seances} · ${Formats.entier(l.km.toInt())} km", TeintesAppli.pale, 14.sp, lignes = 1)
            }
            BarreSport((l.km / max).toFloat().coerceIn(0.02f, 1f), Modifier.padding(top = 4.dp))
        }
    }
    Section("Records de l'année")
    Row(ligne, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TuileChiffre("Plus longue sortie", "${Formats.km(b.plusLongueKm * 1000)} km", Modifier.weight(1f).fillMaxHeight())
        TuileChiffre("Plus grande montée", "+${Formats.entier(b.plusGrandeMontee)} m", Modifier.weight(1f).fillMaxHeight())
    }
    if (b.defis.isNotEmpty()) {
        Section("Défis")
        for (d in b.defis) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TexteSport(d.nom.uppercase(), TeintesAppli.texte, 15.sp, Modifier.weight(1f), lignes = 1)
                TexteCourant("${Formats.entier(d.fait.toInt())} / ${Formats.entier(d.kmAn.toInt())} km", if (d.part >= 1.0) TeintesAppli.menthe else TeintesAppli.pale, 14.sp, lignes = 1)
            }
            BarreSport(d.part.toFloat().coerceAtLeast(0.02f), Modifier.padding(top = 4.dp))
        }
    }
}
