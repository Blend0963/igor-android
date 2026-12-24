package work.igor.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.theme.ThemeIgor

/** Les couleurs du thème « verre et relief » (croquis 175), lues dans [ThemeIgor] : la seule palette de l'interface. */
object Teintes {
    val texte = Color(ThemeIgor.TEXTE)
    val pale = Color(ThemeIgor.PALE)
    val sourd = Color(ThemeIgor.SOURD)

    val rouge = Color(ThemeIgor.ROUGE)
    val rougeClair = Color(ThemeIgor.ROUGE_CLAIR)
    val ambre = Color(ThemeIgor.AMBRE)
    val vert = Color(ThemeIgor.VERT)
    val bleu = Color(ThemeIgor.BLEU)
    val sarcelle = Color(ThemeIgor.SARCELLE)
    val violet = Color(ThemeIgor.VIOLET)
    val orange = Color(ThemeIgor.ORANGE)

    val carte = Color(ThemeIgor.CARTE)
    val verreHaut = Color(ThemeIgor.VERRE_HAUT)
    val verreBas = Color(ThemeIgor.VERRE_BAS)
    val lisere = Color(ThemeIgor.LISERE)
    val feuilleHaut = Color(ThemeIgor.FEUILLE_HAUT)
    val feuilleBas = Color(ThemeIgor.FEUILLE_BAS)
    val sombre = Color(ThemeIgor.SOMBRE)
    val jeton = Color(ThemeIgor.JETON)
    val reflet = Color(ThemeIgor.REFLET)
    val encre = Color(ThemeIgor.ENCRE)
    val voile = Color(ThemeIgor.VOILE)
    val flecheRepos = Color(ThemeIgor.FLECHE_REPOS)
    val routeNonPrise = Color(ThemeIgor.ROUTE_NON_PRISE)

    /** Le dégradé du relief (ancien nom : verre). */
    val verre = listOf(verreHaut, verreBas)
    /** Le fond d'un écran (arrêts à 0, 38 % et 100 %) et celui de l'autoradio (0, 45 % et 100 %). */
    val fond = listOf(Color(ThemeIgor.FOND_HAUT), Color(ThemeIgor.FOND_MILIEU), Color(ThemeIgor.FOND_BAS))
    val fondAutoradio = listOf(Color(ThemeIgor.FOND_AUTO_HAUT), Color(ThemeIgor.FOND_AUTO_MILIEU), Color(ThemeIgor.FOND_AUTO_BAS))
    val fondBas = fond.last()

    /** Le fond le plus teinté d'une tuile allumée de la couleur [c]. */
    fun allume(c: Color): Color = Color(ThemeIgor.allume(c.toArgb().toLong() and 0xFFFFFFFFL))
}

/** Les lettres : Barlow pour les mots, Rubik pour les chiffres (heure, vitesse, mesures). */
object Lettres {
    val barlow = FontFamily(
        Font(R.font.barlow_light, FontWeight.Light),
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_medium, FontWeight.Medium),
    )
    val rubik = FontFamily(
        Font(R.font.rubik_light, FontWeight.Light),
        Font(R.font.rubik_regular, FontWeight.Normal),
        Font(R.font.rubik_medium, FontWeight.Medium),
    )
}

/**
 * La matière d'un écran (croquis 175) : son fond uni, les deux tons de son relief, le fond de ses creux, sa lumière et
 * les deux lueurs posées derrière. [Igor] pour tout, [Autoradio] (lueur violette du guidage), [Sport] (bleu nuit).
 */
