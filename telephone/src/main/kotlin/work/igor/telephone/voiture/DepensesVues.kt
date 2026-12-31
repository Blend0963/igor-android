package work.igor.telephone.voiture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt
import work.igor.commun.voiture.DepensesRoute
import work.igor.commun.voiture.MoisDepenses
import work.igor.commun.voiture.ResumeTrajet
import work.igor.commun.voiture.SansPeage
import work.igor.commun.voiture.TrajetVu
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.coeur.txt
import work.igor.theme.verre

/* « Dépenses de route » (croquis 244, C et D) : les vues seules, sans réseau. Péages en bleu, carburant en vert, toujours nommés. */

private val PEAGES = Color(0xFF5A9FD4)
private val CARBURANT = Color(0xFF7FC79A)
private val sous = txt.copy(fontSize = 14.sp, color = IgorColors.pale)
private const val BARRE_MAX = 118

/** Le mois en cours, et les quatre d'avant. [mois] : cinq, du plus ancien au plus récent. */
@Composable
internal fun CarteMois(mois: List<MoisDepenses>, modifier: Modifier = Modifier) {
    val ici = mois.last()
    Column(modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 20.dp)) {
        Text(DepensesRoute.moisLong(ici.mois), style = txt.copy(fontSize = 17.sp, color = IgorColors.pale))
        val (e, c) = String.format(Locale.FRENCH, "%.2f", ici.total).split(',')
        Text(buildAnnotatedString { append(e); withStyle(SpanStyle(fontSize = 25.sp)) { append(",$c €") } }, style = chiffres.copy(fontSize = 56.sp, lineHeight = 62.sp), maxLines = 1)
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) { Legende(PEAGES, "Péages", ici.peagesEur); Legende(CARBURANT, "Carburant", ici.carburantEur) }
        val haut = mois.maxOf { it.total }.coerceAtLeast(1.0)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp).height((BARRE_MAX + 48).dp), Arrangement.SpaceBetween, Alignment.Bottom) {
            for (m in mois) {
                val actuel = m === ici
                val dit = "${DepensesRoute.moisLong(m.mois)} : ${DepensesRoute.eur(m.total)}, péages ${DepensesRoute.eur(m.peagesEur)}, carburant ${DepensesRoute.eur(m.carburantEur)}"
                Column(Modifier.width(54.dp).clearAndSetSemantics { contentDescription = dit }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val k = if (actuel) IgorColors.texte else IgorColors.pale
                    Text("${m.total.roundToInt()} €", style = chiffres.copy(fontSize = 13.sp, color = k), maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Barre((m.peagesEur / haut * BARRE_MAX).dp, PEAGES, haut = true, bas = m.carburantEur <= 0)
                    if (m.peagesEur > 0 && m.carburantEur > 0) Spacer(Modifier.height(2.dp))
                    Barre((m.carburantEur / haut * BARRE_MAX).dp, CARBURANT, haut = m.peagesEur <= 0, bas = false)
                    Text(DepensesRoute.moisCourt(m.mois), style = txt.copy(fontSize = 14.sp, color = k), maxLines = 1, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

@Composable
private fun Barre(h: Dp, k: Color, haut: Boolean, bas: Boolean) {
    if (h <= 0.dp) return
    val r = if (haut) 5.dp else 0.dp; val b = if (bas) 3.dp else 0.dp
    Box(Modifier.width(26.dp).height(h.coerceAtLeast(2.dp)).clip(RoundedCornerShape(r, r, b, b)).background(k))
}

@Composable
private fun Legende(k: Color, nom: String, eur: Double) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(k))
    Text("$nom ${DepensesRoute.eur(eur)}", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), maxLines = 1, modifier = Modifier.padding(start = 7.dp))
}

@Composable
internal fun LigneTrajet(t: TrajetVu, maintenant: Long, zone: ZoneId, onClick: () -> Unit) = Deux(
    DepensesRoute.titre(t), t.totalEur?.let(DepensesRoute::eur).orEmpty(),
    listOfNotNull(DepensesRoute.jour(t.debut, maintenant, zone), t.km?.let { "${it.roundToInt()} km" }).joinToString(" · "), DepensesRoute.peages(t),
    Modifier.clickable(role = Role.Button, onClick = onClick),
)

/** Une carte de deux lignes : un nom et sa somme, puis leurs détails. */
@Composable
private fun Deux(nom: String, somme: String, detail: String, droite: String, geste: Modifier = Modifier) =
    Column(Modifier.fillMaxWidth().verre(22.dp).then(geste).padding(horizontal = 18.dp, vertical = 13.dp), Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(nom, style = txt.copy(fontSize = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
            Text(somme, style = chiffres.copy(fontSize = 22.sp), maxLines = 1)
        }
        Row { Text(detail, style = sous, maxLines = 1, modifier = Modifier.weight(1f)); Text(droite, style = sous, maxLines = 1) }
    }

/** Ce qu'a coûté un trajet : chaque péage, le carburant, le total ; puis le même trajet sans péage. */
@Composable
internal fun DetailDepenses(t: TrajetVu, sansPeage: SansPeage?, maintenant: Long, zone: ZoneId) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Text(DepensesRoute.titre(t), style = txt.copy(fontSize = 24.sp, lineHeight = 30.sp), maxLines = 3)
            Text(listOfNotNull(DepensesRoute.jour(t.debut, maintenant, zone), t.km?.let { "${it.roundToInt()} km" }, ResumeTrajet.duree(t.fin - t.debut),
                t.eco?.takeIf { it.isFinite() }?.let { "éco ${it.roundToInt()}" }).joinToString(" · "), style = txt.copy(fontSize = 16.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 2.dp))
        }
        if (t.totalEur != null || t.litres != null) Column(Modifier.fillMaxWidth().verre(28.dp).padding(horizontal = 20.dp, vertical = 12.dp)) {
            for (p in t.peages) Poste("mdi:peage", PEAGES, p.nom ?: "Péage", DepensesRoute.eur(p.eur), if (p.paye) "payé" else "estimé")
            // Un trajet d'avant : le total seul est connu.
            if (t.peages.isEmpty() && (t.peagesEur ?: 0.0) > 0) Poste("mdi:peage", PEAGES, "Péages", DepensesRoute.eur(t.peagesEur!!), if (t.peagesEstime) "estimé" else "payé")
            if (t.litres != null || t.carburantEur != null) Poste("mdi:pompe", CARBURANT, "Carburant", t.carburantEur?.let(DepensesRoute::eur) ?: "—",
                listOfNotNull(t.litres?.let { String.format(Locale.FRENCH, "%.1f L", it) }, if (t.carburantEur != null) "au prix du dernier plein" else "aucun plein noté").joinToString(" · "))
            t.totalEur?.let {
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Total", style = txt.copy(fontSize = 18.sp), modifier = Modifier.weight(1f)); Text(DepensesRoute.eur(it), style = chiffres.copy(fontSize = 34.sp))
                }
            }
        }
        sansPeage?.let { Deux("Sans péage", DepensesRoute.eur(it.eur), DepensesRoute.duree(it, t), DepensesRoute.ecart(it, t)) }
    }
}

@Composable
private fun Poste(picto: String, k: Color, nom: String, somme: String, detail: String) = Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    MdiIcon(picto, k, 24.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(nom, style = txt.copy(fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = sous, maxLines = 1)
    }
    Text(somme, style = chiffres.copy(fontSize = 21.sp), maxLines = 1)
}
