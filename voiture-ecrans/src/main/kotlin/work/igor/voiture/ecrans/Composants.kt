package work.igor.voiture.ecrans

import work.igor.theme.billeQuiRoule
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.fondEcran
import work.igor.theme.fondIgor
import work.igor.theme.melange
import work.igor.theme.creux
import work.igor.commun.theme.Mouvement
import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.piece
import work.igor.theme.verre
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import work.igor.commun.theme.ThemeIgor
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * La DA d'Igor sur l'autoradio (croquis 57) : charbon chaud, Barlow, l'œil rouge. Les écrans sont dessinés aux cotes du
 * croquis 201 ([Planche], matières dans Matieres.kt) et mis à l'échelle de l'écran réel. Les pages que ce croquis ne montre
 * pas gardent les cotes et les pièces de ce fichier-ci, sur leur planche de 1024 × 600 ([CotesAnciennes]) : une cible y
 * fait 60, donc 48 dp au moins sur l'écran le plus serré.
 */

object Couleurs {
    // Le thème « verre et relief » (croquis 175) : toutes les valeurs viennent du socle (theme-ecrans, ThemeIgor).
    /** Le fond uni, là où un dégradé ne se pose pas ; l'écran entier porte `fondEcran(autoradio = true)`. */
    val fond = Teintes.fondAutoradio[1]
    val carte = Teintes.verreBas
    val carte2 = Teintes.verreHaut
    /** Le liseré, en valeur opaque (blanc à 7,5 % sur le verre). */
    val trait = melange(Color.White, Teintes.verreHaut, 0.075f)
    val texte = Teintes.texte
    val pale = Teintes.pale
    val sourd = Teintes.sourd
    val rouge = Teintes.rouge
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val violet = Teintes.violet
    /** La trace : la sarcelle du thème. */
    val cyan = Teintes.sarcelle
    val voile = Teintes.voile

    /** « color-mix(k p %, carte2) » du croquis : une tuile allumée. */
    fun teinte(k: Color, part: Float = 0.17f) = Color(
        red = k.red * part + carte2.red * (1 - part), green = k.green * part + carte2.green * (1 - part),
        blue = k.blue * part + carte2.blue * (1 - part), alpha = 1f,
    )

    fun de(n: Niveau): Color = when (n) {
        Niveau.Ok -> vert
        Niveau.Surveiller -> ambre
        Niveau.Alerte -> rouge
        Niveau.Inconnu -> pale
    }
}

val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light), Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium), Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

/** La hauteur (et la largeur) d'une cible tactile aux anciennes cotes ([CotesAnciennes]) : 48 dp au moins une fois mise à l'échelle. */
val CIBLE = 60.dp
private const val ANCIENNE_LARGEUR = 1024f
private const val ANCIENNE_HAUTEUR = 600f

/** L'échelle des anciennes cotes (la planche de 1024 × 600) sur un écran de cette taille (en dp). */
fun echelleAncienne(largeurDp: Float, hauteurDp: Float): Float = minOf(largeurDp / ANCIENNE_LARGEUR, hauteurDp / ANCIENNE_HAUTEUR)

/**
 * Met le contenu à l'échelle de l'écran : dedans, les points sont ceux du croquis 201 (1280 × 720, ou 1190 × 698 sur un écran
 * de 1024 × 600), et le texte ne suit pas la taille de police d'Android. Une pièce plus petite que 48 points réels se touche
 * quand même à 48 autour d'elle ([touche]).
 */
@Composable
fun Planche(contenu: @Composable () -> Unit) {
    // La lueur vivante du fond (croquis 177 et 201) : posée une fois ici, derrière tout l'écran.
    work.igor.theme.FondVivant {
        BoxWithConstraints(Modifier.fillMaxSize().fondIgor(autoradio = true)) {
            val d = LocalDensity.current
            val echelle = work.igor.theme.PlancheAutoradio.echelle(maxWidth.value, maxHeight.value)
            val ancienne = Density(d.density * echelleAncienne(maxWidth.value, maxHeight.value), 1f)
            val vues = androidx.compose.ui.platform.LocalViewConfiguration.current
            val touchers = remember(vues, echelle) { TouchersPlanche(vues, 48.dp / echelle) }
            // Le toucher d'Igor (un léger éclaircissement arrondi) au lieu du voile noir par défaut de Compose.
            CompositionLocalProvider(
                LocalDensity provides Density(d.density * echelle, 1f), LocalDensiteAncienne provides ancienne, LocalIndication provides ToucherIgor,
                androidx.compose.ui.platform.LocalViewConfiguration provides touchers,
            ) { Box(Modifier.fillMaxSize()) { contenu() } }
        }
    }
}

/** Les réglages du toucher d'Android, la cible la plus petite étant donnée en points de la planche. */
private class TouchersPlanche(vues: androidx.compose.ui.platform.ViewConfiguration, private val cote: Dp) : androidx.compose.ui.platform.ViewConfiguration by vues {
    override val minimumTouchTargetSize: androidx.compose.ui.unit.DpSize get() = androidx.compose.ui.unit.DpSize(cote, cote)
}

@Composable
fun Texte(
    t: String, taille: Int = 15, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, centre: Boolean = false,
) {
    Text(t, modifier, maxLines = lignes, overflow = TextOverflow.Ellipsis, style = styleTexte(taille, couleur, poids, centre))
}

