package work.igor.telephone.coeur

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.Barlow
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors
import work.igor.telephone.READING

/*
 * La charte des pages du cœur (croquis 70 et 71, version téléphone) : fond #131211, cartes #1b1a18 / #22201e, traits
 * #2c2a27, texte os, gris, rouge (l'œil, et seulement les gestes qui effacent), ambre (en cours, fil seul, suspendu),
 * vert. Barlow partout (Rubik n'est pas embarquée dans l'application : les chiffres sont en Barlow). Boutons en pilule,
 * le bouton principal os sur fond sombre. Les gestes passent par des feuilles qui montent du bas.
 */

internal val vert = Color(0xFF7FB58F)
internal val txt = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 15.sp)

/**
 * Les pages de l'écran d'Igor (l'icône « Discussions »), en onglets. Agenda et Notes n'y sont plus (21 déc.) : ce sont
 * des onglets du tableau. Un appareil qui n'est pas administrateur ne voit que les fils.
 */
enum class OngletCoeur(val titre: String) {
    FILS("Fils"), MEMOIRE("Mémoire"), RAPPELS("Rappels"), COUTS("Coûts");

    companion object {
        fun visibles(admin: Boolean): List<OngletCoeur> = if (admin) entries else listOf(FILS)
    }
}

/**
 * La page est une page du tableau (Agenda, Notes : chantier « agenda et notes » § 1) : la rangée d'onglets du tableau
 * est au-dessus, la barre « Demander à Igor » dessous et les marges d'Android déjà prises ; ni « ← Igor », ni marges.
 */
internal val LocalPageTableau = androidx.compose.runtime.staticCompositionLocalOf { false }

/** « ← Igor », l'œil et le titre ; à droite, ce que la page ajoute. Dans le tableau : le titre et la droite seuls. */
@Composable
internal fun EnteteCoeur(titre: String, onRetour: () -> Unit, droite: @Composable RowScope.() -> Unit = {}) {
    if (LocalPageTableau.current) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titre, style = txt.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            droite()
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("←  Igor", style = txt.copy(color = IgorColors.pale, fontSize = 14.sp),
                modifier = Modifier.semantics { contentDescription = "Retour" }.clickable(role = Role.Button, onClick = onRetour).padding(vertical = 8.dp))
            Spacer(Modifier.weight(1f))
            droite()
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)) {
            Eye(26.dp)
            Spacer(Modifier.width(10.dp))
            Text(titre, style = txt.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium))
        }
    }
}

/** Un titre de sous-écran : « ‹ » et le titre, avec un menu à droite. */
@Composable
internal fun BarreRetour(titre: String, onRetour: () -> Unit, sous: (@Composable () -> Unit)? = null, droite: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", style = txt.copy(fontSize = 28.sp, color = IgorColors.pale),
            modifier = Modifier.semantics { contentDescription = "Retour" }.clickable(role = Role.Button, onClick = onRetour).padding(horizontal = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(titre, style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            sous?.invoke()
        }
        droite()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(IgorColors.trait))
}

@Composable
internal fun Onglets(actif: OngletCoeur, visibles: List<OngletCoeur>, onChoix: (OngletCoeur) -> Unit) {
    if (visibles.size < 2) return
    Segments(visibles.map { it.titre }, visibles.indexOf(actif)) { onChoix(visibles[it]) }
}

/** Des segments sur une piste (onglets, vues) : le choisi en os. */
@Composable
internal fun Segments(titres: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) {
    Row(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(IgorColors.carte).padding(3.dp)) {
        titres.forEachIndexed { i, t ->
            Text(t, style = txt.copy(fontSize = 13.sp, color = if (i == choisi) IgorColors.fond else IgorColors.pale, fontWeight = if (i == choisi) FontWeight.Medium else FontWeight.Normal),
                maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (i == choisi) IgorColors.texte else Color.Transparent)
                    .clickable(role = Role.Tab) { onChoix(i) }.padding(vertical = 7.dp))
        }
    }
}

/** Des pastilles qui défilent (catégories, filtres). */
@Composable
internal fun Pastilles(items: List<Pair<String, Boolean>>, onChoix: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, (t, oui) -> Pastille(t, oui) { onChoix(i) } }
    }
}

@Composable
internal fun Pastille(t: String, oui: Boolean, couleur: Color = IgorColors.texte, onClick: (() -> Unit)? = null) {
    Text(t, style = txt.copy(fontSize = 12.sp, color = if (oui) IgorColors.fond else couleur),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (oui) couleur else IgorColors.carte2)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(horizontal = 10.dp, vertical = 5.dp))
}

enum class SorteBouton { NORMAL, PRINCIPAL, DANGER }

@Composable
internal fun Bouton(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, sorte: SorteBouton = SorteBouton.NORMAL, actif: Boolean = true) {
    val (fond, encre) = when (sorte) {
        SorteBouton.PRINCIPAL -> IgorColors.texte to IgorColors.fond
        SorteBouton.DANGER -> IgorColors.rouge to IgorColors.texte
        SorteBouton.NORMAL -> IgorColors.carte2 to IgorColors.texte
    }
    Text(texte, style = txt.copy(fontSize = 15.sp, color = if (actif) encre else encre.copy(alpha = 0.4f), fontWeight = FontWeight.Medium),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(24.dp)).background(if (actif) fond else fond.copy(alpha = 0.5f))
            .clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp))
}

