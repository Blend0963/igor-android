package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.ecran.MesuresCroquis
import work.igor.theme.Lettres
import work.igor.theme.Teintes

/*
 * ===== Les mesures du croquis 205 =====
 *
 * Tout le téléphone se mesure en points du croquis (`u`), dessiné à 680 de large plié et 1420 déplié :
 *     Modifier.padding(28.u)          une distance
 *     Text("…", style = mots(27))     une taille de lettres (elle suit la police choisie dans Android)
 * L'unité est posée par [Socle] ([LocalUnite]) ; la colonne de droite d'une page dépliée l'agrandit de 12 %, comme le croquis.
 * Hors du socle (une capture, un essai) : [AuxMesures].
 */

/** La forme de l'écran : [deplie], l'objet est à gauche et le reste à droite. */
data class Forme(val deplie: Boolean, val largeur: Dp, val hauteur: Dp)

val LocalForme = compositionLocalOf { Forme(false, 411.dp, 900.dp) }
val LocalUnite = compositionLocalOf { 0.605f }

/** Une distance du croquis. */
val Number.u: Dp @Composable @ReadOnlyComposable get() = (toFloat() * LocalUnite.current).dp
/** Une taille de lettres du croquis. */
val Number.us: TextUnit @Composable @ReadOnlyComposable get() = (toFloat() * LocalUnite.current).sp

/** Pose l'unité et la forme d'un écran de [largeur] sur [hauteur]. */
@Composable
fun AuxMesures(largeur: Dp, hauteur: Dp, contenu: @Composable () -> Unit) = CompositionLocalProvider(
    LocalUnite provides MesuresCroquis.unite(largeur.value), LocalForme provides Forme(MesuresCroquis.deplie(largeur.value), largeur, hauteur), content = contenu,
)

/** Les couleurs du croquis qui ne sont pas dans la palette du thème sous ce ton exact. */
object Tons {
    val ambre = Color(226, 169, 74); val bleu = Color(108, 182, 230); val sarcelle = Color(79, 200, 189); val violet = Color(183, 156, 240)
    val vert = Color(127, 199, 154); val rose = Color(214, 110, 170); val gris = Color(200, 194, 184); val orange = Color(224, 122, 96); val acier = Color(143, 180, 201)
    val rouge = Color(229, 50, 59)
    /** Les lettres : claires, un peu moins, pâles, éteintes. */
    val clair = Color(0xFFECE7DE); val doux = Color(0xFFD8D2C8); val chiffre = Color(0xFFC9C3B8); val pale = Color(0xFFA29C92); val eteint = Color(0xFF8D877D)
}

private val hauteurDeLigne = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Des mots (Barlow) de [taille] points du croquis. [ligne] : l'interligne, en part de la taille. */
@Composable @ReadOnlyComposable
fun mots(taille: Number, couleur: Color = Teintes.texte, graisse: FontWeight = FontWeight.Normal, ligne: Float = 1.2f): TextStyle =
    TextStyle(fontFamily = Lettres.barlow, fontSize = taille.us, lineHeight = (taille.toFloat() * ligne).us, fontWeight = graisse, color = couleur, lineHeightStyle = hauteurDeLigne)

/** Des chiffres (Rubik léger) de [taille] points du croquis. [serre] : l'espacement, en part de la taille. */
@Composable @ReadOnlyComposable
fun chiffres(taille: Number, couleur: Color = Teintes.texte, serre: Float = 0f, ligne: Float = 1.185f): TextStyle =
    TextStyle(fontFamily = Lettres.rubik, fontSize = taille.us, lineHeight = (taille.toFloat() * ligne).us, fontWeight = FontWeight.Light, color = couleur,
        letterSpacing = (taille.toFloat() * serre).us, lineHeightStyle = hauteurDeLigne, fontFeatureSettings = "tnum")
