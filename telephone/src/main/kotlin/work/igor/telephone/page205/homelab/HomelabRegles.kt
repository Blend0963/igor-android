package work.igor.telephone.page205.homelab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.commun.homelab.CaseRegle
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.DemandeLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.Homelab
import work.igor.commun.homelab.ReglesLab
import work.igor.telephone.page205.Carte
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.chiffres
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u

/** Les règles : ce que chaque réseau peut joindre, les réglages du pare-feu, ce qu'il a refusé. */
@Composable
internal fun OngletRegles(h: Homelab, e: EtatHomelab) {
    val r = e.regles
    if (r == null) Carte { Text("Lecture des règles", style = mots(25, Tons.pale)) }
    else if (r.etat != "ok" || r.zones.isEmpty()) Carte { Text("Règles d'OPNsense indisponibles", style = mots(25, Tons.pale)) }
    else Tableau(r) { de, vers -> e.cible = CibleLab.Case(de, vers) }
    h.parefeu.groupBy { it.groupe }.toList().sortedBy { (g, _) -> listOf("Règles", "Redirections", "Services").indexOf(g).let { if (it < 0) 9 else it } }.forEach { (g, l) ->
        key(g) { Carte(g) { ListeLab(l, 6) { x, premiere -> BasculeLab(x.action, premiere, e.enCours == null) { v -> e.envoie(DemandeLab.action(x.action, v)) } } } }
    }
    val d = e.reseau ?: return
    if (d.regles.isNotEmpty()) Carte("Règles d'automatisation") {
        ListeLab(d.regles, 6) { x, premiere -> LigneLab(x.nom, listOf("${x.de.ifEmpty { "Tout" }} vers ${x.vers.ifEmpty { "tout" }}", x.port).filter { it.isNotEmpty() }.joinToString(", port "), if (!x.active) "Désactivée" else if (x.bloque) "Bloque" else "Autorise", if (!x.active) Tons.pale else if (x.bloque) Tons.orange else Tons.vert, premiere) }
    }
    if (d.refuses.isNotEmpty()) Carte("Connexions refusées") { ListeLab(d.refuses, 6) { x, premiere -> LigneLab("${x.de} vers ${x.vers}", x.ports.joinToString(", "), "${DitsHomelab.entier(x.fois)} fois", Tons.ambre, premiere) } }
}

private val AUTORISE = Tons.vert.copy(alpha = .62f)
private val BLOQUE = Color(0xFF1C1C1B)

/** De chaque réseau (à gauche) vers chaque réseau (en haut). Les noms de gauche restent, les colonnes défilent de côté. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tableau(r: ReglesLab, onCase: (String, String) -> Unit) = Carte("Règles entre réseaux") {
    Row(Modifier.padding(top = 6.u)) {
        Column(Modifier.width(172.u), verticalArrangement = Arrangement.spacedBy(6.u)) {
            Box(Modifier.height(66.u), contentAlignment = Alignment.BottomStart) { Text("De / vers", style = mots(20, Tons.eteint), modifier = Modifier.padding(bottom = 10.u)) }
            r.zones.forEach { (_, n) -> Box(Modifier.height(CASE), contentAlignment = Alignment.CenterStart) { Text(n, style = mots(23, Tons.doux), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.u)) } }
        }
        Row(Modifier.weight(1f).defileDeCote(rememberScrollState()).padding(end = 6.u), horizontalArrangement = Arrangement.spacedBy(6.u)) {
            r.colonnes.forEach { (vers, nom) ->
                Column(Modifier.width(LARGE.u), verticalArrangement = Arrangement.spacedBy(6.u), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(66.u), contentAlignment = Alignment.BottomCenter) { Text(nom, style = mots(20, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 10.u)) }
                    r.zones.forEach { (de, n) -> if (de == vers) Box(Modifier.height(CASE)) else CaseVue(r.la(de, vers), "$n vers $nom") { onCase(de, vers) } }
                }
            }
        }
    }
    FlowRow(Modifier.padding(top = 20.u), horizontalArrangement = Arrangement.spacedBy(24.u), verticalArrangement = Arrangement.spacedBy(10.u)) {
        Legende("Autorisé") { teinte("tout") }; Legende("En partie") { teinte("partie") }; Legende("Bloqué") { teinte("bloque") }; Legende("Connexions refusées") { teinte("bloque").border(2.dp, Tons.ambre, RoundedCornerShape(9.dp)) }
    }
}
private val CASE = 48.dp
private const val LARGE = 104

@Composable
private fun CaseVue(c: CaseRegle?, nom: String, onClick: () -> Unit) {
    val dit = when (c?.etat) { "tout" -> "autorisé"; "partie" -> "en partie"; "bloque" -> "bloqué"; else -> "règle inconnue" }
    val f = RoundedCornerShape(12.dp)
    Box(
        Modifier.height(CASE).width(LARGE.u).clip(f).teinte(c?.etat).then(if ((c?.refus ?: 0) > 0) Modifier.border(2.dp, Tons.ambre, f) else Modifier)
            .semantics { contentDescription = "$nom : $dit" }.clickable(enabled = c != null, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
    ) { val n = c?.refus ?: 0; if (n > 0) Text(DitsHomelab.entier(n), style = chiffres(22, Tons.clair), maxLines = 1) else if (c == null || c.etat == "inconnu") Text("?", style = mots(22, Tons.eteint)) }
}

/** Vert : autorisé ; à moitié : en partie ; sombre : bloqué ; une règle non lue n'a pas de fond plein. */
private fun Modifier.teinte(etat: String?): Modifier = when (etat) {
    "tout" -> background(AUTORISE)
    "partie" -> background(BLOQUE).drawBehind { drawPath(Path().apply { lineTo(size.width, 0f); lineTo(0f, size.height); close() }, AUTORISE) }
    "bloque" -> background(BLOQUE)
    else -> background(Color.White.copy(alpha = .04f))
}

@Composable
private fun Legende(nom: String, fond: @Composable Modifier.() -> Modifier) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.u)) {
    Box(Modifier.size(28.u).clip(RoundedCornerShape(9.dp)).fond()); Text(nom, style = mots(20, Tons.pale))
}
