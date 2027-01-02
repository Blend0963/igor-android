package work.igor.telephone.page205

import work.igor.theme.partGlissante
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min
import work.igor.telephone.Haptics
import work.igor.telephone.coeur.ombre
import work.igor.telephone.coeur.plein
import work.igor.theme.PartAppui
import work.igor.theme.creux
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.degradeEnBiais
import work.igor.theme.melange
import work.igor.theme.pastilleGlissante
import work.igor.theme.piece
import work.igor.theme.verre
import work.igor.theme.verreVivant

/*
 * ===== Les pièces du croquis 205 =====
 *
 * De quoi écrire une page sans rien redessiner (tout est en points du croquis, voir Mesures.kt) :
 *     Carte("Aujourd'hui") { Ligne(Traits205.agenda, "Dîner", "20:30", couleur = Tons.bleu) { … } }
 *     Grille(3) { Tuile(…) }                 trois tuiles de front (deux avec Grille(2))
 *     Pilules { Pilule("Séjour", …) }        des boutons ronds qui passent à la ligne
 *     Segments(listOf("Jour", "Mois"), 0) {} un choix parmi peu
 *     Curseur(part, couleur, onChange, onLache)
 *     Bascule(allume) {}                     un interrupteur
 *     GrandBouton("Armer l'alarme") {}       l'action de la page
 * Chaque pièce vibre comme partout dans Igor (l'appui du thème), sans rien demander.
 */

/** Une carte en relief ; [etiquette] : son titre, en petites capitales. */
@Composable
fun Carte(etiquette: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contenu: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().verre(36.u).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 28.u, vertical = 24.u)) {
        if (!etiquette.isNullOrBlank()) Etiquette(etiquette, Modifier.padding(bottom = 10.u))
        contenu()
    }
}

