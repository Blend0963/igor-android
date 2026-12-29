package work.igor.telephone.page205.homelab

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.commun.homelab.CibleLab
import work.igor.commun.homelab.DemandeLab
import work.igor.commun.homelab.DitsHomelab
import work.igor.commun.homelab.FicheLab
import work.igor.telephone.READING
import work.igor.telephone.coeur.fondFeuille
import work.igor.telephone.margeBas
import work.igor.telephone.page205.ParDessus
import work.igor.telephone.page205.Rond
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.Traits205
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u

/*
 * La fiche d'un bloc ou d'une ligne (croquis 235) : ce qu'on en sait, ce qu'il contient, puis ses commandes, toujours au bas. Elle laisse
 * voir le bloc choisi au-dessus d'elle. Ce qui coupe revient ici en question : c'est le cœur qui la pose.
 */
@Composable
internal fun FicheHomelab(e: EtatHomelab) {
    val h = e.h ?: return
    val q = e.question
    if (q != null) return PanneauLab("Confirmation", { e.question = null }, voile = true) {
        Text(q.second.question, style = mots(30, Tons.clair, FontWeight.Medium, 1.3f))
        Spacer(Modifier.height(30.u))
        Row(horizontalArrangement = Arrangement.spacedBy(16.u)) {
            BoutonLab("Annuler", Modifier.weight(1f)) { e.question = null }
            BoutonLab(if (e.enCours != null) "Envoi" else "Confirmer", Modifier.weight(1f), clair = true, actif = e.enCours == null) { e.confirme() }
        }
    }
    val c = e.cible ?: return
    val f = FicheLab.de(h, c, e.regles)
    PanneauLab(f?.titre ?: "Fiche", { e.cible = null }) { key(c) { if (f == null) { Entete("Plus dans la maison", "") { e.cible = null } } else Contenu(f, e) } }
}

@Composable
private fun Entete(titre: String, sous: String, onFerme: () -> Unit) = Row(verticalAlignment = Alignment.Top) {
    Column(Modifier.weight(1f).padding(top = 6.u)) {
        Text(titre, style = mots(34, Tons.clair, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sous.isNotEmpty()) Text(sous, style = mots(23, Tons.pale), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
    }
    Rond(Traits205.croix, "Fermer", CIBLE, picto = 28, onClick = onFerme)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Contenu(f: FicheLab, e: EtatHomelab) {
    Entete(f.titre, f.sous) { e.cible = null }
    val d = rememberScrollState()
    Column(Modifier.weight(1f, fill = false).bordsFondus(d).verticalScroll(d).padding(top = 14.u, bottom = 14.u)) {
        f.jauges.forEach { (n, v) -> JaugeLab(n, (v / 100).toFloat(), DitsHomelab.pct(v)) }
        f.lignes.forEachIndexed { i, l -> LigneLab(l.nom, null, l.valeur, couleur(l.ton), i == 0, l.cible?.let { c -> { e.cible = c } }) }
        f.bascules.forEach { a -> BasculeLab(a, false, e.enCours == null) { v -> e.envoie(DemandeLab.action(a, v)) } }
        f.sections.forEach { (titre, l) ->
            Text(titre, style = mots(23, Tons.pale, FontWeight.Medium), modifier = Modifier.padding(top = 22.u, bottom = 4.u))
            l.forEachIndexed { i, x -> LigneLab(x.nom, null, x.valeur, couleur(x.ton), i == 0, x.cible?.let { c -> { e.cible = c } }) }
        }
    }
    Message(e)
    if (f.commandes.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(top = 14.u), horizontalArrangement = Arrangement.spacedBy(14.u), verticalArrangement = Arrangement.spacedBy(14.u)) {
        f.commandes.forEach { c -> BoutonLab(if (e.enCours == c.demande) "Envoi" else c.nom, clair = c.clair, actif = e.enCours == null) { e.envoie(c.demande) } }
    }
}

/** Ce que la dernière commande a donné. */
@Composable
internal fun Message(e: EtatHomelab) { e.message?.let { (t, refus) -> Text(t, style = mots(23, if (refus) Tons.ambre else Tons.vert), modifier = Modifier.padding(vertical = 8.u)) } }

/** Les deux bords d'une liste s'effacent quand elle a une suite de ce côté. */
internal fun Modifier.bordsFondus(d: ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); val f = 26.dp.toPx()
    if (d.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, f), Offset.Zero, Size(size.width, f), blendMode = BlendMode.DstIn)
    if (d.canScrollForward) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - f, size.height), Offset(0f, size.height - f), Size(size.width, f), blendMode = BlendMode.DstIn)
}

/** La feuille du bas ; toucher au-dessus la ferme. [voile] : le reste s'assombrit (une question attend). */
@Composable
private fun PanneauLab(nom: String, onFerme: () -> Unit, voile: Boolean = false, contenu: @Composable ColumnScope.() -> Unit) = ParDessus {
    BoxWithConstraints(Modifier.fillMaxSize().then(if (voile) Modifier.background(work.igor.theme.Teintes.voile) else Modifier).clickable(null, null, onClick = onFerme), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = READING).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(fondFeuille).drawWithContent { drawContent(); drawRect(Color.White.copy(alpha = .12f), size = Size(size.width, 1.dp.toPx())) }
                .clickable(null, null) {}.semantics { paneTitle = nom }.margeBas().heightIn(max = maxHeight * .62f).padding(start = 28.u, end = 28.u, top = 16.u, bottom = 34.u),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(64.u).height(7.u).clip(RoundedCornerShape(4.u)).background(Color.White.copy(alpha = .18f)))
            Spacer(Modifier.height(20.u)); contenu()
        }
    }
}