class Matiere(val fond: Color, val bosseHaut: Color, val bosseBas: Color, val creux: Color, val lumiere: Color, val lueurHaut: Color, val lueurBas: Color) {
    companion object {
        private val ombre = Color(ThemeIgor.OMBRE)
        val Igor = Matiere(Color(ThemeIgor.MATIERE), Color(ThemeIgor.BOSSE_HAUT), Color(ThemeIgor.BOSSE_BAS), Color(ThemeIgor.CREUX), Color(ThemeIgor.LUMIERE), Color(ThemeIgor.LUEUR_CHAUDE), Color(ThemeIgor.LUEUR_FROIDE))
        val Autoradio = Matiere(Igor.fond, Igor.bosseHaut, Igor.bosseBas, Igor.creux, Igor.lumiere, Color(ThemeIgor.LUEUR_AUTO), Color(ThemeIgor.LUEUR_FROIDE))
        val Sport = Matiere(Color(ThemeIgor.SPORT_MATIERE), Color(ThemeIgor.SPORT_BOSSE_HAUT), Color(ThemeIgor.SPORT_BOSSE_BAS), Color(ThemeIgor.SPORT_CREUX), Color(ThemeIgor.SPORT_LUMIERE), Color(ThemeIgor.LUEUR_SPORT_CHAUDE), Color(ThemeIgor.LUEUR_SPORT_FROIDE))
        internal val sombre get() = ombre
    }
    /** Le dégradé du relief, du coin éclairé (haut gauche) au coin à l'ombre. */
    /** Le dégradé du relief, à 145° comme `--bosse` du croquis 175 (et non d'un coin à l'autre). */
    val bosse: Brush get() = degradeEnBiais(145f, bosseHaut, bosseBas)
}

/** Le pinceau uni du fond d'un écran. Pour le fond complet, avec ses deux lueurs, voir [fondIgor]. */
fun fondEcran(autoradio: Boolean = false): Brush = SolidColor(Teintes.fondBas)

/**
 * Une lueur du fond : sa [couleur] (dont l'alpha est sa force pleine) et son [intensite], de 0 (éteinte) à 1 (pleine).
 * Les deux s'animent.
 */
class Lueur(val couleur: Color, val intensite: Float = 1f) {
    /** La couleur réellement peinte au cœur de la lueur. */
    val teinte: Color get() = couleur.copy(alpha = couleur.alpha * intensite.coerceIn(0f, 1f))
}

/**
 * Les deux lueurs d'un fond : [haut] et [bas]. Leur place est celle du croquis 177, selon l'écran ([PlaceLueurs]).
 * Des lampes de plusieurs couleurs : le haut se partage, [gauche] et [droite] (et [haut] au milieu quand il y en a trois).
 */
class Lueurs(val haut: Lueur, val bas: Lueur, val gauche: Lueur = Lueur(Color.Transparent), val droite: Lueur = Lueur(Color.Transparent)) {
    companion object {
        /** Rien à dire : le fond nu. */
        val AUCUNE = Lueurs(Lueur(Color.Transparent), Lueur(Color.Transparent))
        /** Les lueurs de décor d'une matière (croquis 175), pour qui les veut encore. */
        fun de(matiere: Matiere): Lueurs = Lueurs(Lueur(matiere.lueurHaut), Lueur(matiere.lueurBas))
    }
}

/**
 * Les lueurs que l'application montre derrière ses écrans (croquis 177 : « pas d'information, pas de lueur »). Posé une
 * fois, en haut de l'application, par [FondVivant] ; lu une seule fois, par le fond ([fondIgor]). Sans lui : le fond nu.
 */
val LocalLueurs = compositionLocalOf<(() -> Lueurs)?> { null }

/**
 * Le fond d'un écran : la matière unie et, derrière, les lueurs que l'application a à dire (croquis 177). Dessinées
 * comme des dégradés, sans flou, donc sans coût sur l'autoradio.
 */
fun Modifier.fondIgor(autoradio: Boolean = false): Modifier = fondIgor(if (autoradio) Matiere.Autoradio else Matiere.Igor, autoradio)

/**
 * Vrai : l'application peint déjà le fond derrière ses pages. Une page qui repeignait le sien laissait voir ses bords en
 * rectangle quand elle recule sous une feuille (retour du 23 décembre 2026) : elle le demande par [fondDePageIgor].
 */
val LocalFondPose = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Le fond d'une page : RIEN si l'application le peint déjà derrière ([LocalFondPose]), sinon celui d'Igor. */
@androidx.compose.runtime.Composable
fun Modifier.fondDePageIgor(): Modifier = if (LocalFondPose.current) this else fondIgor()

