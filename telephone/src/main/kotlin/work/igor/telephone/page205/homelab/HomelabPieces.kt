package work.igor.telephone.page205.homelab

import work.igor.theme.partGlissante
import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.homelab.ActionLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.TonLab
import work.igor.commun.homelab.TraficLab
import work.igor.telephone.coeur.plein
import work.igor.telephone.page205.Bascule
import work.igor.telephone.page205.Jauge205
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.Trait205
import work.igor.telephone.page205.chiffres
import work.igor.telephone.page205.filetHaut
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u
import work.igor.theme.creux
import work.igor.theme.verre
import java.time.ZoneId

/** Les pièces du homelab que le reste du téléphone n'a pas. Une cible y fait toujours 48 dp ou plus. */
internal val CIBLE = 80
internal val LOUPE = Trait205("M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13zM15.3 15.3L20 20")
private val ivoire = Brush.verticalGradient(listOf(Color(0xFFF4EFE6), Color(0xFFDDD5C6)))
private val encre = Color(0xFF1A1A18)

internal fun couleur(t: TonLab): Color = when (t) { TonLab.BON -> Tons.vert; TonLab.ALERTE -> Tons.ambre; TonLab.PALE -> Tons.pale; TonLab.ORDINAIRE -> Tons.chiffre }

/** Un bouton de fiche. Clair : ouvrir, enregistrer ; sombre : agir. */
@Composable
internal fun BoutonLab(texte: String, modifier: Modifier = Modifier, clair: Boolean = false, actif: Boolean = true, onClick: () -> Unit) = Box(
    modifier.heightIn(min = CIBLE.u).then(if (clair) Modifier.plein((CIBLE / 2).u, ivoire, Color(0x59000000)) else Modifier.verre((CIBLE / 2).u)).alpha(if (actif) 1f else .5f)
        .clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 30.u), contentAlignment = Alignment.Center,
) { Text(texte, style = mots(25, if (clair) encre else Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) }

/** Le choix d'un onglet : chacun à la largeur de son mot, le choisi en ivoire. */
@Composable
internal fun OngletsLab(choix: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) = Box(modifier.creux(((CIBLE + 10) / 2).u).padding(5.u)) {
    val places = remember { PlacesChoix() }
    MatiereGlissante(places, choisi, choix.size, Modifier.plein((CIBLE / 2).u, ivoire, Color(0x59000000)))
    Row(Modifier.fillMaxWidth()) {
        choix.forEachIndexed { i, t ->
            Box(
                Modifier.weight(t.length + 3.2f).placeDeChoix(places, i).height(CIBLE.u).clip(RoundedCornerShape((CIBLE / 2).u))
                    .semantics { selected = i == choisi }.clickable(role = Role.Tab) { onChoix(i) }, contentAlignment = Alignment.Center,
            ) { Text(t, style = mots(22, couleurVivante(if (i == choisi) encre else Tons.gris), FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Clip, softWrap = false) }
        }
    }
}

/** Une rangée qui défile de côté ; ses deux bords s'effacent quand il y a une suite. */
@Composable
internal fun Modifier.defileDeCote(e: ScrollState, fondu: Dp = 28.dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); val f = fondu.toPx()
    if (e.canScrollForward) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - f, size.width), Offset(size.width - f, 0f), Size(f, size.height), blendMode = BlendMode.DstIn)
    if (e.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, f), Offset.Zero, Size(f, size.height), blendMode = BlendMode.DstIn)
}.horizontalScroll(e)

