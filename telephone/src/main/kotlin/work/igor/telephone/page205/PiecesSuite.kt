package work.igor.telephone.page205

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.theme.creux
import work.igor.theme.degradeEnBiais
import work.igor.theme.verre

/*
 * Les pièces de la seconde moitié du croquis 205 (Santé, Agenda, Notes, Bourse, Météo…), en plus de celles de Pieces.kt :
 *     GrosChiffre("63", "bpm", "repos 51")     le grand nombre d'une page
 *     CarteFeuille { Phrase("Hier", "Courses") }   la grande carte de l'objet, et ses trois niveaux de texte
 *     CaseACocher, ChampCreux, Barres205, Jauge205, LigneTouche
 *     Discret(…), Souci(…), PageVide(…)        ce que le croquis ne montre pas : dit petit, sans changer la composition
 */

/** Le grand nombre d'une page (118 points), son [unite] pâle à côté, une phrase dessous. */
@Composable
fun GrosChiffre(nombre: String, unite: String = "", sous: String? = null, pale: Boolean = false, modifier: Modifier = Modifier, contenuSous: (@Composable () -> Unit)? = null) = Column(modifier) {
    val petit = 34.us
    Text(
        buildAnnotatedString {
            append(nombre)
            if (unite.isNotEmpty()) withStyle(SpanStyle(color = Tons.pale, fontSize = petit, letterSpacing = 0.us)) { append(" $unite") }
        },
        style = chiffres(118, Tons.clair, serre = -.04f, ligne = 1.05f), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        // L'interligne (1,05) est plus court que les chiffres : la ligne garde la hauteur du croquis, le reste déborde sans être coupé.
        modifier = Modifier.hauteurDe(124.u),
    )
    if (contenuSous != null) Box(Modifier.padding(top = 6.u)) { contenuSous() }
    else if (!sous.isNullOrBlank()) Text(sous, style = mots(28, if (pale) Tons.pale else Tons.clair), modifier = Modifier.padding(top = 6.u))
}

/** Prend exactement [h], son contenu centré, qui peut dépasser. */
internal fun Modifier.hauteurDe(h: Dp): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)); val v = h.roundToPx()
    layout(p.width, v) { p.place(0, (v - p.height) / 2) }
}

/** Les trois niveaux d'un objet écrit : quand ou d'où, ce que c'est, et ce qu'il y a à savoir. */
@Composable
fun Phrase(etat: String, titre: String, texte: String = "", modifier: Modifier = Modifier, lignes: Int = 6, etatCouleur: Color = Tons.pale) = Column(modifier) {
    Text(etat, style = mots(25, etatCouleur))
    Text(titre, style = mots(50, Tons.clair, FontWeight.Light, 1.15f), modifier = Modifier.padding(top = 10.u, bottom = 14.u), maxLines = lignes, overflow = TextOverflow.Ellipsis)
    if (texte.isNotBlank()) Text(texte, style = mots(26, Tons.chiffre, ligne = 1.42f), maxLines = 8, overflow = TextOverflow.Ellipsis)
}

/** La grande carte de l'objet. */
@Composable
fun CarteFeuille(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contenu: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().verre(44.u).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 36.u, vertical = 34.u), content = contenu)

/** Une case à cocher et son texte ; [fait] : verte, le texte barré. */
@Composable
fun CaseACocher(texte: String, fait: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.u).clickable(role = Role.Checkbox, onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
) {
    Box(Modifier.size(50.u).then(if (fait) Modifier.clip(RoundedCornerShape(17.u)).background(Tons.vert) else Modifier.caseCreuse(17.u)), contentAlignment = Alignment.Center) {
        if (fait) Picto(Traits205.coche, Color(0xFF10231A), 32.u)
    }
    Text(texte, style = mots(28, if (fait) Tons.eteint else Tons.clair).copy(textDecoration = if (fait) TextDecoration.LineThrough else null), modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/** Une petite cavité : sombre, l'ombre tombe du haut. */
@Composable
private fun Modifier.caseCreuse(rayon: Dp): Modifier = clip(RoundedCornerShape(rayon)).background(Color(0xFF1A1A1A)).drawBehind {
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .5f), 1f to Color.Transparent, endY = size.height * .2f), size = Size(size.width, size.height * .2f))
}