/**
 * [large] : un écran en paysage vu de loin (l'autoradio).
 * [lueurs] : les deux lueurs (couleur et intensité), relues à chaque dessin, donc animables. Sans elles : celles de
 * [LocalLueurs], et rien si l'application n'en dit aucune.
 */
fun Modifier.fondIgor(matiere: Matiere, large: Boolean = false, lueurs: (() -> Lueurs)? = null): Modifier = this then FondElement(matiere, large, lueurs)

private data class FondElement(val matiere: Matiere, val large: Boolean, val lueurs: (() -> Lueurs)?) : ModifierNodeElement<FondNoeud>() {
    override fun create() = FondNoeud(matiere, large, lueurs)
    override fun update(node: FondNoeud) { node.matiere = matiere; node.large = large; node.lueurs = lueurs; node.invalidateDraw() }
}

private class FondNoeud(var matiere: Matiere, var large: Boolean, var lueurs: (() -> Lueurs)?) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        val l = (lueurs ?: currentValueOf(LocalLueurs))?.invoke() ?: Lueurs.AUCUNE
        dessineFond(matiere.fond, l, PlaceLueurs.de(large, size.width, size.height))
        drawContent()
    }
}

/**
 * Où se posent les deux lueurs (croquis 177) : des ellipses, centre et rayons en parts de l'écran.
 * - [TELEPHONE] (planche A) : le haut, au centre du bord haut ; le bas, au centre du bord bas.
 * - [TABLETTE] (planche B, et le mur) : le haut vient de la gauche, à hauteur des tuiles ; le bas, au centre du bord bas.
 * - [AUTORADIO] (croquis 201) : UNE seule lueur, le « haut », au milieu du bord haut, derrière les onglets ET l'écran.
 *   Elle est peinte d'un seul tenant par le fond : rien ne la coupe sous la rangée des onglets. Voir [lueurAutoradio].
 */
enum class PlaceLueurs(internal val haut: FloatArray, internal val bas: FloatArray, internal val gauche: FloatArray = haut, internal val droite: FloatArray = haut) {
    TELEPHONE(floatArrayOf(0.50f, 0f, 1.20f, 0.40f), floatArrayOf(0.50f, 1f, 1.20f, 0.36f), floatArrayOf(0.04f, 0f, 0.95f, 0.40f), floatArrayOf(0.96f, 0f, 0.95f, 0.40f)),
    TABLETTE(floatArrayOf(0f, 0.26f, 0.75f, 0.36f), floatArrayOf(0.50f, 1f, 1.20f, 0.36f), floatArrayOf(0f, 0.20f, 0.68f, 0.40f), floatArrayOf(1f, 0.20f, 0.68f, 0.40f)),
    AUTORADIO(floatArrayOf(0.50f, 0f, 0.62f, 0.46f), floatArrayOf(0.50f, 0f, 0.62f, 0.46f));

    companion object {
        fun de(autoradio: Boolean, largeur: Float, hauteur: Float): PlaceLueurs = when {
            autoradio -> AUTORADIO
            largeur > hauteur -> TABLETTE
            else -> TELEPHONE
        }
    }
}

/**
 * La planche des écrans de l'autoradio (croquis 201) : 1280 × 720, ou 1190 × 698 sur un écran moins large (1024 × 600).
 * [echelle] : combien de points de l'écran vaut un point de la planche.
 */
object PlancheAutoradio {
    fun taille(largeur: Float, hauteur: Float): Pair<Float, Float> = if (largeur >= hauteur * 1.75f) 1280f to 720f else 1190f to 698f
    fun echelle(largeur: Float, hauteur: Float): Float = taille(largeur, hauteur).let { (l, h) -> minOf(largeur / l, hauteur / h) }
}

/**
 * La lueur de l'autoradio (croquis 201, « #lueur ») : une ellipse de 62 % de la largeur sur 330 de haut, centrée 39,6
 * au-dessus du bord. Elle garde moins du tiers de sa force à 48 % de son rayon et s'éteint à 74 %.
 */
