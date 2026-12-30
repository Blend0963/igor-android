package work.igor.explorer.ecrans.ui

import work.igor.theme.couleurVivante
import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.gorgeSousLeDoigt
import work.igor.theme.piece
import androidx.compose.ui.graphics.TileMode
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.translate
import work.igor.explorer.ecrans.carte.RefletCarte
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.commun.theme.ThemeIgor
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.verre

// La tenue d'Explorer (croquis 175, planches E et F ; dispositions du croquis 172) : le verre posé sur la carte, les
// chiffres en Rubik, les puces, les tuiles, les boutons et les groupes de lignes (1 px du croquis = 1 dp).

/**
 * Le verre posé sur la carte (croquis 175, « e-v », « f-v », « e-nav ») : un verre FUMÉ translucide, le même de nuit et
 * de jour : « linear-gradient(160deg, blanc 15 %, blanc 4 %) » sur « rgba(27,27,27,.55) », posé sur le flou de la carte
 * ([refletCarte]) quand la carte en donne un ; sinon la carte se voit nette à travers.
 */
private val FumeVerre = Teinte.FUME

/** Le reflet du haut d'une plaque posée sur la carte (« inset 0 1px 0 », blanc à 26 %) : il suit les coins et s'éteint en descendant. */
private val RefletCarte = Color(0x42FFFFFF)

/**
 * Où trouver le reflet de la carte (RefletCarte : le flou derrière le verre) et où est la carte dans la fenêtre.
 * EcranExplorer le pose une fois ; sans lui, le verre se dessine sans flou.
 */
class PoseReflet(val reflet: State<RefletCarte?>) {
    /** Le coin haut gauche de la carte, en pixels dans la fenêtre. */
    var origine by mutableStateOf(Offset.Zero)
}

/** Le reflet de la carte pour ce qui flotte dessus ; rien : pas de flou. */
val LocalRefletCarte = staticCompositionLocalOf<PoseReflet?> { null }

/**
 * Le flou derrière un verre posé sur la carte (croquis 175 : « backdrop-filter: blur(18px) saturate(1.4) ») : la part
 * du reflet de la carte qui se trouve sous cet élément, agrandie (filtrage bilinéaire), bornée au rectangle de l'élément. À poser APRÈS la
 * découpe à la forme (coins arrondis) et AVANT le voile du verre. Sans reflet (carte sans flou, écran hors d'Explorer) : rien.
 */
fun Modifier.refletCarte(): Modifier = composed {
    val pose = LocalRefletCarte.current ?: return@composed this
    // Lue au dessin seulement : bouger le panneau ou changer de reflet redessine, sans recomposer.
    var position by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { position = it.positionInRoot() }.drawBehind {
        val r = pose.reflet.value ?: return@drawBehind
        val ici = position - pose.origine
        // Jamais hors de l'élément (une barre sans découpe ne doit pas repeindre tout l'écran).
        withTransform({
            clipRect()
            translate(-ici.x, -ici.y)
            scale(r.largeurPx.toFloat() / r.image.width, r.hauteurPx.toFloat() / r.image.height, Offset.Zero)
        }) { drawImage(r.image, filterQuality = FilterQuality.Low) }
    }
}

/**
 * Le fond d'un verre posé sur la carte : le flou de la carte derrière (s'il y en a un), puis le voile fumé.
 * [haut], [cotes], [bas] : l'épaisseur du filet de chaque bord (voir [fondVerreFume]).
 */
internal fun Modifier.fondDeVerre(haut: Dp = 0.dp, cotes: Dp = 0.dp, bas: Dp = cotes, fume: Color = FumeVerre): Modifier =
    refletCarte().drawBehind { fondVerreFume(haut.toPx(), cotes.toPx(), bas.toPx(), fume) }

/**
 * Le fond du verre fumé : le voile sombre, puis le dégradé blanc à 160° (vers le bas, un peu vers la droite).
 * Comme en CSS, le dégradé est celui du DEDANS du filet et se répète dessous : sous le filet du haut passe donc sa fin,
 * la plus sombre (et sous celui de gauche, son bord droit). C'est ce qui rend le filet du croquis si discret.
 */
