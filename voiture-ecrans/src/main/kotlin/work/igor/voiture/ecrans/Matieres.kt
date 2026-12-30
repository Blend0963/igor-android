package work.igor.voiture.ecrans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.theme.ThemeIgor
import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.piece

/*
 * Les matières de l'autoradio « autour de la voiture » (croquis 201), aux cotes de sa feuille de style. Tout est dessiné
 * en dégradés, sans flou. Les pages que ce croquis ne montre pas gardent leurs cotes et leurs matières d'avant
 * ([CotesAnciennes], [relief], [verreBouton]…).
 */

/** Les couleurs du croquis 201 (« --or », « --bl »…). */
object Tons {
    val or = Color(0xFFECB052); val bleu = Color(0xFF4AB8E8); val vert = Color(0xFF70C896); val rouge = Color(0xFFE84648)
    val violet = Color(0xFFB696E2); val sarcelle = Color(0xFF5CD0C4); val blanc = Color(0xFFECE7DE)
    val texte = Color(0xFFECE7DE); val gris = Color(0xFFA39D93)
    /** « Stop », les bouchons, « de trop » : le rouge clair d'un mot. */
    val rougeMot = Color(0xFFFF8A86)
    /** La lueur des Réglages. */
    val neutre = Color(0xFF969696)
}

/** La densité des anciennes cotes (la planche de 1024 × 600), donnée par [Planche]. */
val LocalDensiteAncienne = staticCompositionLocalOf<Density?> { null }

/** Dedans, les points sont ceux de l'ancienne planche (1024 × 600) : pour les pages que le croquis 201 ne montre pas. */
@Composable
fun CotesAnciennes(contenu: @Composable () -> Unit) {
    val a = LocalDensiteAncienne.current
    if (a == null) contenu() else CompositionLocalProvider(LocalDensity provides a, content = contenu)
}

/** Pour une fenêtre posée par-dessus : ce qu'on touche dans son vide ne passe pas à ce qu'elle cache. */
internal fun Modifier.arreteToucher(): Modifier = pointerInput(Unit) {}

/** Une cible tactile à la taille de son dessin ; le toucher déborde tout seul jusqu'à 48 points de l'écran (voir [Planche]). */
fun Modifier.touche(nom: String, actif: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = ToucherIgor, enabled = actif, onClickLabel = nom, role = Role.Button, onClick = onClick)

private val BOSSE_201 = degradeCss(150f, listOf(Color(ThemeIgor.BOSSE_HAUT), Color(ThemeIgor.BOSSE_BAS)))
private val SOMBRE_201 = Color(0x6B000000)
private val CLAIRE_201 = Color(0x08FFFFFF)

/** Le relief (« .relief ») : le dégradé à 150° et ses deux ombres. [fond] : un autre dégradé ; [ombre] : sans relief, pour ce qui est posé à plat. */
fun Modifier.bosse(rayon: Dp = 22.dp, fond: Brush? = null): Modifier {
    val appui = PartAppui()
    return piece(appui).drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val f = 1f - appui.part
        if (f > 0f) {
            ombreCss(CLAIRE_201.copy(alpha = CLAIRE_201.alpha * f), r, -6.dp.toPx(), -6.dp.toPx(), 16.dp.toPx())
            ombreCss(SOMBRE_201.copy(alpha = SOMBRE_201.alpha * f), r, 9.dp.toPx(), 10.dp.toPx(), 22.dp.toPx())
        }
    }.clip(RoundedCornerShape(rayon)).drawBehind { drawRect(fond ?: BOSSE_201) }.creuxSousLeDoigt(rayon, appui)
}

/** Une pièce pleine (« .or », la pilule rouge, les ronds de couleur) : son dégradé, et sa seule lueur dessous. */
fun Modifier.pleine(rayon: Dp, fond: Brush, lueur: Color = Color.Transparent, dy: Dp = 6.dp, flou: Dp = 18.dp): Modifier {
    val appui = PartAppui()
    return piece(appui) { e -> if (lueur.alpha > 0f) ombreCss(lueur.copy(alpha = lueur.alpha * (1f - 0.7f * e)), rayon.toPx().coerceAtMost(size.minDimension / 2), 0f, dy.toPx(), flou.toPx()) }
        .clip(RoundedCornerShape(rayon)).drawBehind { drawRect(fond) }.creuxSousLeDoigt(rayon, appui, plein = true)
}

