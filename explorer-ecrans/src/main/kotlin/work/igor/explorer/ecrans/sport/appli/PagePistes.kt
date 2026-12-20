package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.PisteDescendue

/* ----- L'onglet Pistes de la collection (croquis 149 F) : les pistes de ski descendues, dans leur couleur ----- */

/** Les couleurs des pistes du croquis 149 (vert, bleu, rouge, noir) ; sinon celle d'igor-geo. */
private fun teintePiste(p: PisteDescendue): Color = when (p.niveau) {
    "vert" -> Color(0xFF2FBF5B)
    "bleu" -> Color(0xFF2F7BFF)
    "rouge" -> Color(0xFFF0353C)
    "noir" -> Color(0xFF111111)
    else -> runCatching { Color(android.graphics.Color.parseColor(p.couleur)) }.getOrDefault(TeintesAppli.sourd)
}

private fun nomNiveau(p: PisteDescendue) = when (p.niveau) {
    "vert" -> "Verte"; "bleu" -> "Bleue"; "rouge" -> "Rouge"; "noir" -> "Noire"
    else -> when (p.sorte) { "fond" -> "Fond"; "rando" -> "Rando"; else -> "Piste" }
}

private val jourMois = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)

@Composable
internal fun OngletPistes(c: CollectionSommets?) {
    if (c == null) { TexteCourant("La collection se lit au cœur d'Igor…"); return }
    val l = c.pistes
    Panneau(Modifier.fillMaxWidth()) {
        Column {
            TexteSport("PISTES DESCENDUES", TeintesAppli.pale, 14.sp)
            TexteSport("${l.size}", TeintesAppli.glace, 44.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (n in listOf("vert", "bleu", "rouge", "noir")) {
                    val k = l.count { it.niveau == n }
                    val exemple = PisteDescendue("", "", "alpin", n, "", "", 0, 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pastille(teintePiste(exemple), 12)
                        TexteSport("$k", if (k > 0) Color.White else TeintesAppli.sourd, 17.sp, Modifier.padding(start = 5.dp))
                    }
                }
            }
            if (c.enCours) TexteCourant("Igor rapproche encore des séances de ski des pistes d'OpenStreetMap…", TeintesAppli.pale, 13.sp, Modifier.padding(top = 8.dp))
        }
    }
    if (l.isEmpty()) TexteCourant("Aucune piste pour l'instant : une séance de ski ou de snowboard qui suit une piste d'OpenStreetMap la gagne. Les remontées ne comptent pas.",
        modifier = Modifier.padding(top = 12.dp))
    for (p in l) Panneau(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pastille(teintePiste(p), 22)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                TexteSport(p.nom.ifBlank { "Piste sans nom" }.uppercase(), Color.White, 17.sp, lignes = 1)
                val date = if (p.debut > 0) "1re descente le " + jourMois.format(Instant.ofEpochMilli(p.debut).atZone(ZoneId.systemDefault())) else null
                TexteCourant(listOfNotNull(nomNiveau(p), date).joinToString(" · "), TeintesAppli.pale, 13.sp, lignes = 1)
            }
            TexteSport("×${p.fois}", if (p.fois > 1) TeintesAppli.or else TeintesAppli.pale, 20.sp)
        }
    }
}

/** Un rond de couleur ; bordé pour qu'une piste noire se voie sur le fond de nuit. */
@Composable
private fun Pastille(c: Color, dp: Int) =
    Box(Modifier.size(dp.dp).clip(RoundedCornerShape(50)).background(c).border(1.dp, TeintesAppli.pale.copy(alpha = 0.5f), RoundedCornerShape(50)))