internal fun DrawScope.fondVerreFume(haut: Float = 0f, cotes: Float = 0f, bas: Float = cotes, fume: Color = FumeVerre) {
    drawRect(fume)
    val l = size.width - 2 * cotes; val h = size.height - haut - bas
    if (l <= 0f || h <= 0f) return
    val dedans = Size(l, h)
    val voile = degradeEnBiais(160f, listOf(Color(0x26FFFFFF), Color(0x0AFFFFFF)), dedans)
    clipRect {
        for (i in -1..1) for (j in -1..1) {
            if ((i != 0 && cotes == 0f) || (j == -1 && haut == 0f) || (j == 1 && bas == 0f)) continue
            translate(cotes + i * l, haut + j * h) { drawRect(voile, size = dedans) }
        }
    }
}

/** Un dégradé en biais aux cotes de CSS (« linear-gradient(angle, …) ») : 180° va de haut en bas, 90° de gauche à droite. */
internal fun DrawScope.degradeEnBiais(angle: Float, couleurs: List<Color>, boite: Size = size): Brush {
    val a = Math.toRadians(angle.toDouble())
    val dx = kotlin.math.sin(a).toFloat(); val dy = -kotlin.math.cos(a).toFloat()
    val l = boite.width * kotlin.math.abs(dx) + boite.height * kotlin.math.abs(dy)
    val c = Offset(boite.width / 2, boite.height / 2)
    return Brush.linearGradient(couleurs, start = Offset(c.x - dx * l / 2, c.y - dy * l / 2), end = Offset(c.x + dx * l / 2, c.y + dy * l / 2))
}

/**
 * Un élément posé sur la carte (croquis 175) : le verre fumé, son filet (blanc à 22 % sur une carte de jour), un reflet
 * d'un trait en haut et une ombre portée vers le bas. L'ombre est dessinée sans flou, en dégradés, comme celles du socle (Ombres.kt).
 */
fun Modifier.verreCarte(forme: Shape): Modifier = verreCarte(forme, ombre = true)

/**
 * [ombre] : faux pour une plaque collée au bas de l'écran (bandeau du guidage, barre d'onglets) : son ombre ne se verrait
 * pas, et son filet ne court qu'en haut (« border-width:1px 0 0 »).
 */
fun Modifier.verreCarte(forme: Shape, ombre: Boolean): Modifier = composed {
    val filet = Couleurs.filetVerre
    val fume = LocalTeinte.current.fume
    // Un bouton posé sur la carte s'enfonce comme les autres : son ombre s'efface, il se creuse (croquis 176).
    val appui = remember { PartAppui() }
    this
        .then(if (!ombre) Modifier else Modifier.piece(appui).drawBehind { ombreDuVerre(forme, 1f - appui.part) })
        .clip(forme).then(if (ombre) Modifier.fondDeVerre(1.dp, 1.dp, fume = fume).drawBehind { if (appui.part > 0f) gorgeSousLeDoigt(rayonDe(forme), appui.part) }.border(1.dp, filet, forme) else Modifier.fondDeVerre(haut = 1.dp, fume = fume).drawBehind { refletDuHaut(forme, filet) })
        .drawWithContent {
            drawContent()
            // Deux lignes, comme le croquis : le filet, puis le reflet juste dessous.
            refletDuHaut(forme, RefletCarte, bord = 1.dp.toPx())
        }
}