private fun DrawScope.lueurAutoradio(c: Color, largeur: Float, hauteur: Float) {
    if (c.alpha <= 0f) return
    val u = PlancheAutoradio.echelle(largeur, hauteur)
    val rx = largeur * 0.62f; val ry = 330f * u; val centre = Offset(largeur / 2, -39.6f * u)
    scale(1f, ry / rx, centre) {
        drawCircle(Brush.radialGradient(0f to c, 0.48f to c.copy(alpha = c.alpha * (0.10f / 0.34f)), 0.74f to c.copy(alpha = 0f), 1f to c.copy(alpha = 0f), center = centre, radius = rx), rx, centre)
    }
}

/** Le fond et ses lueurs : aux places du croquis 177 ; sur l'autoradio, la seule lueur du croquis 201. */
fun DrawScope.dessineFond(fond: Color, lueurs: Lueurs, place: PlaceLueurs, largeur: Float = size.width, hauteur: Float = size.height) {
    drawRect(fond)
    if (place == PlaceLueurs.AUTORADIO) { lueurAutoradio(lueurs.haut.teinte, largeur, hauteur); return }
    // Une lueur : un disque dégradé, aplati en ellipse autour de son centre, éteint à 72 % de son rayon (aucun flou).
    fun lueur(c: Color, p: FloatArray) {
        if (c.alpha <= 0f) return
        val cx = largeur * p[0]; val cy = hauteur * p[1]; val rx = largeur * p[2]; val ry = hauteur * p[3]
        scale(1f, ry / rx, Offset(cx, cy)) {
            drawCircle(Brush.radialGradient(0f to c, 0.72f to c.copy(alpha = 0f), 1f to c.copy(alpha = 0f), center = Offset(cx, cy), radius = rx), rx, Offset(cx, cy))
        }
    }
    lueur(lueurs.haut.teinte, place.haut)
    lueur(lueurs.gauche.teinte, place.gauche)
    lueur(lueurs.droite.teinte, place.droite)
    lueur(lueurs.bas.teinte, place.bas)
}

/** Un dégradé linéaire à l'angle CSS [degres] (0° vers le haut, 90° vers la droite), de bord à bord comme en CSS. */
fun degradeEnBiais(degres: Float, debut: Color, fin: Color): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val a = Math.toRadians(degres.toDouble())
        val vx = kotlin.math.sin(a).toFloat(); val vy = -kotlin.math.cos(a).toFloat()
        val demi = (kotlin.math.abs(vx) * size.width + kotlin.math.abs(vy) * size.height) / 2
        val c = Offset(size.width / 2, size.height / 2)
        return LinearGradientShader(Offset(c.x - vx * demi, c.y - vy * demi), Offset(c.x + vx * demi, c.y + vy * demi), listOf(debut, fin))
    }
}

/** La part d'une ombre gaussienne encore présente à la distance [d] de son bord (écart-type [sigma]) : 1 dedans, 0,5 au bord, 0 loin. */
private fun partOmbre(d: Float, sigma: Float): Float {
    val x = d / (sigma * 1.41421356f); val ax = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * ax)
    val erf = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * kotlin.math.exp(-ax * ax)
    return 0.5f * (1f - if (x >= 0f) erf else -erf)
}

/**
 * Une ombre portée dessinée sans flou, aux cotes d'une ombre CSS : décalage ([dx], [dy]), [flou], et [retrait] (l'ombre
 * part d'une forme rentrée d'autant). Des DÉGRADÉS (quatre bords droits, quatre coins ronds, un cœur plein) qui suivent
 * une cloche de Gauss d'écart-type flou / 2 : chaque point n'est peint qu'une fois, à son alpha entier. Des paliers
 * empilés, eux, portent chacun un alpha si faible qu'il s'arrondit à rien en 8 bits.
 */
