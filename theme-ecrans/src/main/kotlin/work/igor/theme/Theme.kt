package work.igor.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.theme.ThemeIgor

/** Les couleurs du thème « verre fumé » (croquis 171 et 172), lues dans [ThemeIgor] : la seule palette de l'interface. */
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

    /** Le dégradé du verre, du haut vers le bas. */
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

/** Le pinceau du fond d'un écran, du haut vers le bas. */
fun fondEcran(autoradio: Boolean = false): Brush =
    if (autoradio) Brush.verticalGradient(0f to Teintes.fondAutoradio[0], 0.45f to Teintes.fondAutoradio[1], 1f to Teintes.fondAutoradio[2])
    else Brush.verticalGradient(0f to Teintes.fond[0], 0.38f to Teintes.fond[1], 1f to Teintes.fond[2])

/**
 * La matière d'une carte : du verre fumé. Un dégradé sombre, un liseré clair et un reflet d'un trait en haut.
 * Avec [allume], la carte prend la couleur de son état : un halo qui part du coin haut gauche et un liseré teinté.
 * Rien de flou ni d'animé : la même matière tient sur l'autoradio.
 */
fun Modifier.verre(rayon: Dp = 20.dp, allume: Color? = null): Modifier {
    val forme = RoundedCornerShape(rayon)
    return this
        .clip(forme)
        .then(if (allume == null) Modifier.background(Brush.verticalGradient(Teintes.verre)) else Modifier.drawWithContent {
            val r = size.maxDimension * 1.4f
            drawRect(Brush.radialGradient(0f to Teintes.allume(allume), 0.62f to melange(allume, Teintes.carte, 0.05f), 1f to melange(allume, Teintes.carte, 0.05f), center = Offset.Zero, radius = r))
            drawContent()
        })
        .border(1.dp, allume?.copy(alpha = 0.42f) ?: Teintes.lisere, forme)
        .drawWithContent {
            drawContent()
            // Le reflet : un trait d'un pixel sous le bord du haut, entre les deux arrondis.
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            drawRoundRect(Teintes.reflet, topLeft = Offset(r, 1.dp.toPx()), size = Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()), cornerRadius = CornerRadius.Zero)
        }
}

/** [part] de [a] sur [b], opaques. */
fun melange(a: Color, b: Color, part: Float): Color = Color(
    red = a.red * part + b.red * (1 - part), green = a.green * part + b.green * (1 - part), blue = a.blue * part + b.blue * (1 - part), alpha = 1f,
)