/** Le rayon des coins d'une [forme] arrondie, en pixels (0 pour un rectangle). */
private fun DrawScope.rayonDe(forme: Shape): Float =
    (forme.createOutline(size, layoutDirection, this) as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f

/**
 * L'ombre du verre posé sur la carte : « 0 16px 30px -14px rgba(0,0,0,.7) », douce, rentrée sur les côtés. Comme en
 * CSS, elle ne passe pas SOUS la plaque (le verre est translucide : elle l'assombrirait) : la forme en est découpée.
 */
internal fun DrawScope.ombreDuVerre(forme: Shape, force: Float = 1f) {
    if (force <= 0f) return
    val trou = Path().apply { addOutline(forme.createOutline(size, layoutDirection, this@ombreDuVerre)) }
    clipPath(trou, ClipOp.Difference) {
        ombreEnDegrades(Color.Black.copy(alpha = 0.7f * force), 16.dp.toPx(), 30.dp.toPx(), -14.dp.toPx(), rayonDe(forme))
    }
}

/**
 * Le reflet du haut d'une plaque (« inset 0 1px 0 » en CSS) : un croissant d'1 dp qui suit l'arrondi du haut, à
 * l'intérieur du filet de [bord] (0 : pas de filet). Pour une forme qui n'est ni un rectangle ni un rectangle arrondi :
 * un trait en haut.
 */
internal fun DrawScope.refletDuHaut(forme: Shape, couleur: Color, bord: Float = 0f) {
    val un = 1.dp.toPx()
    val dedans = when (val o = forme.createOutline(size, layoutDirection, this)) {
        is Outline.Rectangle -> RoundRect(o.rect.deflate(bord), CornerRadius.Zero)
        is Outline.Rounded -> o.roundRect.let { r ->
            fun coin(c: CornerRadius) = CornerRadius((c.x - bord).coerceAtLeast(0f), (c.y - bord).coerceAtLeast(0f))
            RoundRect(r.left + bord, r.top + bord, r.right - bord, r.bottom - bord, coin(r.topLeftCornerRadius), coin(r.topRightCornerRadius), coin(r.bottomRightCornerRadius), coin(r.bottomLeftCornerRadius))
        }
        is Outline.Generic -> { drawRect(couleur, Offset(0f, bord), Size(size.width, un)); return }
    }
    val haut = Path().apply { addRoundRect(dedans) }
    val bas = Path().apply { addRoundRect(dedans.translate(Offset(0f, un))) }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, haut, bas), couleur)
}

/** Le dégradé du bouton plein, ambre (croquis 175) : du coin éclairé au coin à l'ombre. */
val AmbrePlein = listOf(Color(0xFFF0BD62), Color(0xFFC98F33))

/**
 * Le bouton plein ambre (croquis 175) : le relief de la matière, le dégradé en biais, et son halo ambre
 * (« 0 0 22px -4px rgba(226,169,74,.45) », sans flou : ombreEnDegrades).
 */
fun Modifier.plein(rayon: Dp): Modifier = plein(rayon, PartAppui())
private fun Modifier.plein(rayon: Dp, appui: PartAppui): Modifier = this
    // Croquis 176 : le bouton plein s'enfonce d'un seul tenant et sa lueur s'éteint un instant sous le doigt.
    .piece(appui) { enfoncee -> ombreEnDegrades(Color(0x73E2A94A).let { it.copy(alpha = it.alpha * work.igor.commun.theme.Mouvement.lueurSousLeDoigt(enfoncee)) }, 0f, 22.dp.toPx(), -4.dp.toPx(), rayon.toPx().coerceAtMost(size.minDimension / 2)) }
    .verre(rayon).drawBehind { drawRect(degradeEnBiais(145f, AmbrePlein)) }.creuxSousLeDoigt(rayon, appui, plein = true)

/** Le rouge d'« Arrêter » et de la vitesse au-dessus de la limite (« stop », « trop ») : de haut en bas. */
internal val RougeArret = listOf(Color(0xFFEF4049), Color(0xFFD42630))

/**
 * Un aplat rouge (croquis 175) : le dégradé vertical, son filet de 1 dp et un reflet d'un trait en haut, dedans ; pas de relief.
 * [ombre] : l'ombre du verre posé sur la carte (la case de la vitesse).
 */