private fun DrawScope.ombrePortee(c: Color, dx: Float, dy: Float, flou: Float, rayon: Float, retrait: Float = 0f) {
    val x0 = kotlin.math.round(dx + retrait); val y0 = kotlin.math.round(dy + retrait)
    val x1 = kotlin.math.round(dx + size.width - retrait); val y1 = kotlin.math.round(dy + size.height - retrait)
    if (x1 <= x0 || y1 <= y0) return
    val demi = minOf(x1 - x0, y1 - y0) / 2f
    val f = kotlin.math.round(flou.coerceAtLeast(1f))
    val sigma = f / 2
    // Le flou arrondit les coins : la bande fondue rentre du plus grand des deux, rayon ou flou, sans passer le milieu.
    val m = kotlin.math.floor(maxOf(rayon - retrait, f).coerceAtMost(demi)).coerceAtLeast(0f)
    // Une forme plus petite que son flou n'atteint jamais la pleine ombre.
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

private fun DrawScope.contour(rayon: Float, dx: Float = 0f, dy: Float = 0f, rentre: Float = 0f): Path = Path().apply {
    addRoundRect(RoundRect(dx + rentre, dy + rentre, dx + size.width - rentre, dy + size.height - rentre, CornerRadius((rayon - rentre).coerceAtLeast(0f))))
}

/**
 * La matière d'une carte (croquis 175). Sans [allume] : un RELIEF, la carte sort de la matière (dégradé en biais, une
 * ombre sombre en bas à droite, une ombre claire en haut à gauche, pas de filet). Avec [allume] : une plaque de VERRE
 * translucide (le fond et ses lueurs se voient à travers) que traverse la couleur de l'état : halo du coin haut gauche,
 * liseré teinté, reflet qui suit l'arrondi du haut, ombre douce et lueur autour. Les valeurs sont celles de `.tu.on`.
 * Rien de flou ni d'animé : la même matière tient sur l'autoradio. Les ombres débordent de la carte.
 */
fun Modifier.verre(
    rayon: Dp = 20.dp, allume: Color? = null, matiere: Matiere = Matiere.Igor,
    /**
     * Un verre FUMÉ DENSE : la plaque allumée est posée sur le fond uni de la matière. Pour une pièce qui flotte par-dessus
     * d'autres écritures (bandeau, encart) là où rien n'est flouté derrière elle : sans cela, on lirait à travers.
     */
    dense: Boolean = false,
): Modifier {
    val forme = RoundedCornerShape(rayon)
    val appui = PartAppui()
    return this
        .piece(appui)
        .drawBehind { ombresVerre(rayon, allume, matiere, 1f - appui.part) }
        .clip(forme)
        .then(if (allume == null) Modifier.background(matiere.bosse) else Modifier.drawBehind { plaqueVerre(allume, matiere, dense) })
        .creuxSousLeDoigt(rayon, appui, matiere)
        .then(if (allume == null) Modifier else Modifier.border(1.dp, allume.copy(alpha = 0.42f), forme).drawWithContent {
            drawContent()
            refletVerre(rayon)
        })
}

/** Les ombres d'une carte, hors d'elle : celles du relief (sans [allume]) ou celles de la plaque de verre ; [force] : ce qu'il en reste sous le doigt. */
internal fun DrawScope.ombresVerre(rayon: Dp, allume: Color?, matiere: Matiere, force: Float = 1f) {
    if (force <= 0f) return
    fun Color.a(k: Float) = if (k == 1f) this else copy(alpha = alpha * k)
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    // Les petites pièces (pastilles, boutons ronds) ont des ombres plus courtes que les cartes.
    val k = (size.minDimension / 64.dp.toPx()).coerceIn(0.45f, 1f)
    if (allume == null) {
        // Comme en CSS, la première ombre listée (la sombre) passe au-dessus : la claire se peint d'abord.
        ombrePortee(matiere.lumiere.a(force), -5.dp.toPx() * k, -5.dp.toPx() * k, 12.dp.toPx() * k, r)
        ombrePortee(Matiere.sombre.a(force), 6.dp.toPx() * k, 6.dp.toPx() * k, 14.dp.toPx() * k, r)
    } else clipPath(contour(r), ClipOp.Difference) {
        // La plaque est translucide : ni l'ombre ni la lueur ne doivent se voir à travers elle.
        ombrePortee(allume.copy(alpha = 0.55f * force), 0f, 0f, 26.dp.toPx() * k, r, retrait = 8.dp.toPx() * k)
        ombrePortee(Color.Black.copy(alpha = 0.70f * force), 0f, 16.dp.toPx() * k, 30.dp.toPx() * k, r, retrait = 14.dp.toPx() * k)
    }
}

/** Le dedans de la plaque de verre : le voile blanc et le halo de la couleur. */
internal fun DrawScope.plaqueVerre(allume: Color, matiere: Matiere, dense: Boolean) {
    // Le voile blanc de la plaque, à 160° (de haut en bas, un peu vers la droite).
    if (dense) drawRect(matiere.fond)
    val vx = 0.342f; val vy = 0.940f
    val demi = (vx * size.width + vy * size.height) / 2
    val c = Offset(size.width / 2, size.height / 2)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.04f)),
        start = Offset(c.x - vx * demi, c.y - vy * demi), end = Offset(c.x + vx * demi, c.y + vy * demi)))
    // Le halo : une ellipse partie du coin haut gauche, de rayons 140 % de la largeur et 120 % de la hauteur.
    val rx = size.width * 1.4f; val ry = size.height * 1.2f
    scale(1f, ry / rx, pivot = Offset.Zero) {
        drawRect(Brush.radialGradient(0f to allume.copy(alpha = 0.30f), 0.62f to allume.copy(alpha = 0.05f), 1f to allume.copy(alpha = 0.05f), center = Offset.Zero, radius = rx),
            size = Size(size.width, size.height * rx / ry))
    }
}