/** Un champ en creux ; [droite] : ce qui est à son bout (le micro). */
@Composable
fun ChampCreux(
    valeur: String, indication: String, modifier: Modifier = Modifier, hauteur: Number = 84, onEntree: (() -> Unit)? = null, droite: (@Composable RowScope.() -> Unit)? = null, onChange: (String) -> Unit,
) = Row(modifier.fillMaxWidth().height(hauteur.u).creux(hauteur.u / 2).padding(start = 36.u, end = if (droite == null) 36.u else 14.u), verticalAlignment = Alignment.CenterVertically) {
    BasicTextField(
        valeur, onChange, Modifier.weight(1f).semantics { contentDescription = indication }, singleLine = true, textStyle = mots(27, Tons.clair), cursorBrush = SolidColor(Tons.clair),
        keyboardOptions = KeyboardOptions(imeAction = if (onEntree != null) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions(onDone = { onEntree?.invoke() }),
        decorationBox = { champ -> Box(contentAlignment = Alignment.CenterStart) { if (valeur.isEmpty()) Text(indication, style = mots(27, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis); champ() } },
    )
    droite?.invoke(this)
}

/** Un dessin à toucher au bout d'un champ ou d'une ligne (la cible fait 64 points). */
@Composable
fun PictoTouche(trait: Trait205, nom: String, couleur: Color = Tons.clair, taille: Number = 32, actif: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.size(64.u).clip(RoundedCornerShape(32.u)).semantics { contentDescription = nom }.clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Picto(trait, couleur, taille.u) }

/** Des barres debout, hautes d'au plus [hauteur] ; [parts] de 0 à 1. Une barre nulle se dessine pâle, au ras. */
@Composable
fun Barres205(parts: List<Float>, couleur: Color, hauteur: Number, modifier: Modifier = Modifier, fondu: (Int) -> Boolean = { false }) = Canvas(modifier.fillMaxWidth().height(hauteur.u)) {
    if (parts.isEmpty()) return@Canvas
    val u = size.height / hauteur.toFloat()
    val ecart = minOf(6f * u, size.width / parts.size * .25f)
    val l = (size.width - ecart * (parts.size - 1)) / parts.size
    parts.forEachIndexed { i, p ->
        val h = maxOf(5f * u, p.coerceIn(0f, 1f) * size.height)
        drawRoundRect(couleur.copy(alpha = if (p <= 0f || fondu(i)) .2f else .85f), Offset(i * (l + ecart), size.height - h), Size(l, h), CornerRadius(minOf(6f * u, l / 2)))
    }
}

/**
 * Une jauge fine : la part de [de] à [a] remplie du [pinceau], sur un creux plat ; [pinceau] null : du bleu à l'ambre, d'un bout
 * à l'autre de la partie pleine (un jour, du plus frais au plus doux).
 */
@Composable
fun Jauge205(a: Float, pinceau: Brush?, modifier: Modifier = Modifier, de: Float = 0f, hauteur: Number = 14) = Canvas(modifier.fillMaxWidth().height(hauteur.u)) {
    val r = CornerRadius(size.height / 2)
    drawRoundRect(Color(0xFF171717), cornerRadius = r)
    val d = de.coerceIn(0f, 1f) * size.width; val f = a.coerceIn(0f, 1f) * size.width
    if (f > d) drawRoundRect(pinceau ?: Brush.horizontalGradient(listOf(Tons.bleu, Tons.ambre), d, f), Offset(d, 0f), Size(maxOf(f - d, size.height), size.height), r)
}
@Composable
fun Jauge205(a: Float, couleur: Color, modifier: Modifier = Modifier, hauteur: Number = 14) = Jauge205(a, SolidColor(couleur), modifier, hauteur = hauteur)

/** Un bloc teinté (un rendez-vous) : la [couleur] en biais, son titre, son détail. */
@Composable
fun BlocTeinte(titre: String, detail: String, couleur: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(24.u)).background(degradeEnBiais(145f, couleur.copy(alpha = .36f), couleur.copy(alpha = .16f)))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.u, vertical = 18.u),
) {
    Text(titre, style = mots(27, Tons.clair), maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (detail.isNotBlank()) Text(detail, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
}

/** Une ligne d'une carte qui répond aussi à l'appui long (le menu d'un fil, d'un rappel). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LigneTouche(trait: Trait205?, nom: String, detail: String? = null, valeur: String? = null, couleur: Color = Tons.gris, premiere: Boolean = true, detailCouleur: Color = Tons.pale,
                onLong: (() -> Unit)? = null, droite: (@Composable RowScope.() -> Unit)? = null, onClick: () -> Unit) {
    val vue = androidx.compose.ui.platform.LocalView.current
    Row(
        Modifier.fillMaxWidth().filetHaut(!premiere).combinedClickable(role = Role.Button, onLongClick = onLong?.let { f -> { work.igor.telephone.Haptics.long(vue); f() } }, hapticFeedbackEnabled = false, onClick = onClick).heightIn(min = 88.u),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
    ) {
        if (trait != null) CaseTrait(trait, couleur)
        Column(Modifier.weight(1f)) {
            Text(nom, style = mots(27, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = mots(21, detailCouleur), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
        }
        if (valeur != null) Text(valeur, style = chiffres(29, Tons.chiffre), maxLines = 1)
        droite?.invoke(this)
    }
}

/** Une ligne de texte libre, sans dessin : un fait, une phrase, sur plusieurs lignes. */
@Composable
fun LigneFait205(texte: String, detail: String, premiere: Boolean, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().filetHaut(!premiere).clickable(role = Role.Button, onClick = onClick).heightIn(min = 88.u).padding(vertical = 14.u), verticalArrangement = Arrangement.Center) {
        Text(texte, style = mots(26, Tons.clair, ligne = 1.3f), maxLines = 5, overflow = TextOverflow.Ellipsis)
        if (detail.isNotBlank()) Text(detail, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
    }

/** Une tuile qui dit sans commander : [valeur] et ce que c'est. */
@Composable
fun TuileMuette(trait: Trait205, valeur: String, quoi: String, modifier: Modifier = Modifier, couleur: Color = Tons.gris) = Box(modifier.height(142.u).verre(30.u)) {
    Box(Modifier.padding(20.u)) { Picto(trait, couleur, 32.u) }
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.u, end = 10.u, bottom = 16.u)) {
        Text(valeur, style = mots(25, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(quoi, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Plus large que la page de [de] de chaque côté, sans rien déplacer. */
internal fun Modifier.debord(de: Dp): Modifier = layout { m, c ->
    val d = de.roundToPx()
    val p = m.measure(c.copy(minWidth = c.minWidth + 2 * d, maxWidth = c.maxWidth + 2 * d))
    layout(p.width - 2 * d, p.height) { p.place(-d, 0) }
}

/** Le petit carré teinté d'une ligne et son dessin. */
@Composable
fun CaseTrait(trait: Trait205, couleur: Color) = Box(Modifier.size(56.u).clip(RoundedCornerShape(18.u)).background(couleur.copy(alpha = .13f)), contentAlignment = Alignment.Center) { Picto(trait, couleur, 32.u) }

/** Le filet entre deux lignes d'une carte. */
fun Modifier.filetHaut(oui: Boolean): Modifier = if (!oui) this else drawBehind { drawRect(Color.White.copy(alpha = .055f), size = Size(size.width, 1.dp.toPx())) }

/** Un mot discret, touchable ou non : ce que le croquis ne montre pas et que l'application sait faire. */
@Composable
fun Discret(texte: String, modifier: Modifier = Modifier, couleur: Color = Tons.pale, onClick: (() -> Unit)? = null) = Text(
    texte, style = mots(22, couleur), maxLines = 2, overflow = TextOverflow.Ellipsis,
    modifier = modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(18.u)).clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 12.u, vertical = 12.u),
)

/** Des mots discrets côte à côte, au milieu. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Discrets(contenu: @Composable () -> Unit) = androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { contenu() }

/** Ce qui ne va pas, et de quoi réessayer. */
@Composable
fun Souci(texte: String, onReessayer: (() -> Unit)?) = Column(verticalArrangement = Arrangement.spacedBy(20.u)) {
    Text(texte, style = mots(26, Tons.ambre, ligne = 1.42f))
    if (onReessayer != null) Pilule("Réessayer", onClick = onReessayer)
}

/** Rien à montrer : un œil éteint et une phrase, à la place de l'objet. */
@Composable
fun PageVide(titre: String, texte: String, modifier: Modifier = Modifier) = CarteFeuille(modifier) {
    OeilTrait(52.u, Tons.eteint)
    Text(titre, style = mots(50, Tons.clair, FontWeight.Light, 1.15f), modifier = Modifier.padding(top = 22.u, bottom = 14.u))
    Text(texte, style = mots(26, Tons.chiffre, ligne = 1.42f))
}

/** « ‹ titre › » : la période d'avant et d'après. */
@Composable
fun Voisins(titre: String, avant: String, apres: String, onAvant: (() -> Unit)?, onApres: (() -> Unit)?, modifier: Modifier = Modifier, taille: Number = 27, entre: Boolean = false, couleur: Color = Tons.clair) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (entre) FlecheVoisin(true, avant, onAvant)
        Text(titre, style = mots(taille, couleur), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (entre) Modifier.weight(1f) else Modifier.weight(1f, fill = false), textAlign = if (entre) androidx.compose.ui.text.style.TextAlign.Center else null)
        if (!entre) FlecheVoisin(true, avant, onAvant)
        FlecheVoisin(false, apres, onApres)
    }

@Composable
fun FlecheVoisin(gauche: Boolean, nom: String, onClick: (() -> Unit)?) = Box(
    Modifier.size(56.u).clip(RoundedCornerShape(28.u)).semantics { contentDescription = nom }.clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }, contentAlignment = Alignment.Center,
) { Picto(if (gauche) Traits205.chevronGauche else Traits205.chevron, if (onClick != null) Tons.pale else Tons.eteint.copy(alpha = .4f), 26.u) }
