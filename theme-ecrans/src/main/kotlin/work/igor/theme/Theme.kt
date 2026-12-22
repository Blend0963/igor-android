package work.igor.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val bosse: Brush get() = Brush.linearGradient(listOf(bosseHaut, bosseBas))
}

/** Le pinceau uni du fond d'un écran. Pour le fond complet, avec ses deux lueurs, voir [fondIgor]. */
fun fondEcran(autoradio: Boolean = false): Brush = SolidColor(Teintes.fondBas)

/**
 * Le fond d'un écran : la matière unie et deux lueurs très larges derrière (une chaude en haut à gauche, une froide en bas
 * à droite), pour que le verre ait une couleur à laisser passer. Trois aplats, rien de flou ni d'animé.
 */
fun Modifier.fondIgor(autoradio: Boolean = false): Modifier = fondIgor(if (autoradio) Matiere.Autoradio else Matiere.Igor, autoradio)

fun Modifier.fondIgor(matiere: Matiere, large: Boolean = false): Modifier = drawBehind {
    drawRect(matiere.fond)
    // Une lueur : un disque dégradé, aplati en ellipse autour de son centre.
    fun lueur(c: Color, cx: Float, cy: Float, rx: Float, ry: Float) = scale(1f, ry / rx, Offset(cx, cy)) {
        drawCircle(Brush.radialGradient(0f to c, 0.72f to c.copy(alpha = 0f), 1f to c.copy(alpha = 0f), center = Offset(cx, cy), radius = rx), rx, Offset(cx, cy))
    }
    if (large) {
        lueur(matiere.lueurHaut, size.width * 0.44f, size.height * 0.30f, size.width * 0.46f, size.height * 0.62f)
        lueur(matiere.lueurBas, size.width, size.height, size.width * 0.42f, size.height * 0.60f)
    } else {
        lueur(matiere.lueurHaut, 0f, size.height * 0.26f, size.width * 0.75f, size.height * 0.36f)
        lueur(matiere.lueurBas, size.width, size.height * 0.78f, size.width * 0.80f, size.height * 0.40f)
    }
}

/** Un palier par pixel d'étalement (entre 6 et 20) : assez fin pour qu'aucune marche ne se voie, même sur fond clair. */
private fun nombreDePaliers(etalementPx: Float): Int = etalementPx.toInt().coerceIn(6, 20)

/** Une ombre portée dessinée sans flou : des rectangles arrondis de plus en plus larges, qui s'additionnent. */
private fun DrawScope.ombrePortee(c: Color, dx: Float, dy: Float, etalement: Float, rayon: Float) {
    val n = nombreDePaliers(etalement)
    val part = c.copy(alpha = c.alpha / n)
    for (t in ThemeIgor.paliers(n)) {
        // L'étalement est centré sur le bord de la forme décalée, comme le flou d'une ombre CSS (croquis 175).
        val g = etalement * (t.toFloat() - 0.5f)
        val l = size.width + 2 * g; val h = size.height + 2 * g
        if (l > 0f && h > 0f) drawRoundRect(part, Offset(dx - g, dy - g), Size(l, h), CornerRadius((rayon + g).coerceAtLeast(0f)))
    }
}

/**
 * La matière d'une carte (croquis 175). Sans [allume] : un RELIEF, la carte sort de la matière (dégradé en biais, une
 * ombre sombre en bas à droite, une ombre claire en haut à gauche, pas de filet). Avec [allume] : une plaque de VERRE
 * que traverse la couleur de l'état (halo du coin haut gauche, liseré teinté, reflet en haut, lueur autour).
 * Rien de flou ni d'animé : la même matière tient sur l'autoradio. Les ombres débordent de la carte.
 */
fun Modifier.verre(rayon: Dp = 20.dp, allume: Color? = null, matiere: Matiere = Matiere.Igor): Modifier {
    val forme = RoundedCornerShape(rayon)
    return this
        .drawBehind {
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            // Les petites pièces (pastilles, boutons ronds) ont des ombres plus courtes que les cartes.
            val k = (size.minDimension / 64.dp.toPx()).coerceIn(0.45f, 1f)
            if (allume == null) {
                ombrePortee(Matiere.sombre, 6.dp.toPx() * k, 6.dp.toPx() * k, 14.dp.toPx() * k, r)
                ombrePortee(matiere.lumiere, -5.dp.toPx() * k, -5.dp.toPx() * k, 12.dp.toPx() * k, r)
            } else {
                ombrePortee(Matiere.sombre.copy(alpha = 0.40f), 0f, 8.dp.toPx() * k, 12.dp.toPx() * k, r)
                ombrePortee(allume.copy(alpha = 0.16f), 0f, 0f, 12.dp.toPx() * k, r)
            }
        }
        .clip(forme)
        .then(if (allume == null) Modifier.background(matiere.bosse) else Modifier.drawBehind {
            val plaque = Color(ThemeIgor.PLAQUE)
            drawRect(Brush.linearGradient(listOf(plaque, melange(plaque, matiere.fond, 0.35f))))
            val r = size.maxDimension * 1.4f
            drawRect(Brush.radialGradient(0f to allume.copy(alpha = 0.34f), 0.62f to allume.copy(alpha = 0.06f), 1f to allume.copy(alpha = 0.06f), center = Offset.Zero, radius = r))
        })
        .then(if (allume == null) Modifier else Modifier.border(1.dp, allume.copy(alpha = 0.45f), forme).drawWithContent {
            drawContent()
            // Le reflet : un trait d'un pixel sous le bord du haut, entre les deux arrondis.
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            drawRect(Teintes.reflet, Offset(r, 1.dp.toPx()), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
        })
}

/**
 * Un CREUX (croquis 175) : la gorge d'une jauge, d'un interrupteur, d'un sélecteur ou d'un champ. Le fond est un peu plus
 * sombre que la matière, avec une ombre intérieure en haut à gauche et un filet de lumière en bas à droite.
 */
fun Modifier.creux(rayon: Dp = 20.dp, matiere: Matiere = Matiere.Igor): Modifier {
    val forme = RoundedCornerShape(rayon)
    return this.clip(forme).background(matiere.creux).drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
        val k = (size.minDimension / 40.dp.toPx()).coerceIn(0.3f, 1f)
        // Un anneau décalé, dont seul le bord qui rentre dans la forme se voit : l'ombre intérieure, en paliers.
        fun dedans(c: Color, sens: Float, profondeur: Float) {
            val n = nombreDePaliers(profondeur)
            val part = c.copy(alpha = c.alpha / n)
            val e = size.maxDimension
            for (t in ThemeIgor.paliers(n)) {
                val d = profondeur * t.toFloat() * sens
                drawRoundRect(part, Offset(d - e / 2, d - e / 2), Size(size.width + e, size.height + e), CornerRadius(r + e / 2), style = Stroke(e))
            }
        }
        dedans(Matiere.sombre, 1f, 8.dp.toPx() * k)
        dedans(matiere.lumiere, -1f, 6.dp.toPx() * k)
    }
}

/** [part] de [a] sur [b], opaques. */
fun melange(a: Color, b: Color, part: Float): Color = Color(
    red = a.red * part + b.red * (1 - part), green = a.green * part + b.green * (1 - part), blue = a.blue * part + b.blue * (1 - part), alpha = 1f,
)