/** Une tuile teintée (« .tu ») : la couleur à 160° (34 % puis 10 %) sur #2b2b2b, son contour d'un point et son ombre. */
fun Modifier.teinte(c: Color, rayon: Dp = 20.dp): Modifier {
    val appui = PartAppui()
    val fond = degradeCss(160f, listOf(c.copy(alpha = 0.34f), c.copy(alpha = 0.10f)))
    return piece(appui).drawBehind {
        val f = 1f - appui.part
        if (f > 0f) ombreCss(SOMBRE_201.copy(alpha = SOMBRE_201.alpha * f), rayon.toPx().coerceAtMost(size.minDimension / 2), 9.dp.toPx(), 10.dp.toPx(), 22.dp.toPx())
    }.clip(RoundedCornerShape(rayon)).drawBehind { drawRect(Color(0xFF2B2B2B)); drawRect(fond) }.creuxSousLeDoigt(rayon, appui)
        .drawBehind { contour(c.copy(alpha = 0.34f), rayon.toPx()) }
}

/** Un filet d'un point au bord, dedans. */
fun DrawScope.contour(c: Color, rayon: Float, epais: Float = 1.dp.toPx()) {
    val r = (rayon.coerceAtMost(size.minDimension / 2) - epais / 2).coerceAtLeast(0f)
    drawRoundRect(c, Offset(epais / 2, epais / 2), Size(size.width - epais, size.height - epais), CornerRadius(r), style = Stroke(epais))
}

/** Un creux (« .creux ») : #171717, l'ombre rentrée en haut à gauche, un rien de lumière en bas à droite. */
fun Modifier.gorge(rayon: Dp = 16.dp): Modifier = clip(RoundedCornerShape(rayon)).drawBehind {
    drawRect(Color(ThemeIgor.CREUX))
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombreRentree(Color(0xA6000000), r, 3.dp.toPx(), 4.dp.toPx(), 9.dp.toPx())
    ombreRentree(Color(0x08FFFFFF), r, -2.dp.toPx(), -2.dp.toPx(), 5.dp.toPx())
}

/** Une ombre CSS rentrée (« inset »), sans flou : des anneaux empilés qui suivent une cloche de Gauss, pour l'opacité exacte. */
fun DrawScope.ombreRentree(c: Color, rayon: Float, dx: Float, dy: Float, flou: Float) {
    val n = ThemeIgor.nombreDePaliers(flou, c.alpha.toDouble())
    val part = c.copy(alpha = 1f - Math.pow(1.0 - c.alpha, 1.0 / n).toFloat())
    val e = size.maxDimension
    for (q in ThemeIgor.paliersCloche(n)) {
        val g = flou / 2 * q.toFloat()
        val l = size.width + 2 * g; val h = size.height + 2 * g
        if (l > 0f && h > 0f) drawRoundRect(part, Offset(dx - g - e / 2, dy - g - e / 2), Size(l + e, h + e), CornerRadius((rayon + g).coerceAtLeast(0f) + e / 2), style = Stroke(e))
    }
}

/** L'onglet choisi et la voie à prendre : une petite plaque claire. */
fun Modifier.plaquette(rayon: Dp, voie: Boolean = false): Modifier = drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombreCss(Color(0x88000000), r, 3.dp.toPx(), (if (voie) 3 else 4).dp.toPx(), (if (voie) 8 else 9).dp.toPx())
    val fond = if (voie) degradeCss(150f, listOf(Color(0xFF4A4A4A), Color(0xFF363636))) else degradeCss(145f, listOf(Color(0xFF424242), Color(0xFF303030)))
    drawRoundRect(fond, cornerRadius = CornerRadius(r))
}

// ── Les lettres ──