@Composable
fun Etiquette(texte: String, modifier: Modifier = Modifier) =
    Text(texte.uppercase(), style = mots(18, Tons.pale, FontWeight.Medium).let { it.copy(letterSpacing = it.fontSize * 0.18f) }, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** Une ligne d'une carte : son dessin teinté, un nom, un détail dessous, une valeur à droite ; [premiere] : sans filet au-dessus. */
@Composable
fun Ligne(
    trait: Trait205?, nom: String, detail: String? = null, valeur: String? = null, couleur: Color = Tons.gris, premiere: Boolean = true,
    onClick: (() -> Unit)? = null, droite: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (premiere) Modifier else Modifier.drawBehind { drawRect(Color.White.copy(alpha = 0.055f), size = Size(size.width, 1.dp.toPx())) })
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 88.u),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
    ) {
        if (trait != null) BoitePicto(trait, couleur)
        Column(Modifier.weight(1f)) {
            Text(nom, style = mots(27, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, style = mots(21, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
        }
        if (valeur != null) Text(valeur, style = chiffres(29, Tons.chiffre), maxLines = 1)
        droite?.invoke(this)
    }
}

/** Le dessin teinté au début d'une ligne. */
@Composable
internal fun BoitePicto(trait: Trait205, couleur: Color) =
    Box(Modifier.size(56.u).clip(RoundedCornerShape(18.u)).background(couleur.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) { Picto(trait, couleur, 32.u) }

/** Des pièces rangées par [colonnes], à largeur égale ; la dernière rangée garde la même largeur. */
@Composable
fun Grille(colonnes: Int, pieces: List<@Composable (Modifier) -> Unit>, ecart: Dp = 16.u) {
    Column(verticalArrangement = Arrangement.spacedBy(ecart)) {
        pieces.chunked(colonnes).forEach { rang ->
            Row(horizontalArrangement = Arrangement.spacedBy(ecart)) {
                rang.forEach { it(Modifier.weight(1f)) }
                repeat(colonnes - rang.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Une tuile : son dessin en haut à gauche, son nom et son détail en bas ; allumée ([couleur] non nulle), du verre teinté. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tuile(
    trait: Trait205, nom: String, detail: String, modifier: Modifier = Modifier, couleur: Color? = null, pale: Boolean = false, attente: Boolean = false,
    alerte: Boolean = false, muette: Boolean = false, onLong: (() -> Unit)? = null, onClick: () -> Unit,
) = Tuile(nom, detail, modifier, couleur, pale, attente, alerte, muette, onLong, onClick) { c -> Picto(trait, c, 32.u) }

/** La même tuile, avec un autre dessin que ceux du croquis ([dessin] reçoit la couleur à prendre). [muette] : le geste joue sa propre vibration. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tuile(
    nom: String, detail: String, modifier: Modifier = Modifier, couleur: Color? = null, pale: Boolean = false, attente: Boolean = false,
    alerte: Boolean = false, muette: Boolean = false, onLong: (() -> Unit)? = null, onClick: () -> Unit, sansGeste: Boolean = false, dessin: @Composable (Color) -> Unit,
) {
    val vue = LocalView.current
    Box(
        modifier.height(142.u).verreVivant(30.u, couleur).alpha(if (pale) .45f else if (attente) .85f else 1f)
            .semantics { contentDescription = nom; stateDescription = detail }
            .then(if (sansGeste) Modifier else Modifier.combinedClickable(
                interactionSource = null, indication = if (muette) work.igor.theme.AppuiIgor.Muet else work.igor.theme.AppuiIgor, role = Role.Button, onClick = onClick,
                hapticFeedbackEnabled = false, onLongClick = onLong?.let { f -> { Haptics.long(vue); f() } },
            )),
    ) {
        Box(Modifier.padding(20.u)) { dessin(couleur ?: Tons.clair) }
        if (alerte) Box(Modifier.align(Alignment.TopEnd).padding(24.u).size(13.u).clip(CircleShape).background(Tons.rouge))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.u, end = 10.u, bottom = 16.u)) {
            Text(nom, style = mots(25, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, style = mots(21, if (alerte) Tons.rouge else couleur ?: Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Des boutons côte à côte, qui passent à la ligne. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pilules(modifier: Modifier = Modifier, ecart: Number = 14, contenu: @Composable () -> Unit) =
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ecart.u), verticalArrangement = Arrangement.spacedBy(ecart.u)) { contenu() }

/** Ce que dit une pilule : un bouton ordinaire, l'action conseillée (l'or), un choix allumé (le bleu). */
enum class TonPilule { ORDINAIRE, FORT, CHOISI }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Pilule(texte: String, modifier: Modifier = Modifier, ton: TonPilule = TonPilule.ORDINAIRE, trait: Trait205? = null, actif: Boolean = true, hauteur: Number = 72, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val rayon = (hauteur.toFloat() / 2).u
    val vue = LocalView.current
    val encre = if (ton == TonPilule.FORT) Color(0xFF1A1408) else Tons.clair
    // Le choix s'allume et s'éteint en fondu, sur le relief ordinaire.
    val part = partGlissante(if (ton == TonPilule.CHOISI) 1f else 0f).value
    Row(
        modifier.height(hauteur.u).then(if (ton != TonPilule.FORT && part > 0f && part < 1f) Modifier.verre(rayon).choisi(rayon, Tons.bleu, part) else when (ton) {
            TonPilule.ORDINAIRE -> Modifier.verre(rayon)
            TonPilule.FORT -> Modifier.plein(rayon, Brush.verticalGradient(listOf(Color(0xFFF0BD63), Color(0xFFCF9434))))
            TonPilule.CHOISI -> Modifier.choisi(rayon, Tons.bleu)
        }).alpha(if (actif) 1f else .45f).semantics { if (ton == TonPilule.CHOISI) selected = true }
            .combinedClickable(enabled = actif, role = Role.Button, onLongClick = onLong?.let { f -> { Haptics.long(vue); f() } }, hapticFeedbackEnabled = false, onClick = onClick).padding(horizontal = 30.u),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.u, Alignment.CenterHorizontally),
    ) {
        if (trait != null) Picto(trait, encre, 28.u)
        Text(texte, style = mots(25, encre, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Un choix allumé : la couleur en dégradé, un filet, le reflet en moins. */
internal fun Modifier.choisi(rayon: Dp, couleur: Color, part: Float = 1f): Modifier {
    val appui = PartAppui(); val forme = RoundedCornerShape(rayon)
    return piece(appui).clip(forme).background(Brush.verticalGradient(listOf(couleur.copy(alpha = .42f * part), couleur.copy(alpha = .2f * part)))).creuxSousLeDoigt(rayon, appui).border(1.dp, couleur.copy(alpha = .5f * part), forme)
}

/** Un choix parmi peu, dans une gorge ; le choisi s'éclaire. */
@Composable
fun Segments(choix: List<String>, choisi: Int, modifier: Modifier = Modifier, hauteur: Number = 58, onChoix: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().creux(36.u).padding(7.u).then(if (choisi in choix.indices) Modifier.pastilleGlissante(choisi, choix.size, Color.White.copy(alpha = .1f), 29.u) else Modifier)) {
        choix.forEachIndexed { i, t ->
            Box(
                Modifier.weight(1f).height(hauteur.u).clip(RoundedCornerShape(29.u)).semantics { selected = i == choisi }.clickable(role = Role.Tab) { onChoix(i) },
                contentAlignment = Alignment.Center,
            ) { Text(t, style = mots(23, if (i == choisi) Tons.clair else Tons.pale, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** L'action de la page : un grand bouton d'or. */
@Composable
fun GrandBouton(texte: String, modifier: Modifier = Modifier, actif: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(104.u).alpha(if (actif) 1f else .45f).plein(52.u, Brush.verticalGradient(listOf(Color(0xFFF0BD63), Color(0xFFCF9434))))
            .clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
    ) { Text(texte, style = mots(34, Color(0xFF1A1408), FontWeight.Medium), maxLines = 1) }
}

/** Un interrupteur ([interrupteur] du thème : un coup au toucher, un autre à l'arrivée de la bille). */
@Composable
fun Bascule(allume: Boolean, modifier: Modifier = Modifier) {
    val part = work.igor.theme.partGlissante(if (allume) 1f else 0f)
    Box(modifier.width(78.u).height(44.u).creux(22.u).drawBehind {
        drawRect(Tons.ambre.copy(alpha = .4f * part.value))
        val r = size.height * 17f / 44f; val m = size.height / 2
        drawCircle(work.igor.theme.melange(Color(0xFFF0BD63), Color(0xFF8D877D), part.value), r, Offset(m + (size.width - 2 * m) * part.value, m))
    })
}

/**
 * Un curseur : une gorge, sa part remplie de la [couleur], son bouton d'ivoire. Le doigt qui glisse de côté le mène (celui
 * qui monte ou descend fait défiler la page) ; un toucher l'y pose. [onLache] : la valeur à envoyer, une seule fois.
 */
@Composable
fun Curseur(
    part: Float, couleur: Color, nom: String, modifier: Modifier = Modifier, hauteur: Number = 30, bouton: Number = 46, actif: Boolean = true,
    remplissage: Brush = Brush.horizontalGradient(listOf(couleur.copy(alpha = .35f), couleur)), onChange: (Float) -> Unit = {}, onLache: (Float) -> Unit,
) {
    var tenue by remember { mutableStateOf<Float?>(null) }
    val montree = (tenue ?: part).coerceIn(0f, 1f)
    val c = work.igor.theme.crans(montree)
    val change by rememberUpdatedState(onChange); val lache by rememberUpdatedState(onLache)
    val cote = bouton.u; val gorge = hauteur.u
    Box(
        // Dans la page, il ne compte que la hauteur de sa gorge (les écarts du croquis) ; le doigt en a 48 points.
        modifier.fillMaxWidth().layout { m, k -> val p = m.measure(k.copy(minHeight = 0, maxHeight = Constraints.Infinity)); val v = gorge.roundToPx(); layout(p.width, v) { p.place(0, (v - p.height) / 2) } }
            .height(maxOf(cote, 48.dp)).alpha(if (actif) 1f else .45f)
            .semantics {
                contentDescription = nom; progressBarRangeInfo = ProgressBarRangeInfo(montree, 0f..1f)
                if (actif) setProgress { v -> lache(v.coerceIn(0f, 1f)); true }
            }
            .then(if (!actif) Modifier else Modifier.pointerInput(Unit) {
                fun la(x: Float) = (x / size.width).coerceIn(0f, 1f)
                awaitEachGesture {
                    val bas = awaitFirstDown()
                    val g = awaitHorizontalTouchSlopOrCancellation(bas.id) { e, _ -> e.consume() }
                    if (g == null) {
                        // Levé sans glisser : posé là. Emmené par le défilement de la page : rien.
                        val fin = currentEvent.changes.firstOrNull { it.id == bas.id }
                        if (fin != null && !fin.pressed && !fin.isConsumed) { fin.consume(); c.touche(); change(la(fin.position.x)); lache(la(fin.position.x)) }
                        return@awaitEachGesture
                    }
                    tenue = la(g.position.x); c.glisse(tenue!!); change(tenue!!)
                    horizontalDrag(g.id) { e -> e.consume(); val v = la(e.position.x); tenue = v; c.glisse(v); change(v) }
                    tenue?.let { lache(it) }
                    tenue = null
                }
            }),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(hauteur.u).creux(hauteur.u / 2)) { Box(Modifier.fillMaxHeight().fillMaxWidth(montree).clip(RoundedCornerShape(hauteur.u / 2)).background(remplissage)) }
        Box(Modifier.fillMaxSize().drawBehind { boutonIvoire(Offset(size.width * montree, size.height / 2), cote.toPx() / 2) })
    }
}

/** Le bouton d'ivoire d'un curseur, avec son ombre. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.boutonIvoire(c: Offset, r: Float) {
    val o = r * 1.6f
    drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = .5f), .55f to Color.Black.copy(alpha = .38f), 1f to Color.Transparent, center = c + Offset(0f, r * .22f), radius = o), o, c + Offset(0f, r * .22f))
    drawCircle(Brush.linearGradient(listOf(Color(0xFFF4EFE6), Color(0xFFC9C3B8)), start = c - Offset(r * .57f, r * .82f), end = c + Offset(r * .57f, r * .82f)), r, c)
}

/** Une pièce ronde en relief ([fort] : la violette, pleine) : les boutons de la musique, le cadenas de l'alarme. */
@Composable
fun Rond(trait: Trait205, nom: String, taille: Number, modifier: Modifier = Modifier, fort: Boolean = false, couleur: Color? = null, picto: Number = 32, actif: Boolean = true, onClick: (() -> Unit)?) {
    val d = taille.u
    val fond = if (fort) Modifier.plein(d / 2, degradeEnBiais(145f, Color(0xFFD3BFF5), Color(0xFF9F7FE0)), Color(0x73B79CF0)) else Modifier.verre(d / 2)
    Box(
        modifier.size(d).alpha(if (actif) 1f else .45f).then(fond).semantics { contentDescription = nom }
            .then(if (onClick != null) Modifier.clickable(enabled = actif, role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Picto(trait, couleur ?: if (fort) Color(0xFF17111F) else Tons.clair, picto.u) }
}

/** Le verre des pièces qui flottent par-dessus une page (la barre du bas) : plein, son liseré, son ombre. */
internal fun Modifier.flottant(rayon: Dp): Modifier = flottant(rayon, listOf(Color(0xF73E3E3E), Color(0xF7292929)), 0.075f)
internal fun Modifier.flottant(rayon: Dp, fond: List<Color>, lisere: Float): Modifier {
    val forme = RoundedCornerShape(rayon)
    return ombre(Color.Black.copy(alpha = .7f), 9.dp, 18.dp, (-6).dp, rayon).clip(forme).background(Brush.verticalGradient(fond)).border(1.dp, Color.White.copy(alpha = lisere), forme)
}