/** Le style de [Texte], pour qui doit mesurer un texte avant de le poser. */
fun styleTexte(taille: Int = 15, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Normal, centre: Boolean = false) = TextStyle(
    color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Barlow,
    lineHeight = (taille * 1.25f).sp, textAlign = if (centre) TextAlign.Center else TextAlign.Start, lineHeightStyle = INTERLIGNE_CSS,
)

/** L'interligne posé comme en CSS : ce qui dépasse de la hauteur de la police se partage également dessus et dessous. */
val INTERLIGNE_CSS = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Un grand chiffre et son unité, posés sur la même ligne de base. */
@Composable
fun Grand(valeur: String, unite: String, taille: Int = 44, couleur: Color = Couleurs.texte, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Chiffre(valeur, taille, couleur, modifier = Modifier.alignByBaseline())
        if (unite.isNotEmpty()) {
            Text(unite, Modifier.alignByBaseline().padding(start = 6.dp), maxLines = 1, style = TextStyle(color = Couleurs.pale, fontSize = (if (taille >= 44) 16 else 14).sp, fontFamily = Barlow))
        }
    }
}

/**
 * Le style d'un chiffre (« .num » du croquis 172) : Rubik léger, serré de 2 %. [tabulaire] : chiffres de même largeur
 * (« tnum »), que le croquis 175 ne met que sur « .num », « .d-v » et l'heure ; ailleurs, la largeur naturelle.
 */
fun styleChiffre(taille: Int, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Light, tabulaire: Boolean = true) = TextStyle(
    color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Lettres.rubik, lineHeight = taille.sp,
    letterSpacing = (-0.02f * taille).sp, fontFeatureSettings = if (tabulaire) "tnum" else null,
)

/**
 * Un chiffre seul, en Rubik ([styleChiffre]), dans la boîte que lui donne le croquis : haute de [interligne] fois sa
 * taille (« line-height » : 1 pour un « .num », 0,86 pour la vitesse), la ligne de base là où le navigateur la pose
 * (Rubik : jambage haut 0,935, bas 0,25). Sans cela Compose réserve toute la hauteur de la police (1,185) et les
 * chiffres descendent de plusieurs points par rapport au croquis.
 */
@Composable
fun Chiffre(
    t: String, taille: Int, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Light, modifier: Modifier = Modifier,
    interligne: Float = 1f, serre: Float = -0.02f, tabulaire: Boolean = true,
) = Chiffre(androidx.compose.ui.text.AnnotatedString(t), taille, couleur, poids, modifier, interligne, serre, tabulaire)

/** Le même, pour un chiffre et sa suite plus petite d'un seul trait (« 4/4 » : une seule ligne de texte, comme dans la page). */
@Composable
fun Chiffre(
    t: androidx.compose.ui.text.AnnotatedString, taille: Int, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Light,
    modifier: Modifier = Modifier, interligne: Float = 1f, serre: Float = -0.02f, tabulaire: Boolean = true,
) {
    val style = styleChiffre(taille, couleur, poids, tabulaire).copy(letterSpacing = (serre * taille).sp)
    // La largeur du navigateur : les avances des glyphes, plus l'espacement après CHAQUE caractère. Android, selon sa
    // version, ne l'applique pas aux deux bouts de la ligne, et Compose arrondit par excès : l'unité posée à côté du
    // chiffre partait de 2 à 3 dp trop à droite.
    val mesureur = androidx.compose.ui.text.rememberTextMeasurer()
    val naturelle = remember(t, style) { mesureur.measure(t, style.copy(letterSpacing = 0.sp), softWrap = false, maxLines = 1).multiParagraph.maxIntrinsicWidth }
    val serres = t.length - t.spanStyles.filter { it.item.letterSpacing.isSp }.sumOf { it.end - it.start }
    androidx.compose.ui.layout.Layout(content = { Text(t, maxLines = 1, softWrap = false, style = style) }, modifier = modifier) { mesurables, c ->
        val p = mesurables.first().measure(androidx.compose.ui.unit.Constraints())
        val large = kotlin.math.round(naturelle + serres * serre * taille.sp.toPx()).toInt().coerceAtLeast(0)
        val em = taille.sp.toPx()
        val haut = (em * interligne).toInt()
        val base = (em * (interligne / 2f + 0.3425f)).toInt()
        val dessus = p[androidx.compose.ui.layout.FirstBaseline].let { if (it == androidx.compose.ui.layout.AlignmentLine.Unspecified) (em * 0.935f).toInt() else it }
        layout(large, haut, mapOf(androidx.compose.ui.layout.FirstBaseline to base, androidx.compose.ui.layout.LastBaseline to base)) { p.place(0, base - dessus) }
    }
}

/** Une étiquette (« .c-eb » du croquis 172) : petites capitales espacées de 15 %, en gris. */
@Composable
fun Etiquette(t: String, couleur: Color = Couleurs.pale, modifier: Modifier = Modifier) {
    Text(t.uppercase(), modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = styleEtiquette(couleur))
}