/** Un style de Barlow aux cotes du croquis ; [interligne] : 1,2 (la hauteur naturelle de Barlow) sauf dit autrement. */
fun lettres(taille: Float, couleur: Color = Tons.texte, poids: FontWeight = FontWeight.Normal, interligne: Float = 1.2f, centre: Boolean = false) = TextStyle(
    color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Barlow, lineHeight = (taille * interligne).sp,
    lineHeightStyle = INTERLIGNE_CSS, textAlign = if (centre) TextAlign.Center else TextAlign.Start,
)

@Composable
fun Mot(
    t: String, taille: Float, couleur: Color = Tons.texte, poids: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lignes: Int = 1, interligne: Float = 1.2f, centre: Boolean = false,
) = Text(t, modifier, maxLines = lignes, softWrap = lignes > 1, overflow = TextOverflow.Ellipsis, style = lettres(taille, couleur, poids, interligne, centre))

@Composable
fun Mot(t: AnnotatedString, taille: Float, couleur: Color = Tons.texte, modifier: Modifier = Modifier, lignes: Int = 1) =
    Text(t, modifier, maxLines = lignes, softWrap = lignes > 1, overflow = TextOverflow.Ellipsis, style = lettres(taille, couleur))

/** L'étiquette (« .cap ») : 13, capitales espacées de 11 %. */
@Composable
fun Cap(t: String, modifier: Modifier = Modifier, couleur: Color = Tons.gris, lignes: Int = 1) =
    Text(t.uppercase(), modifier, maxLines = lignes, overflow = TextOverflow.Ellipsis, style = lettres(13f, couleur, FontWeight.Medium).copy(letterSpacing = 1.43.sp))

/** Un chiffre (« .n ») et son unité (« .u ») sur la même ligne de base ; [interligne] : 1,185 (la hauteur naturelle de Rubik) sauf dit autrement. */
@Composable
fun Nombre(
    valeur: String, taille: Int, unite: String = "", couleur: Color = Tons.texte, modifier: Modifier = Modifier, interligne: Float = 1.185f,
    tailleUnite: Float = 17f, serre: Float = -0.02f,
) {
    if (unite.isEmpty()) { Chiffre(valeur, taille, couleur, modifier = modifier, interligne = interligne, serre = serre, tabulaire = false); return }
    Row(modifier) {
        Chiffre(valeur, taille, couleur, modifier = Modifier.alignByBaseline(), interligne = interligne, serre = serre, tabulaire = false)
        Text(unite, Modifier.alignByBaseline().padding(start = 5.dp), maxLines = 1, softWrap = false, style = lettres(tailleUnite, Tons.gris))
    }
}

// ── Les pièces ──

/** Une carte en relief. */
@Composable
fun Bloc(modifier: Modifier = Modifier, rayon: Dp = 22.dp, contenu: @Composable ColumnScope.() -> Unit) = Column(modifier.bosse(rayon), content = contenu)

/** Une pastille (« .pil ») : 46 de haut, mot de 16 au milieu, pictogramme devant ; sa matière vient de [modifier]. */
@Composable
fun Pilule(t: String, modifier: Modifier, trait: Trait? = null, couleur: Color = Tons.texte, taille: Float = 16f, marge: Dp = 18.dp) {
    Row(modifier.padding(horizontal = marge), horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (trait != null) AuTrait(trait, couleur)
        if (t.isNotEmpty()) Mot(t, taille, couleur, FontWeight.Medium, Modifier.weight(1f, fill = false))
    }
}

/** L'or des boutons qui valident (« .or »). */
fun Modifier.or(rayon: Dp): Modifier = pleine(rayon, degradeCss(170f, listOf(Color(0xFFEFB95C), Color(0xFFD3963A))), Color(0x40D3963A))
val ENCRE_OR = Color(0xFF221803)