fun Modifier.rougePlein(forme: Shape, ombre: Boolean = false): Modifier = this
    .then(if (!ombre) Modifier else Modifier.drawBehind { ombreDuVerre(forme) })
    .clip(forme)
    // Comme au croquis, le dégradé tient dans le filet transparent de 1 dp et se répète dessous : une ligne du rouge
    // sombre au bord haut, une du rouge clair au bord bas ; le reflet est à l'intérieur du filet.
    .drawBehind { val un = 1.dp.toPx(); drawRect(Brush.verticalGradient(RougeArret, startY = un, endY = size.height - un, tileMode = TileMode.Repeated)) }
    .drawWithContent {
        drawContent()
        refletDuHaut(forme, Color(0x4DFFFFFF), bord = 1.dp.toPx())
    }

/**
 * Une ligne de texte tenue dans [h] de haut (« line-height » du croquis), le texte centré dedans : la police a une ligne
 * naturelle plus haute. Les lignes de base suivent, pour l'alignement avec les voisins.
 */
fun Modifier.ligneDe(h: Dp): Modifier = layout { m, c ->
    val p = m.measure(c)
    val haut = minOf(h.roundToPx(), p.height)
    val dy = (haut - p.height) / 2
    val bases = buildMap<AlignmentLine, Int> {
        p[FirstBaseline].let { if (it != AlignmentLine.Unspecified) put(FirstBaseline, it + dy) }
        p[LastBaseline].let { if (it != AlignmentLine.Unspecified) put(LastBaseline, it + dy) }
    }
    layout(p.width, haut, bases) { p.place(0, dy) }
}

/**
 * La cible du toucher déborde de [v] au-dessus et au-dessous sans prendre de place : l'élément garde sa hauteur du
 * croquis dans la mise en page, et ses 48 dp (ou presque) sous le doigt. À poser AVANT « clickable ».
 */
fun Modifier.deborde(v: Dp): Modifier = layout { m, c ->
    // La place offerte est celle de la hauteur réduite : on rend au contenu ce qui déborde.
    val p = m.measure(if (c.hasBoundedHeight) c.copy(maxHeight = c.maxHeight + 2 * v.roundToPx()) else c)
    val d = v.roundToPx().coerceAtMost(p.height / 2)
    layout(p.width, p.height - 2 * d) { p.place(0, -d) }
}