fun styleEtiquette(couleur: Color = Couleurs.pale, taille: Float = 11.5f) = TextStyle(
    color = couleur, fontSize = taille.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = (taille * 0.15f).sp, lineHeight = (taille * 1.2f).sp,
    lineHeightStyle = INTERLIGNE_CSS,
)

/** L'œil d'Igor : l'anneau rouge et sa pupille (anneau 36/256, pupille 46/256). */
@Composable
fun Oeil(taille: Dp = 26.dp, modifier: Modifier = Modifier, couleur: Color = Couleurs.rouge, anneau: Dp? = null, pupille: Dp? = null) {
    // « .c-oe » : un anneau d'épaisseur [anneau] en dedans du cercle, une pupille de diamètre [pupille] (28 : 3,5 et 10).
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        val e = anneau?.toPx() ?: (s * 36f / 256f)
        drawCircle(couleur, radius = if (anneau != null) (s - e) / 2 else s * 105f / 256f, style = Stroke(e))
        drawCircle(couleur, radius = pupille?.let { it.toPx() / 2 } ?: (s * 46f / 256f))
    }
}

@Composable
fun Picto(i: Icone, couleur: Color = Couleurs.pale, taille: Dp = 22.dp, modifier: Modifier = Modifier, trait: Float = IconesTrait.LARGEUR) {
    PictoDeTrace(i.trace, couleur, taille, modifier, trait)
}

/** Le pictogramme d'application que dessine un tracé plein d'origine (pour retrouver son dessin au trait). */
private val NOM_DU_TRACE: Map<String, String> by lazy {
    val r = work.igor.voiture.ecrans.route.TracesRoute
    // Deux pictogrammes peuvent partager un tracé plein (la flèche de la navigation) : celui qui a un dessin au trait gagne.
    (Icone.entries.map { it.trace to it.name } + listOf(
        r.CHERCHER to "Route.CHERCHER", r.MAISON to "Route.MAISON", r.POMPE to "Route.POMPE", r.ETAPE to "Route.ETAPE", r.ROUTE to "Route.ROUTE",
        r.VOIX to "Route.VOIX", r.STOP to "Route.STOP", r.MICRO to "Route.MICRO", r.EFFACER to "Route.EFFACER", r.PLUIE to "Route.PLUIE",
    ) + work.igor.voiture.ecrans.igor.TraceIgor.entries.map { it.trace to "Igor." + it.name }).sortedBy { it.second in IconesTrait.TRACES }.toMap()
}

/**
 * Un pictogramme d'un tracé 24 × 24. Si ce tracé est celui d'un pictogramme dont le croquis 172 donne le dessin au trait
 * ([IconesTrait]), c'est ce dessin qui est peint (bouts ronds ; [trait] : 1,9, 1,6 sur les tuiles « Plus », 1,5 sur les
 * grandes tuiles des Réglages, 2,1 pour un chevron, comme au croquis 175) ; sinon le tracé plein, tel quel.
 */
@Composable
fun PictoDeTrace(trace: String, couleur: Color, taille: Dp, modifier: Modifier = Modifier, trait: Float = IconesTrait.LARGEUR) {
    val auTrait = remember(trace) { NOM_DU_TRACE[trace]?.let { IconesTrait.TRACES[it] } }
    val chemin = remember(trace) { PathParser().parsePathString(auTrait?.trait?.ifEmpty { "M0 0" } ?: trace).toPath() }
    val plein = remember(trace) { auTrait?.plein?.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (auTrait == null) drawPath(chemin, couleur)
            else {
                drawPath(chemin, couleur, style = androidx.compose.ui.graphics.drawscope.Stroke(trait, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                if (plein != null) drawPath(plein, couleur)
            }
        }
    }
}

/** Une cible tactile : un bouton pour TalkBack, au moins [CIBLE] de côté ; touchée, elle s'enfonce ([ToucherIgor]). */
fun Modifier.cible(nom: String, actif: Boolean = true, onClick: () -> Unit): Modifier =
    this.defaultMinSize(minWidth = CIBLE, minHeight = CIBLE)
        .clickable(interactionSource = null, indication = ToucherIgor, enabled = actif, onClickLabel = nom, role = Role.Button, onClick = onClick)

/** Le rayon d'une carte et la marge de l'écran (croquis 172 : 18 et 12, 10 entre deux cartes). */
val RAYON_CARTE = 18.dp
val MARGE_ECRAN = 12.dp
val ECART_CARTES = 10.dp

/** Une carte : le fond d'un bloc. */
@Composable
fun Carte(modifier: Modifier = Modifier, bord: Color? = null, pointille: Boolean = false, haut: Dp = 14.dp, bas: Dp = 14.dp, contenu: @Composable ColumnScope.() -> Unit) {
    // Croquis 175 : un relief ; une carte à l'état coloré ([bord] plein) devient du verre teinté ; le pointillé reste un trait.
    var m = if (bord != null && !pointille) modifier.verre(RAYON_CARTE, allume = bord.copy(alpha = 1f)) else modifier.relief(RAYON_CARTE)
    if (bord != null && pointille) {
        m = m.drawBehind {
            drawRoundRect(bord, cornerRadius = CornerRadius(RAYON_CARTE.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        }
    }
    // « .c-k », « .d-k » : une bordure d'un point (transparente), puis 14 en haut et en bas, 16 sur les côtés.
    Column(m.padding(start = 17.dp, end = 17.dp, top = haut + 1.dp, bottom = bas + 1.dp), content = contenu)
}

/** Le titre d'une carte, et ce qu'on dit à sa droite. */
@Composable
fun Titre(t: String, droite: String = "", couleurDroite: Color = Couleurs.pale, modifier: Modifier = Modifier, bas: Dp = 6.dp) {
    // Le titre et sa droite sont posés un point plus bas que le milieu de la rangée, comme au croquis 175 (sans rien déplacer dessous).
    Row(modifier.fillMaxWidth().padding(bottom = bas).offset(y = 1.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Etiquette(t, modifier = Modifier.weight(1f, fill = false))
        // « .c-eb .d » : 13,5 en Barlow, serré de 1 %, sur une ligne de 17.
        if (droite.isNotEmpty()) Text(droite, Modifier.padding(start = 8.dp), maxLines = 1, softWrap = false, style = TextStyle(color = couleurDroite, fontSize = 13.5.sp, fontFamily = Barlow, letterSpacing = 0.135.sp, lineHeight = 17.sp))
    }
}

/** Une tuile : pictogramme, nom, détail. [k] : allumée dans cette couleur. [centre] : tout au milieu. */
@Composable
fun Tuile(
    nom: String, modifier: Modifier = Modifier, icone: Icone? = null, detail: String = "", k: Color? = null, centre: Boolean = false,
    oeil: Boolean = false, enLigne: Boolean = false, actif: Boolean = true, onClick: (() -> Unit)? = null,
) {
    var m = modifier.verre(14.dp, allume = k)
    if (onClick != null) m = m.cible(nom, actif, onClick)
    val couleurPicto = k ?: Couleurs.pale
    val couleurNom = if (actif) Couleurs.texte else Couleurs.sourd
    when {
        enLigne -> Row(m.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icone != null) Picto(icone, couleurPicto, 22.dp, Modifier.padding(end = 8.dp))
            Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1)
        }
        centre -> Column(m.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            if (oeil) Oeil(26.dp) else if (icone != null) Picto(icone, couleurPicto, 26.dp)
            Spacer(Modifier.height(6.dp))
            Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1, centre = true)
            if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 2, centre = true)
        }
        else -> Column(m.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            if (oeil) Oeil(22.dp) else if (icone != null) Picto(icone, couleurPicto, 22.dp)
            Column {
                Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1)
                if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 2)
            }
        }
    }
}