/** Le grand bouton sous le pouce (« ＋ Nouveau fil »). */
@Composable
internal fun BoutonPouce(texte: String, onClick: () -> Unit) {
    Bouton("+  $texte", onClick, Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
}

/** Deux boutons côte à côte (Annuler / Confirmer). */
@Composable
internal fun DeuxBoutons(gauche: String, onGauche: () -> Unit, droite: String, onDroite: () -> Unit, sorteDroite: SorteBouton = SorteBouton.PRINCIPAL, droiteActif: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Bouton(gauche, onGauche, Modifier.weight(1f))
        Bouton(droite, onDroite, Modifier.weight(1f), sorteDroite, droiteActif)
    }
}

/** Une feuille qui monte du bas, sur un voile ; toucher le voile ferme. */
@Composable
internal fun Feuille(onFerme: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(remember { MutableInteractionSource() }, null, onClick = onFerme), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = READING).fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(IgorColors.carte)
                .clickable(remember { MutableInteractionSource() }, null) {}.navigationBarsPadding().imePadding()
                .heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait))
            Spacer(Modifier.height(12.dp))
            contenu()
        }
    }
}

@Composable
internal fun TitreFeuille(t: String, sous: String? = null) {
    Text(t, style = txt.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium))
    sous?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 3.dp)) }
}

@Composable
internal fun Etiquette(t: String) {
    Text(t.uppercase(), style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd, letterSpacing = 0.8.sp), modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

/** Un champ de saisie sombre, bordé ; [masque] pour un secret (le clavier ne l'apprend pas). */
@Composable
internal fun Champ(
    valeur: String, onChange: (String) -> Unit, indication: String, modifier: Modifier = Modifier,
    lignes: Int = 1, masque: Boolean = false, clavier: KeyboardType = KeyboardType.Text, erreur: Boolean = false,
) {
    BasicTextField(
        value = valeur, onValueChange = onChange, singleLine = lignes == 1, minLines = lignes, maxLines = if (lignes == 1) 1 else 12,
        textStyle = txt.copy(fontSize = 16.sp), cursorBrush = SolidColor(IgorColors.texte),
        visualTransformation = if (masque) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (masque) KeyboardType.Password else clavier),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(IgorColors.fond)
                .border(1.dp, if (erreur) IgorColors.ambre else IgorColors.trait, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 11.dp)) {
                if (valeur.isEmpty()) Text(indication, style = txt.copy(fontSize = 15.sp, color = IgorColors.sourd))
                inner()
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** Une case à cocher sur une ligne (« Effacer aussi le message d'origine », « Téléphone »). */
@Composable
internal fun Case(t: String, oui: Boolean, sous: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(IgorColors.carte2)
        .border(1.dp, if (oui) IgorColors.pale else Color.Transparent, RoundedCornerShape(12.dp))
        .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(if (oui) IgorColors.texte else Color.Transparent).border(1.5.dp, IgorColors.pale, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            if (oui) Text("✓", style = txt.copy(fontSize = 12.sp, color = IgorColors.fond, fontWeight = FontWeight.Medium))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(t, style = txt.copy(fontSize = 14.sp))
            sous?.let { Text(it, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd)) }
        }
    }
}

/** Une carte de liste, touchable. */
@Composable
internal fun Carte(onClick: (() -> Unit)? = null, bord: Color? = null, contenu: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(IgorColors.carte)
        .let { if (bord != null) it.border(1.dp, bord, RoundedCornerShape(14.dp)) else it }
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(horizontal = 14.dp, vertical = 11.dp), content = contenu)
}

@Composable
internal fun Section(t: String, droite: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 4.dp)) {
        Text(t.uppercase(), style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd, letterSpacing = 0.8.sp), modifier = Modifier.weight(1f))
        droite?.let { Text(it, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd)) }
    }
}

/** Une phrase après un geste, ou un refus. */
@Composable
internal fun Dit(t: String?) {
    t ?: return
    Text(t, style = txt.copy(fontSize = 14.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
}

/** L'œil éteint, gris : une page vide. */
@Composable
internal fun OeilGris(taille: Dp = 48.dp) {
    Canvas(Modifier.size(taille)) {
        val anneau = size.minDimension * 0.14f
        drawCircle(IgorColors.sourd, radius = size.minDimension / 2 - anneau / 2, style = Stroke(anneau))
        drawCircle(IgorColors.sourd, radius = size.minDimension * 0.18f)
    }
}

@Composable
internal fun Vide(titre: String, texte: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OeilGris()
        Text(titre, style = txt.copy(fontSize = 19.sp), modifier = Modifier.padding(top = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(texte, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** La colonne de lecture d'une page du cœur : centrée, 840 dp au plus (Fold ouvert, tablette). */
@Composable
internal fun PageCoeur(contenu: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(IgorColors.fond), contentAlignment = Alignment.TopCenter) {
        val marges = if (LocalPageTableau.current) Modifier else Modifier.statusBarsPadding().navigationBarsPadding().imePadding()
        Column(Modifier.widthIn(max = READING).fillMaxSize().then(marges), content = contenu)
    }
}