/** Le reflet : un croissant d'un pixel sous le bord du haut, qui suit les deux arrondis. */
internal fun DrawScope.refletVerre(rayon: Dp) {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    val un = 1.dp.toPx()
    clipPath(contour(r, dy = un, rentre = un), ClipOp.Difference) { drawPath(contour(r, rentre = un), Teintes.reflet) }
}

/** Dessine [bloc] à [alpha] d'opacité, d'un seul tenant (un calque), avec [marge] de place autour pour ce qui déborde. */
internal fun DrawScope.calque(alpha: Float, marge: Float = 0f, bloc: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    if (alpha >= 1f) { bloc(); return }
    val toile = drawContext.canvas
    toile.saveLayer(androidx.compose.ui.geometry.Rect(-marge, -marge, size.width + marge, size.height + marge), androidx.compose.ui.graphics.Paint().apply { this.alpha = alpha })
    bloc()
    toile.restore()
}

/**
 * La carte qui DEVIENT du verre (croquis 176 : « la tuile s'enfonce, puis devient du verre : la couleur de la lampe monte
 * en fondu », 220 ms). Au repos, c'est exactement [verre] ; pendant le changement, le relief s'efface pendant que la
 * plaque, sa couleur, son liseré et sa lueur montent ([part] : 0 relief, 1 verre ; [couleur] : celle du verre qui arrive
 * ou qui s'en va).
 */
fun Modifier.verreEntreDeux(rayon: Dp, couleur: Color, part: Float, matiere: Matiere = Matiere.Igor): Modifier {
    if (part <= 0f) return verre(rayon, null, matiere)
    if (part >= 1f) return verre(rayon, couleur, matiere)
    val forme = RoundedCornerShape(rayon)
    val appui = PartAppui()
    return this
        .piece(appui)
        .drawBehind {
            val marge = 48.dp.toPx()
            calque(1f - part, marge) { ombresVerre(rayon, null, matiere, 1f - appui.part) }
            calque(part, marge) { ombresVerre(rayon, couleur, matiere, 1f - appui.part) }
        }
        .clip(forme)
        .drawBehind {
            calque(1f - part) { drawRect(matiere.bosse) }
            calque(part) { plaqueVerre(couleur, matiere, false) }
        }
        .creuxSousLeDoigt(rayon, appui, matiere)
        .border(1.dp, couleur.copy(alpha = 0.42f * part), forme)
        .drawWithContent { drawContent(); calque(part) { refletVerre(rayon) } }
}