/** Le rayon d'un bouton (« .c-b » du croquis 172) et l'encre posée sur l'ambre plein. */
val RAYON_BOUTON = 16.dp
val HAUTEUR_BOUTON = 64.dp
val ENCRE_AMBRE = Color(0xFF1A1408)

/** La part d'une ombre gaussienne encore présente à la distance [d] de son bord (écart-type [sigma]) : 1 dedans, 0,5 au bord, 0 loin. */
private fun partOmbre(d: Float, sigma: Float): Float {
    val x = d / (sigma * 1.41421356f); val ax = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * ax)
    val erf = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * kotlin.math.exp(-ax * ax)
    return 0.5f * (1f - if (x >= 0f) erf else -erf)
}

/**
 * Une ombre CSS (« dx dy flou étalement ») dessinée sans flou, au même dessin que le socle (`ombrePortee` de
 * `theme-ecrans`) : des dégradés (quatre bords, quatre coins, un cœur plein) qui suivent une cloche de Gauss d'écart-type
 * flou / 2 ; chaque point n'est peint qu'une fois, à son alpha entier (l'ombre claire du relief se voit donc).
 * [etalement] négatif : l'ombre part d'une forme rentrée d'autant.
 */
fun DrawScope.ombreCss(c: Color, rayon: Float, dx: Float = 0f, dy: Float = 0f, flou: Float, etalement: Float = 0f) {
    val retrait = -etalement
    val x0 = kotlin.math.round(dx + retrait); val y0 = kotlin.math.round(dy + retrait)
    val x1 = kotlin.math.round(dx + size.width - retrait); val y1 = kotlin.math.round(dy + size.height - retrait)
    if (x1 <= x0 || y1 <= y0) return
    val demi = minOf(x1 - x0, y1 - y0) / 2f
    val f = kotlin.math.round(flou.coerceAtLeast(1f))
    val sigma = f / 2
    val m = kotlin.math.floor(maxOf(rayon - retrait, f).coerceAtMost(demi)).coerceAtLeast(0f)
    fun plein(demiCote: Float) = 1f - 2f * partOmbre(demiCote, sigma)
    val force = c.alpha * plein((x1 - x0) / 2f) * plein((y1 - y0) / 2f)
    val n = 18
    val arrets = Array(n + 1) { i ->
        val d = -m + (m + f) * i / n
        (i.toFloat() / n) to c.copy(alpha = if (i == n) 0f else (force * partOmbre(d, sigma)).coerceIn(0f, 1f))
    }
    val ix0 = x0 + m; val iy0 = y0 + m; val ix1 = x1 - m; val iy1 = y1 - m
    val t = m + f
    if (ix1 > ix0 && iy1 > iy0) drawRect(arrets[0].second, Offset(ix0, iy0), Size(ix1 - ix0, iy1 - iy0))
    if (ix1 > ix0) {
        drawRect(Brush.verticalGradient(*arrets, startY = iy0, endY = iy0 - t), Offset(ix0, iy0 - t), Size(ix1 - ix0, t))
        drawRect(Brush.verticalGradient(*arrets, startY = iy1, endY = iy1 + t), Offset(ix0, iy1), Size(ix1 - ix0, t))
    }
    if (iy1 > iy0) {
        drawRect(Brush.horizontalGradient(*arrets, startX = ix0, endX = ix0 - t), Offset(ix0 - t, iy0), Size(t, iy1 - iy0))
        drawRect(Brush.horizontalGradient(*arrets, startX = ix1, endX = ix1 + t), Offset(ix1, iy0), Size(t, iy1 - iy0))
    }
    for ((cx, gx) in listOf(ix0 to ix0 - t, ix1 to ix1)) for ((cy, gy) in listOf(iy0 to iy0 - t, iy1 to iy1))
        drawRect(Brush.radialGradient(*arrets, center = Offset(cx, cy), radius = t), Offset(gx, gy), Size(t, t))
}

