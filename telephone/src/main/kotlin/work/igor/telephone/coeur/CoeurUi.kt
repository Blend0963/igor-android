package work.igor.telephone.coeur

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.placeDuTrait
import work.igor.theme.traitGlissant
import work.igor.theme.fondIgor
import work.igor.theme.creux
import work.igor.theme.pastilleGlissante
import work.igor.theme.verre
import work.igor.telephone.margeBas
import work.igor.telephone.margeHaut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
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

/**
 * Le fond d'une page de l'application : celui d'Igor quand elle est ouverte seule ; RIEN quand elle est un onglet du
 * tableau, dont le fond unique est déjà peint derrière toutes les pages. Une page qui repeignait le sien laissait une
 * couture entre deux pages glissées et une bande sous les onglets (retour du 23 décembre 2026).
 */
@Composable
internal fun Modifier.fondDePage(): Modifier = if (LocalPageTableau.current || work.igor.theme.LocalFondPose.current) this else fondIgor()

/** « ← Igor », l'œil et le titre ; à droite, ce que la page ajoute. Dans le tableau : le titre et la droite seuls. */
@Composable
internal fun EnteteCoeur(titre: String, onRetour: () -> Unit, retour: String = "Igor", droite: @Composable RowScope.() -> Unit = {}) {
    if (LocalPageTableau.current) {
        Row(Modifier.fillMaxWidth().padding(start = MARGE, end = MARGE, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titre, style = txt.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
            droite()
        }
        return
    }
    // Croquis 172, planche A : le retour discret (chevron et « Igor », deuxième niveau), puis l'œil et le titre léger de 34.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = MARGE), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.cible48(30.dp).semantics { contentDescription = "Retour" }.clickable(role = Role.Button, onClick = onRetour).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                work.igor.telephone.MdiIcon("chevron-right", IgorColors.pale, 17.dp, Modifier.rotate(180f))
                Spacer(Modifier.width(4.dp))
                Text(retour, style = txt.copy(color = IgorColors.pale, fontSize = 14.sp))
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { droite() }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = MARGE, end = MARGE, top = 8.dp, bottom = 18.dp)) {
            Eye(30.dp, trait = 2.5.dp, pupille = 10.dp)
            Spacer(Modifier.width(12.dp))
            Text(titre, style = txt.copy(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.34).sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    // Croquis 172, planche A : les pages d'Igor en mots, celle qu'on regarde en clair sur un trait rouge.
    // Croquis 176 : le trait glisse d'un mot à l'autre (220 ms).
    val traits = remember { work.igor.theme.PlacesTrait() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = MARGE).padding(bottom = 14.dp).traitGlissant(traits, visibles, actif, IgorColors.rouge), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        visibles.forEach { o ->
            val oui = o == actif
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).cible48(28.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onChoix(o) }, verticalArrangement = Arrangement.Center) {
                Text(o.titre, style = txt.copy(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, color = if (oui) IgorColors.texte else IgorColors.pale), maxLines = 1)
                Spacer(Modifier.height(7.dp))
                Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth().height(2.5.dp).placeDuTrait(traits, o))
            }
        }
    }
}

/** Des segments sur une piste (onglets, vues) : le choisi en os. */
@Composable
internal fun Segments(titres: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) {
    // Croquis 175 : une piste en creux, le segment choisi en clair au fond, haut de 32, à 4 du bord (40 en tout).
    // Croquis 176 : le segment clair glisse d'un choix à l'autre (220 ms), au lieu de sauter.
    Row(modifier.padding(horizontal = MARGE).fillMaxWidth().creux(20.dp).padding(4.dp).pastilleGlissante(choisi, titres.size, IgorColors.texte, 16.dp)) {
        titres.forEachIndexed { i, t ->
            Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Tab) { onChoix(i) }, contentAlignment = Alignment.Center) {
                Text(t, style = txt.copy(fontSize = 13.sp, color = if (i == choisi) encreSurClair else IgorColors.pale, fontWeight = FontWeight.Medium), maxLines = 1)
            }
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

enum class SorteBouton { NORMAL, PRINCIPAL, DANGER, VALIDER }

private val degradeVert = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF8FD4A8), Color(0xFF5FAE7E)))