/** Un choix parmi beaucoup (les serveurs, les filtres) : des boutons sur une ligne qui défile. */
@Composable
internal fun ChoixLab(choix: List<String>, choisi: Int, onChoix: (Int) -> Unit) = Row(Modifier.fillMaxWidth().defileDeCote(rememberScrollState()).padding(vertical = 6.u), horizontalArrangement = Arrangement.spacedBy(12.u)) {
    choix.forEachIndexed { i, t ->
        // Chaque choix a son creux : l'ivoire s'y allume en fondu, il ne passe pas d'un creux à l'autre.
        val part = partGlissante(if (i == choisi) 1f else 0f).value
        Box(Modifier.height(CIBLE.u).then(if (part < 1f) Modifier.creux((CIBLE / 2).u) else Modifier)) {
            if (part > 0f) Box(Modifier.matchParentSize().alpha(part).plein((CIBLE / 2).u, ivoire, Color(0x59000000)))
            Box(Modifier.height(CIBLE.u).clip(RoundedCornerShape((CIBLE / 2).u)).semantics { selected = i == choisi }.clickable(role = Role.Tab) { onChoix(i) }.padding(horizontal = 28.u), contentAlignment = Alignment.Center) {
                Text(t, style = mots(23, couleurVivante(if (i == choisi) encre else Tons.gris), FontWeight.Medium), maxLines = 1)
            }
        }
    }
}

/** Une ligne : un nom, un détail, une valeur dite en couleur. */
@Composable
internal fun LigneLab(nom: String, detail: String? = null, valeur: String = "", ton: Color = Tons.chiffre, premiere: Boolean = true, onClick: (() -> Unit)? = null, droite: (@Composable () -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().filetHaut(!premiere).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = if (onClick != null) CIBLE.u else 66.u).padding(vertical = 8.u),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u),
) {
    Column(Modifier.weight(1f)) {
        Text(nom, style = mots(26, Tons.clair, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!detail.isNullOrBlank()) Text(detail, style = mots(21, Tons.pale), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.u))
    }
    // Une longue valeur (une image, une adresse) garde la moitié de la ligne.
    if (valeur.isNotEmpty()) Text(valeur, style = mots(24, ton), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = if (valeur.length > 22) Modifier.weight(1.1f) else Modifier)
    droite?.invoke()
}

/** Une bascule : la ligne entière la change. Sans état connu, elle ne se montre pas allumée ni éteinte : elle ne se touche pas. */
@Composable
internal fun BasculeLab(a: ActionLab, premiere: Boolean, actif: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    val etat = a.actif
    Row(
        Modifier.fillMaxWidth().filetHaut(!premiere).semantics { stateDescription = when (etat) { true -> "Activé"; false -> "Désactivé"; null -> "État inconnu" } }
            .clickable(enabled = actif && etat != null, role = Role.Switch) { onChange(etat != true) }.heightIn(min = CIBLE.u).padding(vertical = 8.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.u),
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.nom, style = mots(26, Tons.clair, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = mots(21, Tons.pale), modifier = Modifier.padding(top = 2.u))
        }
        if (etat == null) Text("État inconnu", style = mots(22, Tons.pale)) else Bascule(etat, Modifier.alpha(if (actif) 1f else .5f))
    }
}