/** Le contour arrondi d'une pièce, décalé de [dy] et rentré de [rentre]. */
internal fun DrawScope.contourArrondi(rayon: Float, dy: Float = 0f, rentre: Float = 0f): Path = Path().apply {
    addRoundRect(RoundRect(rentre, dy + rentre, size.width - rentre, dy + size.height - rentre, CornerRadius((rayon - rentre).coerceAtLeast(0f))))
}

/** Le reflet d'un trait sous le bord du haut (« inset 0 1px 0 » du croquis) : un croissant qui suit les deux arrondis. */
fun Modifier.refletHaut(rayon: Dp, c: Color): Modifier = drawWithContent {
    drawContent()
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    clipPath(contourArrondi(r, dy = 1.dp.toPx()), ClipOp.Difference) { drawPath(contourArrondi(r), c) }
}

/** Un dégradé à l'angle CSS [degres] (0 : vers le haut, 90 : vers la droite), aux cotes de « linear-gradient ». */
fun degradeCss(degres: Float, couleurs: List<Color>): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val a = Math.toRadians(degres.toDouble())
        val vx = kotlin.math.sin(a).toFloat(); val vy = -kotlin.math.cos(a).toFloat()
        val demi = (kotlin.math.abs(vx) * size.width + kotlin.math.abs(vy) * size.height) / 2
        val c = Offset(size.width / 2, size.height / 2)
        return LinearGradientShader(Offset(c.x - vx * demi, c.y - vy * demi), Offset(c.x + vx * demi, c.y + vy * demi), couleurs)
    }
}

/** Un halo elliptique CSS (« radial-gradient(rx% ry% at cx% cy%, … ) ») : [arrets] de 0 à 1 le long des rayons. */
fun DrawScope.haloCss(rx: Float, ry: Float, cx: Float, cy: Float, vararg arrets: Pair<Float, Color>) {
    val r = size.width * rx; val h = size.height * ry
    val centre = Offset(size.width * cx, size.height * cy)
    if (r <= 0f || h <= 0f) return
    // L'ellipse : un cercle de rayon r, aplati autour de son centre ; le rectangle peint est étiré d'autant dans l'autre sens.
    scale(1f, h / r, pivot = centre) {
        val k = r / h
        drawRect(Brush.radialGradient(*arrets, center = centre, radius = r), topLeft = Offset(0f, centre.y - centre.y * k), size = Size(size.width, size.height * k))
    }
}

/** Le relief du croquis 175 (`--bosse` à 145°, `--relief` : 6 6 14 sombre, −5 −5 12 clair ; [doux] : `--relief-doux`, 4 4 9 et −3 −3 8). */
val BOSSE = listOf(Teintes.verreHaut, Teintes.verreBas)
private val OMBRE_RELIEF = Color(ThemeIgor.OMBRE)
private val LUMIERE_RELIEF = Color(ThemeIgor.LUMIERE)

fun DrawScope.ombresRelief(rayon: Float, doux: Boolean = false, force: Float = 1f) {
    if (force <= 0f) return
    fun Color.a() = if (force == 1f) this else copy(alpha = alpha * force)
    if (doux) {
        ombreCss(OMBRE_RELIEF.a(), rayon, 4.dp.toPx(), 4.dp.toPx(), 9.dp.toPx())
        ombreCss(LUMIERE_RELIEF.a(), rayon, -3.dp.toPx(), -3.dp.toPx(), 8.dp.toPx())
    } else {
        ombreCss(OMBRE_RELIEF.a(), rayon, 6.dp.toPx(), 6.dp.toPx(), 14.dp.toPx())
        ombreCss(LUMIERE_RELIEF.a(), rayon, -5.dp.toPx(), -5.dp.toPx(), 12.dp.toPx())
    }
}

/**
 * Un fond CSS sous une bordure d'un point (« background » et « border: 1px solid … » du croquis) : le dégradé est calé sur
 * l'intérieur de la bordure et se répète dessous, comme dans le navigateur. Le bord du haut et de gauche prend donc la
 * fin du dégradé, celui du bas et de droite son début : le fin liseré qui cerne chaque pièce du croquis.
 */