@Composable
internal fun Bouton(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, sorte: SorteBouton = SorteBouton.NORMAL, actif: Boolean = true, picto: String? = null, chiffre: Boolean = false) {
    // Croquis 175 : une pilule de 48 en relief ; le bouton principal de l'écran, plein, en dégradé ambre (rouge pour le danger).
    val encre = when (sorte) {
        SorteBouton.PRINCIPAL -> work.igor.theme.Teintes.encre
        SorteBouton.VALIDER -> Color(0xFF0D2417)
        SorteBouton.DANGER -> Color.White
        SorteBouton.NORMAL -> IgorColors.texte
    }
    // ([chiffre] : le bouton qui valide une heure, en Rubik léger, pâle tant qu'il n'y a rien à régler.)
    val couleur = if (actif) encre else if (chiffre) IgorColors.pale else encre.copy(alpha = 0.4f)
    Row(modifier.heightIn(min = 48.dp)
        .then(when (sorte) {
            SorteBouton.NORMAL -> Modifier.verre(24.dp)
            SorteBouton.PRINCIPAL -> Modifier.plein(24.dp).then(if (actif) Modifier else Modifier.background(work.igor.theme.Matiere.Igor.fond.copy(alpha = 0.5f)))
            SorteBouton.VALIDER -> Modifier.plein(24.dp, degradeVert, Color(0x555FAE7E)).then(if (actif) Modifier else Modifier.background(work.igor.theme.Matiere.Igor.fond.copy(alpha = 0.5f)))
            SorteBouton.DANGER -> Modifier.plein(24.dp, degradeRouge, Color(0x73E5323B)).then(if (actif) Modifier else Modifier.background(work.igor.theme.Matiere.Igor.fond.copy(alpha = 0.5f)))
        })
        .clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (picto != null) { work.igor.telephone.MdiIcon(picto, couleur, 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(texte, style = if (chiffre && !actif) chiffres.copy(fontSize = 15.sp, color = couleur, fontFeatureSettings = null) else txt.copy(fontSize = 15.sp, color = couleur, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Le grand bouton sous le pouce (« ＋ Nouveau fil »). */
@Composable
internal fun BoutonPouce(texte: String, onClick: () -> Unit) {
    Bouton(texte, onClick, Modifier.padding(horizontal = MARGE).padding(top = 12.dp, bottom = sousLePouce()).fillMaxWidth(), SorteBouton.PRINCIPAL, picto = "plus")
}

/**
 * Ce qui reste sous un bouton posé en bas de page. Dans un onglet du tableau, le bas de la page s'efface en fondu
 * (28 dp, [work.igor.theme.fonduBas]) : le bouton se tient au-dessus, entier et sa lueur avec lui.
 */
@Composable
internal fun sousLePouce(): Dp = if (LocalPageTableau.current) 32.dp else 10.dp

/** Deux boutons côte à côte (Annuler / Confirmer). */
@Composable
internal fun DeuxBoutons(gauche: String, onGauche: () -> Unit, droite: String, onDroite: () -> Unit, sorteDroite: SorteBouton = SorteBouton.PRINCIPAL, droiteActif: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(ECART)) {
        Bouton(gauche, onGauche, Modifier.weight(1f))
        Bouton(droite, onDroite, Modifier.weight(1f), sorteDroite, droiteActif)
    }
}

/** Le fond d'une feuille (croquis 175, `.feuille`, inchangé depuis le 172) : un dégradé sombre du haut vers le bas, opaque. */
internal val fondFeuille = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(work.igor.theme.Teintes.feuilleHaut, work.igor.theme.Teintes.feuilleBas))
/** La teinte moyenne d'une feuille, sous un bouton choisi posé dessus. */
internal val feuilleMilieu = Color(work.igor.commun.theme.ThemeIgor.MATIERE)

/** Une feuille qui monte du bas, sur un voile ; toucher le voile ferme. */
@Composable
internal fun Feuille(onFerme: () -> Unit, contenu: @Composable ColumnScope.() -> Unit) = work.igor.telephone.page205.ParDessus {
    Box(Modifier.fillMaxSize().background(work.igor.theme.Teintes.voile).clickable(remember { MutableInteractionSource() }, null, onClick = onFerme), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = READING).fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(fondFeuille)
                .drawBehind { drawRect(Color.White.copy(alpha = 0.12f), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) }
                .clickable(remember { MutableInteractionSource() }, null) {}.margeBas().auDessusDuClavier()
                .heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(start = MARGE, end = MARGE, top = 10.dp, bottom = 26.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.18f)))
            Spacer(Modifier.height(20.dp))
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
    EtiquetteCarte(t, Modifier.padding(top = 14.dp, bottom = 6.dp))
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
            Box(Modifier.fillMaxWidth().creux(12.dp)
                .border(1.dp, if (erreur) IgorColors.ambre else Color.Transparent, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 11.dp)) {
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
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).verre(12.dp)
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
    // Croquis 172 : rayon 22, marge 20, écart 10.
    Column(Modifier.padding(horizontal = MARGE, vertical = ECART / 2).fillMaxWidth().verre(RAYON)
        .let { if (bord != null) it.border(1.dp, bord, RoundedCornerShape(RAYON)) else it }
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(horizontal = 18.dp, vertical = 14.dp), content = contenu)
}

@Composable
internal fun Section(t: String, droite: String? = null, bas: Dp = work.igor.theme.Intertitre.BAS) {
    EtiquetteCarte(t, Modifier.padding(horizontal = MARGE).padding(top = work.igor.theme.Intertitre.HAUT, bottom = bas), droite = droite)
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
    Box(Modifier.fillMaxSize().fondDePage(), contentAlignment = Alignment.TopCenter) {
        val marges = if (LocalPageTableau.current) Modifier else Modifier.margeHaut().margeBas().auDessusDuClavier()
        Column(Modifier.widthIn(max = READING).fillMaxSize().then(marges), content = contenu)
    }
}