/** « Processeur ▬▬▬── 34 % ». */
@Composable
internal fun JaugeLab(nom: String, part: Float, dit: String, couleur: Color = Color(0xFFE6E0D4)) = Row(Modifier.fillMaxWidth().heightIn(min = 54.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
    Text(nom, style = mots(24, Tons.doux), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(170.u))
    Jauge205(part, couleur, Modifier.weight(1f), hauteur = 11)
    Text(dit, style = chiffres(24, Tons.clair), maxLines = 1)
}

/** Une longue liste : le début, puis la suite à la demande. Le nombre qui reste est toujours dit. */
@Composable
internal fun <T> ColumnScope.ListeLab(l: List<T>, debut: Int = 12, ligne: @Composable (T, Boolean) -> Unit) {
    var n by remember { mutableIntStateOf(debut) }
    l.take(n).forEachIndexed { i, x -> ligne(x, i == 0) }
    if (l.size > n) { Spacer(Modifier.height(12.u)); BoutonLab("Afficher la suite (${l.size - n})", Modifier.align(Alignment.CenterHorizontally)) { n += 40 } }
}

/**
 * Les échanges avec Internet sur 24 heures : reçu en bleu au-dessus, envoyé en ambre dessous. Le doigt remonte dans le temps ;
 * « En direct » ramène à maintenant.
 */
@Composable
internal fun FriseLab(t: TraficLab, choisi: Int?, zone: ZoneId, onChoix: (Int?) -> Unit) {
    val p = t.points; val i = (choisi ?: p.lastIndex).coerceIn(0, p.lastIndex); val change by rememberUpdatedState(onChoix)
    // Le dernier point, c'est maintenant : on repasse en direct.
    fun la(part: Float): Int? = DitsHomelab.point(t, part).takeIf { it < p.lastIndex }
    Column(Modifier.fillMaxWidth().verre(36.u).padding(horizontal = 28.u, vertical = 24.u)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Échanges, 24 heures", style = mots(27, Tons.clair, FontWeight.Medium), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.heightIn(min = if (choisi != null) CIBLE.u else 52.u).then(if (choisi != null) Modifier.verre((CIBLE / 2).u).clickable(role = Role.Button) { onChoix(null) } else Modifier.creux(26.u)).padding(horizontal = 22.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.u)) {
                if (choisi == null) Box(Modifier.size(11.u).clip(CircleShape).background(Tons.vert))
                Text(if (choisi == null) "En direct" else DitsHomelab.heure(p[i].t, p.last().t, zone), style = mots(23, Tons.clair), maxLines = 1)
            }
        }
        Row(Modifier.padding(top = 8.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.u)) {
            Legende(Tons.bleu); Text("Reçu ", style = mots(23, Tons.pale)); Text(DitsHomelab.mbit(p[i].recu), style = chiffres(24, Tons.clair))
            Spacer(Modifier.width(8.u)); Legende(Tons.ambre); Text("Envoyé ", style = mots(23, Tons.pale)); Text(DitsHomelab.mbit(p[i].envoye), style = chiffres(24, Tons.clair)); Text("Mbit/s", style = mots(23, Tons.pale))
        }
        Canvas(
            Modifier.padding(top = 14.u).fillMaxWidth().height(170.u).semantics { contentDescription = "Reçu et envoyé sur 24 heures" }
                .pointerInput(t) { detectTapGestures { change(la(it.x / size.width)) } }
                .pointerInput(t) { detectHorizontalDragGestures { c, _ -> c.consume(); change(la(c.position.x / size.width)) } },
        ) {
            val a = p.first().t; val duree = (p.last().t - a).coerceAtLeast(1); val maxi = p.maxOf { it.recu }.coerceAtLeast(.1); val haut = size.height * .78f; val milieu = 2.dp.toPx(); val bas = size.height - haut - milieu
            // La même échelle des deux côtés, tant que l'envoi tient dessous.
            val k = minOf(haut / maxi, bas / p.maxOf { it.envoye }.coerceAtLeast(.01))
            fun x(j: Int) = (p[j].t - a).toFloat() / duree * size.width
            val ligne = Path(); val dessous = Path().apply { moveTo(0f, haut + milieu) }
            p.indices.forEach { j -> val y = haut - (p[j].recu * k).toFloat(); if (j == 0) ligne.moveTo(x(j), y) else ligne.lineTo(x(j), y); dessous.lineTo(x(j), haut + milieu + (p[j].envoye * k).toFloat()) }
            dessous.lineTo(size.width, haut + milieu); dessous.close()
            drawPath(Path().apply { addPath(ligne); lineTo(size.width, haut); lineTo(0f, haut); close() }, Tons.bleu.copy(alpha = .28f)); drawPath(ligne, Tons.bleu, style = Stroke(1.6.dp.toPx())); drawPath(dessous, Tons.ambre.copy(alpha = .75f))
            if (choisi != null) drawRect(Tons.clair, Offset(x(i) - .75.dp.toPx(), 0f), Size(1.5.dp.toPx(), size.height))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.u), horizontalArrangement = Arrangement.SpaceBetween) { DitsHomelab.reperes(t, zone).forEach { Text(it, style = mots(18, Tons.eteint), maxLines = 1) } }
    }
}
@Composable private fun Legende(c: Color) = Box(Modifier.width(24.u).height(7.u).clip(RoundedCornerShape(4.u)).background(c))