fun DrawScope.fondSousBordure(pinceau: Brush, rayon: Float) {
    val b = 1.dp.toPx()
    val l = size.width - 2 * b; val h = size.height - 2 * b
    if (l <= 0f || h <= 0f) { drawRect(pinceau); return }
    translate(b, b) { drawRect(pinceau, size = Size(l, h)) }
    clipPath(contourArrondi(rayon, rentre = b), ClipOp.Difference) {
        for (i in -1..1) for (j in -1..1) if (i != 0 || j != 0) translate(b + i * l, b + j * h) { drawRect(pinceau, size = Size(l, h)) }
    }
}

/**
 * Une pièce en relief aux cotes exactes du croquis 175, quelle que soit sa taille : les deux ombres ([doux] : les
 * courtes), le dégradé à 145°, et le [filet] d'un point posé dessus (« border » du croquis ; null : sans filet).
 */
fun Modifier.relief(
    rayon: Dp = RAYON_CARTE, doux: Boolean = false, filet: Color? = null, fond: Brush? = null,
    /** Un fond translucide : comme en CSS, les ombres ne passent pas sous la pièce (elles se verraient à travers). */
    translucide: Boolean = false,
    /** Un bouton plein : sa [lueur] s'éteint sous le doigt, sa couleur reste franche. */
    plein: Boolean = false, lueur: (DrawScope.(enfoncee: Float) -> Unit)? = null,
): Modifier {
    val forme = RoundedCornerShape(rayon)
    val pinceau = fond ?: degradeCss(145f, BOSSE)
    // Croquis 176 : touchée, la pièce se creuse ; ses ombres du dehors s'effacent d'autant (rien de plus au repos).
    val appui = PartAppui()
    return piece(appui, lueur).drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val force = 1f - appui.part
        if (translucide) clipPath(contourArrondi(r), ClipOp.Difference) { ombresRelief(r, doux, force) } else ombresRelief(r, doux, force)
    }
        .clip(forme).drawBehind { fondSousBordure(pinceau, rayon.toPx().coerceAtMost(size.minDimension / 2)) }
        .creuxSousLeDoigt(rayon, appui, plein = plein)
        .then(if (filet != null) Modifier.border(1.dp, filet, forme) else Modifier)
}

/**
 * Le verre teinté d'un bandeau d'état (« .d-ban » du croquis 175) : une plaque translucide (voile blanc à 160°, 15 % puis
 * 4 %) que traverse la couleur [c] de l'état (halo du coin haut gauche, 24 % puis 3 % à 62 %), un filet teinté à 45 %,
 * un reflet d'un trait sous le bord du haut, l'ombre « 0 16 30 −14 » et la lueur « 0 0 26 −8 » autour. Sans flou.
 */
fun Modifier.verreBandeau(rayon: Dp, c: Color): Modifier {
    val forme = RoundedCornerShape(rayon)
    return drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
        // La plaque est translucide : ni l'ombre ni la lueur ne se voient à travers elle.
        clipPath(contourArrondi(r), ClipOp.Difference) {
            ombreCss(Color.Black.copy(alpha = 0.70f), r, 0f, 16.dp.toPx(), 30.dp.toPx(), -14.dp.toPx())
            ombreCss(c.copy(alpha = 0.55f), r, 0f, 0f, 26.dp.toPx(), -8.dp.toPx())
        }
    }.clip(forme).drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val b = 1.dp.toPx()
        drawRect(degradeCss(160f, listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.04f))))
        haloCss(1.2f, 1.6f, 0f, 0f, 0f to c.copy(alpha = 0.24f), 0.62f to c.copy(alpha = 0.03f), 1f to c.copy(alpha = 0.03f))
        clipPath(contourArrondi(r, dy = b, rentre = b), ClipOp.Difference) { drawPath(contourArrondi(r, rentre = b), Color.White.copy(alpha = 0.26f)) }
    }.border(1.dp, c.copy(alpha = 0.45f), forme)
}

/** Le filet d'un bouton (« .c-b », « .d-b » : blanc à 9 %) et celui d'un cadre (`--line` : blanc à 7,5 %). */
val FILET_BOUTON = Color.White.copy(alpha = 0.09f)
val FILET_CADRE = Color.White.copy(alpha = 0.075f)

/** La matière d'un bouton au repos (« .c-b », « .d-b » du croquis 175) : le relief et son filet d'un point. */
fun Modifier.verreBouton(rayon: Dp = RAYON_BOUTON, doux: Boolean = false): Modifier = relief(rayon, doux, FILET_BOUTON)

/** Un cadre sombre posé dans une carte (« .c-c4 div », « .c-cs », « .c-ech », « .d-ch ») : noir à [noir], filet `--line`. */
fun Modifier.cadreSombre(rayon: Dp, noir: Float = 0.22f): Modifier {
    val forme = RoundedCornerShape(rayon)
    return clip(forme).background(Color.Black.copy(alpha = noir)).border(1.dp, FILET_CADRE, forme)
}

/** Le rouge du bouton d'Igor et de « Stop », et l'ambre du bouton plein (croquis 175 : #F0BD62 → #C98F33). */
internal val ROUGE_IGOR = listOf(Color(0xFFEF4049), Color(0xFFD42630))
internal val AMBRE_PLEIN = listOf(Color(0xFFF0BD62), Color(0xFFC98F33))