/** Une jauge (« .jauge ») : la gorge de 12, la part en dégradé de sa couleur ; elle glisse d'une valeur à l'autre, lue au dessin seul. */
@Composable
fun Jauge(part: Float, c: Color, modifier: Modifier = Modifier, ms: Int = Fluidite.COURT_MS) {
    val p = suit(part.coerceIn(0f, 1f), ms, "jauge")
    Box(modifier.height(12.dp).gorge(6.dp).drawBehind {
        val l = size.width * p.value
        if (l > 0f) drawRoundRect(Brush.horizontalGradient(listOf(c.copy(alpha = 0.45f), c), endX = l), size = Size(l, size.height), cornerRadius = CornerRadius(minOf(6.dp.toPx(), l / 2)))
    })
}

/** Le voyant rond d'une ligne (« .voy ») : 12, et son halo ; [petit] : 9, sans halo. */
@Composable
fun Voyant(c: Color, modifier: Modifier = Modifier, petit: Boolean = false) = Box(modifier.size(if (petit) 9.dp else 12.dp).drawBehind {
    if (!petit) ombreCss(c.copy(alpha = 0.8f), size.minDimension / 2, flou = 12.dp.toPx())
    drawCircle(c)
})

/** Le panneau de limite (« .pan ») : blanc cerclé de rouge. */
@Composable
fun Pan(t: String, taille: Dp = 62.dp, bord: Dp = 7.dp, lettre: Float = 24f, modifier: Modifier = Modifier, creuse: Boolean = false) {
    Box(modifier.size(taille).clip(CircleShape).drawBehind {
        drawCircle(Color(0xFFD6222C)); drawCircle(Color.White, size.minDimension / 2 - bord.toPx())
    }, contentAlignment = Alignment.Center) {
        if (creuse) Box(Modifier.size(taille - bord * 2).clip(CircleShape).drawBehind { ombreRentree(Color(0x44000000), size.minDimension / 2, 0f, 6.dp.toPx(), 14.dp.toPx()) })
        Mot(t, if (t.length >= 3) lettre * 0.86f else lettre, Color(0xFF161616), FontWeight.SemiBold, centre = true)
    }
}

/**
 * Le cadran (« cadran() ») : une gorge en arc de 270°, la zone haute devinée en rouge, l'arc de la valeur, et le disque en
 * relief qui porte les chiffres. L'arc glisse ; il est lu au dessin seul.
 */
@Composable
fun Cadran(rayon: Dp, epais: Dp, part: Float?, c: Color, modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    val p = suit((part ?: 0f).coerceIn(0f, 1f), Fluidite.COURT_MS, "régime")
    Box(modifier.size(rayon * 2), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().drawBehind {
            val w = epais.toPx(); val r = rayon.toPx() - w / 2 - 2.dp.toPx(); val tour = 2f * Math.PI.toFloat() * r
            arc(r, Color(0xFF141414), w, 0f, 270f, StrokeCap.Round)
            arc(r, Color(0x61E84648), w * 0.55f, 0.62f * 360f, 0.13f * 360f, StrokeCap.Butt)
            if (part != null && tour > 0f) arc(r, c, w * 0.55f, 0f, 270f * p.value, StrokeCap.Round)
        })
        Column(Modifier.size(rayon * 2 - (epais + 9.dp) * 2).bosse(rayon), Arrangement.Center, Alignment.CenterHorizontally, contenu)
    }
}

/** Un arc centré, de rayon [r], qui part d'en bas à gauche (135°). */
fun DrawScope.arc(r: Float, c: Color, epais: Float, debut: Float, etendue: Float, bout: StrokeCap) {
    if (etendue <= 0f) return
    drawArc(c, 135f + debut, etendue, false, Offset(size.width / 2 - r, size.height / 2 - r), Size(2 * r, 2 * r), style = Stroke(epais, cap = bout))
}

/** Une ligne de liste (« .lg ») : un filet d'un point au-dessus, sauf sur la première. */
fun Modifier.filetHaut(premiere: Boolean): Modifier = if (premiere) this else drawBehind { drawRect(Color(0x0DFFFFFF), size = Size(size.width, 1.dp.toPx())) }

/** Une pièce unie, sans relief (« #ffffff1a »). */
fun Modifier.voile(rayon: Dp, c: Color): Modifier = clip(RoundedCornerShape(rayon)).drawBehind { drawRect(SolidColor(c)) }
