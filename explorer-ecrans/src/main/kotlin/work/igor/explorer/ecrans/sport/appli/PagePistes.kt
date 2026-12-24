package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.drawBehind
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
import work.igor.explorer.ecrans.sport.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn

/* ----- L'onglet Pistes de la collection (croquis 149 F) : les pistes de ski descendues, dans leur couleur ----- */

/** Les couleurs des pistes : celles du balisage (verte, bleue, rouge, noire), dans les teintes du thème ; sinon celle d'igor-geo. */
internal fun teintePiste(p: PisteDescendue): Color = when (p.niveau) {
    "vert" -> TenueSport.vert
    "bleu" -> TenueSport.bleu
    "rouge" -> TenueSport.pisteRouge
    "noir" -> Color(0xFF0A0C10)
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
    CarteMontagne(Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Surtitre("Pistes descendues"); GrandNombre("${l.size}") }
                for (n in listOf("rouge", "bleu", "noir", "vert")) {
                    val k = l.count { it.niveau == n }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pastille(teintePiste(PisteDescendue("", "", "alpin", n, "", "", 0, 1)), 15, n == "noir")
                        Chiffre("$k", 15.sp, if (k > 0) TenueSport.texte else TenueSport.sourd, Modifier.padding(start = 6.dp))
                    }
                }
            }
            if (c.enCours) Courant("Igor rapproche encore des séances de ski des pistes d'OpenStreetMap…", TenueSport.pale, 13.5.sp, Modifier.padding(top = 8.dp))
        }
    }
    if (l.isEmpty()) TexteCourant("Aucune piste pour l'instant : une séance de ski ou de snowboard qui suit une piste d'OpenStreetMap la gagne. Les remontées ne comptent pas.",
        modifier = Modifier.padding(top = 12.dp))
    else CarteLignes { l.forEachIndexed { i, p -> LigneSimple(i == l.lastIndex) {
        Pastille(teintePiste(p), 15, p.niveau == "noir")
        Column(Modifier.weight(1f)) {
            TitreSport(p.nom.ifBlank { "Piste sans nom" }, TenueSport.texte, 20.sp, lignes = 1)
            val date = if (p.debut > 0) "1re descente le " + jourMois.format(Instant.ofEpochMilli(p.debut).atZone(ZoneId.systemDefault())) else null
            Courant(listOfNotNull(nomNiveau(p), date).joinToString(" · "), TenueSport.pale, 13.5.sp, lignes = 1)
        }
        Chiffre("×${p.fois}", 15.sp, TenueSport.texte)
    } } }
}

/** Un rond de couleur ; [cerne] : l'anneau clair qui fait voir une piste noire sur le fond de nuit. */
@Composable
private fun Pastille(c: Color, dp: Int, cerne: Boolean = false) =
    Box(Modifier.size(dp.dp).drawBehind {
        // Le cerne est autour du rond, pas dedans : le rond noir garde la taille des autres (planche G).
        if (cerne) drawCircle(TenueSport.texte.copy(alpha = 0.6f), size.minDimension / 2 + 0.75.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        drawCircle(c)
    })