/** Une lueur sans flou autour d'une forme arrondie, aux cotes d'une ombre CSS : [flou], [etalement] (négatif : rentrée), décalée de [dy]. */
fun Modifier.lueur(c: Color, rayon: Dp, flou: Dp, dy: Dp = 0.dp, etalement: Dp = 0.dp): Modifier = drawBehind {
    ombreCss(c, rayon.toPx().coerceAtMost(size.minDimension / 2), 0f, dy.toPx(), flou.toPx(), etalement.toPx())
}

/** Le bouton PLEIN ambre (« .c-b.p ») : le relief, le dégradé à 145° (#F0BD62 → #C98F33) et la lueur « 0 0 22 −4 » à 45 %. */
fun Modifier.pleinAmbre(rayon: Dp = RAYON_BOUTON): Modifier =
    relief(rayon, fond = degradeCss(145f, AMBRE_PLEIN), plein = true) { enfoncee ->
        ombreCss(Couleurs.ambre.copy(alpha = 0.45f * Mouvement.lueurSousLeDoigt(enfoncee)), rayon.toPx().coerceAtMost(size.minDimension / 2), 0f, 0f, 22.dp.toPx(), -4.dp.toPx())
    }

/**
 * Le rouge plein d'Igor et de « Stop » (« .c-b.r », « .c-l.ig ») : un dégradé vertical, un reflet d'un trait en haut ;
 * [lueur] : la lueur rouge portée dessous (« Parler à Igor » : « 0 12px 24px −12px » à 70 %).
 */
fun Modifier.pleinRouge(rayon: Dp = RAYON_BOUTON, lueur: Boolean = false): Modifier = pleinRouge(rayon, lueur, PartAppui())
private fun Modifier.pleinRouge(rayon: Dp, lueur: Boolean, appui: PartAppui): Modifier =
    piece(appui) { enfoncee ->
        if (lueur) ombreCss(Couleurs.rouge.copy(alpha = 0.70f * Mouvement.lueurSousLeDoigt(enfoncee)), rayon.toPx().coerceAtMost(size.minDimension / 2), 0f, 12.dp.toPx(), 24.dp.toPx(), -12.dp.toPx())
    }
        .clip(RoundedCornerShape(rayon)).drawBehind {
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val b = 1.dp.toPx()
            fondSousBordure(Brush.verticalGradient(ROUGE_IGOR), r)
            // « inset 0 1px 0 » : le reflet suit l'intérieur de la bordure.
            clipPath(contourArrondi(r, dy = b, rentre = b), ClipOp.Difference) { drawPath(contourArrondi(r, rentre = b), Color.White.copy(alpha = 0.3f)) }
        }.creuxSousLeDoigt(rayon, appui, plein = true)

/** Un bouton : un relief ; [k] colore son mot et son pictogramme (celui qui compte). */
@Composable
fun Bouton(
    nom: String, icone: Icone? = null, k: Color? = null, modifier: Modifier = Modifier, actif: Boolean = true,
    /** Le bouton plein de l'écran (ambre, encre sombre) : un seul par écran. */
    plein: Boolean = false,
    /** La taille du nom : 16, ou 18 sur les grands boutons (« .d-pb .d-b »). */
    taille: Int = 16, onClick: () -> Unit,
) {
    val couleur = if (!actif) Couleurs.sourd else if (plein) ENCRE_AMBRE else k ?: Couleurs.texte
    val fond = if (plein && actif) Modifier.pleinAmbre() else Modifier.verreBouton()
    Row(
        modifier.then(fond)
            .cible(nom, actif, onClick).padding(horizontal = 17.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Picto(icone, if (!actif) Couleurs.sourd else if (plein) ENCRE_AMBRE else k ?: Couleurs.pale, 22.dp, Modifier.padding(end = if (nom.isEmpty()) 0.dp else 10.dp))
        if (nom.isNotEmpty()) Texte(nom, taille, couleur, FontWeight.Medium, lignes = 1)
    }
}

/** Un bouton qui ne porte qu'un pictogramme (musique) ; [nom] est dit par TalkBack. */
@Composable
fun BoutonPicto(nom: String, icone: Icone, k: Color? = null, modifier: Modifier = Modifier, large: Boolean = false, onClick: () -> Unit) {
    // Au repos : le relief d'un bouton. Allumé ([k], « .c-b.jeu » au croquis 175) : le même relief, rempli du halo de sa
    // couleur qui vient du haut (ellipse de 120 % : 26 % puis 6 %) sur un fond sombre, et un filet teinté à 45 %.
    val fond = if (k == null) Modifier.verreBouton() else Modifier.relief(RAYON_BOUTON, filet = k.copy(alpha = 0.45f), fond = SolidColor(work.igor.theme.Teintes.sombre)).drawBehind {
        haloCss(1.2f, 1.2f, 0.5f, 0f, 0f to k.copy(alpha = 0.26f), 1f to k.copy(alpha = 0.06f))
    }
    Box(
        // [large] : la hauteur d'un bouton (64), la largeur donnée par [modifier] (un poids dans une rangée).
        (if (large) modifier.height(HAUTEUR_BOUTON) else modifier.size(CIBLE)).then(fond).cible(nom, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Picto(icone, k ?: Couleurs.texte, 24.dp) }
}

/** Un groupe de lignes (les réglages). */
@Composable
fun Groupe(modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    // « .d-dt .d-k » : 18 sur les côtés, après le filet d'un point de la carte.
    Column(modifier.fillMaxWidth().relief(RAYON_CARTE).padding(start = 19.dp, end = 19.dp, top = 1.dp), content = contenu)
}

@Composable
fun Filet() = Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))