/** Un chiffre (heure, distance, durée, prix) : Rubik, chiffres tabulaires (de même largeur) et lettres un peu serrées, comme le croquis. */
@Composable
fun Chiffres(
    t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier,
    poids: FontWeight = FontWeight.Normal, lignes: Int = 1,
) = Text(t, modifier, style = TextStyle(fontFamily = Lettres.rubik, color = couleur, fontSize = taille, fontWeight = poids,
    letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"), maxLines = lignes)

/** L'œil d'Igor au trait (« oeil » du croquis) : un anneau fin de [trait] et sa pupille de [pupille]. */
@Composable
fun OeilTrait(taille: Dp = 38.dp, modifier: Modifier = Modifier, trait: Dp = 2.5.dp, pupille: Dp = 13.dp) {
    Canvas(modifier.size(taille)) {
        val e = trait.toPx()
        drawCircle(Couleurs.rouge, radius = (size.minDimension - e) / 2, style = Stroke(e))
        drawCircle(Couleurs.rouge, radius = pupille.toPx() / 2)
    }
}

/** Ce que dit une puce : rien (neutre), choisie (pleine, claire), ou un état en couleur. */
enum class TonPuce { NEUTRE, CHOISIE, AMBRE, ROUGE, VERT, BLEU }

/** Une puce (« e-p ») : 30 dp, toute ronde, filet ; [petite] : 24 dp (dans un itinéraire, un trajet). */
@Composable
fun PuceEtat(
    texte: String, ton: TonPuce = TonPuce.NEUTRE, modifier: Modifier = Modifier, picto: String? = null, petite: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val forme = RoundedCornerShape(50)
    // D'un état à l'autre, en fondu.
    val encre = couleurVivante(when (ton) {
        TonPuce.NEUTRE -> Couleurs.pale; TonPuce.CHOISIE -> Color(0xFF141516); TonPuce.AMBRE -> Couleurs.ambre
        TonPuce.ROUGE -> Couleurs.rougePuce; TonPuce.VERT -> Couleurs.vert; TonPuce.BLEU -> Couleurs.bleu
    })
    val fond = couleurVivante(when (ton) {
        TonPuce.NEUTRE -> Couleurs.texte.copy(alpha = 0f); TonPuce.CHOISIE -> Couleurs.texte; TonPuce.AMBRE -> Couleurs.ambre.copy(alpha = 0.12f)
        TonPuce.ROUGE -> Couleurs.rouge.copy(alpha = 0.14f); TonPuce.VERT -> Couleurs.vert.copy(alpha = 0.13f); TonPuce.BLEU -> Couleurs.bleu.copy(alpha = 0.13f)
    })
    var m = modifier.height(if (petite) 24.dp else 30.dp).clip(forme).background(fond)
    if (ton == TonPuce.NEUTRE) m = m.border(1.dp, Teintes.lisere, forme)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    // Le filet (1 dp) compte dans la largeur, comme en CSS : 12 + 1.
    Row(m.padding(horizontal = if (petite) 10.dp else 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (picto != null) Picto(picto, encre, 15.dp)
        Texte(texte, encre, if (petite) 11.5.sp else 12.5.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

/** Le fond et le filet d'une tuile (« e-tu ») : du relief ; [choisie] : elle s'éclaire (ivoire à 12 % posé sur la feuille, filet à 34 %) et garde son relief ; [voile] : 9 % pour un itinéraire (« e-rt »). */
@Composable
fun Modifier.tuile(choisie: Boolean = false, rayon: Dp = 16.dp, voile: Float = 0.12f): Modifier {
    val forme = RoundedCornerShape(rayon)
    // Choisie, elle garde son relief (dehors seulement : elle est translucide) ; son filet est un peu plus sombre en haut.
    return if (choisie) reliefDehors(rayon).clip(forme).background(Couleurs.texte.copy(alpha = voile)).border(1.dp, Couleurs.texte.copy(alpha = 0.34f), forme)
        .drawWithContent {
            drawContent()
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val un = 1.dp.toPx()
            if (size.width > 2 * r) drawRect(Color.Black.copy(alpha = 0.105f), Offset(r, 0f), Size(size.width - 2 * r, un))
        }
    else verre(rayon, matiere = Couleurs.matiere)
}

/** Une tuile (« e-tu ») : un pictogramme au-dessus de son nom ; mode de trajet, catégorie, action d'une fiche. */
@Composable
fun Tuile(nom: String, picto: String, modifier: Modifier = Modifier, choisie: Boolean = false, hauteur: Dp = 58.dp, onClick: () -> Unit) {
    val c = if (choisie) Couleurs.texte else Couleurs.pale
    Column(
        modifier.height(hauteur).tuile(choisie).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom; selected = choisie },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Croquis 175 (« e-tu ») : le pictogramme à 6 dp du haut d'une tuile de 58, le mot 6,5 dp dessous.
        Picto(picto, c, 23.dp, Modifier.padding(top = (hauteur - 46.dp) / 2))
        Texte(nom, c, 12.5.sp, Modifier.padding(top = 6.5.dp), FontWeight.Medium, lignes = 1, hauteurLigne = 15.sp)
    }
}

/**
 * Un bouton (« e-b ») : 54 dp, tout rond, neutre et en relief ; [plein] : LE bouton de l'écran, en ambre (un seul par écran).
 * [detail] : une seconde ligne, plus petite (« 350 m · environ 1 min »).
 */
@Composable
fun Bouton(
    nom: String, modifier: Modifier = Modifier, picto: String? = null, plein: Boolean = false, detail: String? = null,
    hauteur: Dp = 54.dp, rayon: Dp = 27.dp, onClick: () -> Unit,
) {
    val forme = RoundedCornerShape(rayon)
    val encre = if (plein) Color(0xFF1A1408) else Couleurs.texte
    // Croquis 175 : le bouton neutre sort de la matière (relief) ; le bouton plein est un relief ambre, en dégradé.
    val fond = if (plein) Modifier.plein(rayon) else Modifier.verre(rayon, matiere = Couleurs.matiere)
    Row(
        modifier.height(hauteur).then(fond).clip(forme).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}.padding(horizontal = if (detail != null) 18.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (detail != null) Arrangement.spacedBy(14.dp) else Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (picto != null) Picto(picto, encre, if (detail != null) 22.dp else 20.dp)
        if (detail == null) Texte(nom, encre, 16.sp, poids = FontWeight.Medium, lignes = 1)
        else Column(Modifier.offset(y = (-1).dp)) {   // les deux lignes 1 dp plus haut, comme au croquis (« e-aller »)
            Texte(nom, encre, 16.5.sp, poids = FontWeight.Medium, lignes = 1)
            Texte(detail, encre.copy(alpha = 0.72f), 12.5.sp, lignes = 1)
        }
    }
}

/** Un groupe de lignes (« e-g ») : du verre, coins de 20, les lignes séparées d'un filet ([LigneGroupe]). */
@Composable
fun Groupe(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) =
    // Le filet de 1 dp compte dans la boîte (« box-sizing:border-box ») : il pousse les lignes.
    Column(modifier.fillMaxWidth().verre(20.dp, matiere = Couleurs.matiere).padding(horizontal = 14.dp, vertical = 1.dp)) { contenu() }

/** Une ligne d'un groupe (« e-l ») : 56 dp au moins, un filet au-dessus sauf pour la [premiere]. */
@Composable
fun LigneGroupe(premiere: Boolean, modifier: Modifier = Modifier, hauteur: Dp = 56.dp, contenu: @Composable RowScope.() -> Unit) {
    val filet = Teintes.lisere
    Row(
        modifier.fillMaxWidth().heightIn(min = hauteur)
            .drawBehind { if (!premiere) drawLine(filet, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) { contenu() }
}

/** Le nom et le détail d'une ligne (« q ») : 15 sp en demi-gras, 12,5 sp pâle ; [enClair] : le début du détail, en clair. */
@Composable
fun NomEtDetail(nom: String, detail: String?, modifier: Modifier = Modifier, couleurDetail: Color = Couleurs.pale, lignesDetail: Int = 1, enClair: String? = null) =
    Column(modifier) {
        Texte(nom, Couleurs.texte, 15.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 18.75.sp)
        if (!detail.isNullOrBlank()) {
            if (enClair != null && detail.startsWith(enClair)) Text(
                buildAnnotatedString { withStyle(SpanStyle(color = Couleurs.texte)) { append(enClair) }; append(detail.removePrefix(enClair)) },
                style = TextStyle(fontFamily = Barlow, color = couleurDetail, fontSize = 12.5.sp, lineHeight = 15.6.sp), maxLines = lignesDetail, overflow = TextOverflow.Ellipsis,
            ) else Texte(detail, couleurDetail, 12.5.sp, lignes = lignesDetail, hauteurLigne = 15.6.sp)
        }
    }

/**
 * Une mesure (« 350 m », « 34 min », « 1,4 km ») : le nombre en grand Rubik léger, l'unité en petit Barlow pâle
 * (croquis 172, « num » et son « small »). Un texte sans unité s'écrit tout en chiffres.
 */
@Composable
fun Mesure(t: String, taille: TextUnit, modifier: Modifier = Modifier, couleur: Color = Couleurs.texte, unite: TextUnit = 13.sp, poids: FontWeight = FontWeight.Light) {
    // « 1 h 05 » ne se coupe pas : seule une mesure simple (un nombre puis son unité) a son unité en petit.
    val coupe = t.indexOfFirst { it.isLetter() || it == '€' }.takeIf { it > 0 && t.substring(it).none { c -> c.isDigit() } }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Chiffres(if (coupe == null) t else t.substring(0, coupe).trimEnd(), couleur, taille, Modifier.alignByBaseline(), poids)
        if (coupe != null) Texte(" " + t.substring(coupe), Couleurs.pale, unite, Modifier.alignByBaseline(), lignes = 1)
    }
}