/**
 * Un CREUX (croquis 175) : la gorge d'une jauge, d'un interrupteur, d'un sélecteur ou d'un champ. Le fond est un peu plus
 * sombre que la matière, avec une ombre intérieure en haut à gauche et un filet de lumière en bas à droite
 * (`--gorge` : 4 4 9 sombre, −3 −3 7 clair).
 */
fun Modifier.creux(rayon: Dp = 20.dp, matiere: Matiere = Matiere.Igor): Modifier {
    val forme = RoundedCornerShape(rayon)
    return this.clip(forme).background(matiere.creux).drawBehind {
        // Une petite gorge (une jauge, un interrupteur) a des ombres plus courtes.
        gorge(rayon.toPx().coerceAtMost(size.minDimension / 2), (size.minDimension / 40.dp.toPx()).coerceIn(0.3f, 1f), matiere.lumiere)
    }
}

/**
 * Sous le doigt, une pièce se CREUSE (croquis 176, `--sorti` → `--enfonce`) : les ombres de la gorge montent d'autant que
 * la pièce est enfoncée ([appui]), pendant que la matière éteint celles du dehors. À poser APRÈS la découpe à la forme et le
 * fond, AVANT les lettres. [plein] : un bouton plein, dont la couleur doit rester franche ; il s'assombrit de 14 % (`brightness(.86)`
 * du croquis) et ne se creuse qu'un peu.
 */
fun Modifier.creuxSousLeDoigt(rayon: Dp, appui: PartAppui, matiere: Matiere = Matiere.Igor, plein: Boolean = false): Modifier = drawBehind {
    val force = if (plein) 0.4f else 1f
    if (plein && appui.part > 0f) drawRect(Color.Black.copy(alpha = 0.14f * appui.part))
    gorgeSousLeDoigt(rayon.toPx().coerceAtMost(size.minDimension / 2), appui.part * force, matiere)
}

/** Le dessin de [creuxSousLeDoigt], pour une matière qui a sa propre forme : coins de [r] pixels, à la [force] donnée (le liseré clair du bas relevé : en paliers, il paraît plus faible qu'au croquis). */
fun DrawScope.gorgeSousLeDoigt(r: Float, force: Float, matiere: Matiere = Matiere.Igor) {
    if (force > 0f) gorge(r, (size.minDimension / 40.dp.toPx()).coerceIn(0.45f, 1f), matiere.lumiere.let { it.copy(alpha = it.alpha * 1.6f) }, force)
}

/** L'ombre intérieure d'un creux, coins de [r] pixels : 4 4 9 sombre, −3 −3 7 clair, aux cotes × [k], à la [force] donnée. */
private fun DrawScope.gorge(r: Float, k: Float, lumiere: Color, force: Float = 1f) {
    // Un anneau décalé, dont seul le bord qui rentre dans la forme se voit : l'ombre intérieure, en paliers.
    fun dedans(c: Color, decalage: Float, flou: Float) {
        val n = ThemeIgor.nombreDePaliers(flou, c.alpha.toDouble())
        val part = c.copy(alpha = c.alpha / n)
        val e = size.maxDimension
        for (q in ThemeIgor.paliersCloche(n)) {
            // L'anneau se resserre ou s'élargit de g autour de la forme décalée : le bord intérieur de l'ombre.
            val g = flou / 2 * q.toFloat()
            val l = size.width + 2 * g; val h = size.height + 2 * g
            if (l > 0f && h > 0f) drawRoundRect(part, Offset(decalage - g - e / 2, decalage - g - e / 2), Size(l + e, h + e), CornerRadius((r + g).coerceAtLeast(0f) + e / 2), style = Stroke(e))
        }
    }
    fun Color.a() = if (force == 1f) this else copy(alpha = alpha * force)
    dedans(Matiere.sombre.a(), 4.dp.toPx() * k, 9.dp.toPx() * k)
    dedans(lumiere.a(), -3.dp.toPx() * k, 7.dp.toPx() * k)
}

/** [part] de [a] sur [b], opaques. */
fun melange(a: Color, b: Color, part: Float): Color = Color(
    red = a.red * part + b.red * (1 - part), green = a.green * part + b.green * (1 - part), blue = a.blue * part + b.blue * (1 - part), alpha = 1f,
)