/** La hauteur dessinée d'une ligne de réglage (« .d-rg » : 58 avec son filet) ; sa zone tactile garde [CIBLE]. */
val HAUTEUR_LIGNE = 57.dp

/**
 * Une ligne (« .d-rg » du croquis 175) : un nom (et un détail dessous), une valeur ou autre chose à droite ; toutes de
 * la même hauteur (58 avec le filet). Cliquable si [onClick] : la zone tactile, invisible, déborde un peu de la ligne
 * pour garder ses 48 dp. Une valeur qui finit par « › » porte le chevron dessiné ; « ● » devant : la pastille de l'état.
 */
@Composable
fun Ligne(
    nom: String, valeur: String = "", detail: String = "", couleurValeur: Color = Couleurs.pale,
    /** Par défaut 58 avec le filet ; [CIBLE] quand la droite porte ses propres boutons ([droite]), qui gardent ainsi leurs 48 dp. */
    hauteur: Dp? = null,
    icone: Icone? = null, couleurIcone: Color = Couleurs.pale, onClick: (() -> Unit)? = null, droite: (@Composable RowScope.() -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth().height(maxOf(hauteur ?: if (droite != null) CIBLE else HAUTEUR_LIGNE, HAUTEUR_LIGNE))) {
        if (onClick != null) Box(Modifier.matchParentSize().wrapContentHeight(unbounded = true).height(CIBLE).cible(nom, onClick = onClick))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (icone != null) Picto(icone, couleurIcone, 20.dp, Modifier.padding(end = 10.dp))
            Column(Modifier.weight(1f)) {
                Texte(nom, 17, lignes = 1)
                if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 1)
            }
            if (droite != null) droite() else if (valeur.isNotEmpty()) {
                val chevron = valeur.endsWith("›")
                val pastille = valeur.startsWith("● ")
                val mot = valeur.removeSuffix("›").trimEnd().removePrefix("● ")
                Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pastille) Pastille(couleurValeur, 7.dp, Modifier.padding(end = 7.dp))
                    if (mot.isNotEmpty()) Texte(mot, 15, couleurValeur, lignes = 1)
                    if (chevron) PictoDeTrace(work.igor.voiture.ecrans.igor.TraceIgor.Chevron.trace, Couleurs.pale, 17.dp, Modifier.padding(start = if (mot.isEmpty()) 0.dp else 7.dp).offset(y = 1.dp), trait = 2.1f)
                }
            }
        }
    }
}

/** Une ligne à interrupteur : toute la ligne se touche. */
@Composable
fun LigneInterrupteur(nom: String, allume: Boolean, detail: String = "", onChange: (Boolean) -> Unit) {
    Ligne(nom, detail = detail, hauteur = HAUTEUR_LIGNE, onClick = { onChange(!allume) }) { Bascule(allume) }
}

@Composable
fun Bascule(allume: Boolean) {
    // « .d-int » au croquis 175 : en marche, l'ambre (fond à 22 %, liseré à 55 %, bille pleine), comme dessiné sur la planche D ;
    // à l'arrêt (la planche ne le montre pas) : la gorge en creux et la bille grise de la matière.
    val forme = RoundedCornerShape(17.dp)
    Box(
        Modifier.padding(start = 14.dp).width(58.dp).height(34.dp)
            .then(if (allume) Modifier.clip(forme).background(Couleurs.ambre.copy(alpha = 0.22f)).border(1.dp, Couleurs.ambre.copy(alpha = 0.55f), forme) else Modifier.creux(17.dp)),
        contentAlignment = if (allume) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        // Croquis 176 : la bille roule (220 ms), par une translation seule : rien à mesurer ni à redessiner sur l'autoradio.
        Box(Modifier.padding(horizontal = if (allume) 3.dp else 4.dp).billeQuiRoule(allume, 25.dp).size(26.dp).clip(CircleShape)
            .then(if (allume) Modifier.background(Couleurs.ambre) else Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(BILLE_ARRET))))
    }
}

private val BILLE_ARRET = listOf(Color(0xFF5B5B5B), Color(0xFF3E3E3E))

@Composable
fun Pastille(couleur: Color, taille: Dp = 8.dp, modifier: Modifier = Modifier) = Box(modifier.size(taille).clip(CircleShape).background(couleur))

/** Une puce : un mot sur un fond discret, ou coloré. */
@Composable
fun Puce(t: String, k: Color? = null, modifier: Modifier = Modifier) {
    Box(modifier.then(if (k != null) Modifier.clip(RoundedCornerShape(9.dp)).background(Couleurs.teinte(k, 0.2f)) else Modifier.relief(9.dp, doux = true)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Texte(t, 13, k ?: Couleurs.pale, lignes = 1)
    }
}

/** L'intitulé d'une section (majuscules espacées). */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) {
    Text(t.uppercase(), modifier, style = styleEtiquette())
}
