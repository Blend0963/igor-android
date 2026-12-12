package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.explorer.ecrans.R

/** Une couleur « #RRGGBB » de PaletteExplorer, pour Compose. */
fun hex(c: String, alpha: Float = 1f): Color {
    val v = c.removePrefix("#").toLong(16)
    return Color((v shr 16 and 0xFF).toInt(), (v shr 8 and 0xFF).toInt(), (v and 0xFF).toInt(), (alpha * 255).toInt())
}

/**
 * Les couleurs neutres de l'interface d'Explorer (fonds, traits, textes). [SOMBRE] est la palette d'Igor (croquis 59) ;
 * sur le thème Mapbox, l'interface prend la teinte de la lumière de la carte (croquis 104, aplats teintés).
 */
data class Teinte(
    val fond: Color,
    val carte: Color,
    val carte2: Color,
    val trait: Color,
    val texte: Color,
    val pale: Color,
    val sourd: Color,
    /** Sol clair : icônes sombres dans la barre d'état. */
    val claire: Boolean,
) {
    companion object {
        val SOMBRE = Teinte(hex(PaletteExplorer.FOND), hex(PaletteExplorer.CARTE), hex(PaletteExplorer.CARTE2),
            hex(PaletteExplorer.TRAIT), hex(PaletteExplorer.TEXTE), hex(PaletteExplorer.PALE), hex(PaletteExplorer.SOURD), false)
        val AUBE = Teinte(hex("#FFF0E8"), hex("#FFF3EC"), hex("#FBE3D8"), hex("#EFCFC2"), hex("#3A2A28"), hex("#6E5650"), hex("#9C7E76"), true)
        val JOUR = Teinte(hex("#F8F6F2"), hex("#FBFAF7"), hex("#EFECE6"), hex("#E2DED6"), hex("#1E1D1B"), hex("#5E5A53"), hex("#8A857D"), true)
        val CREPUSCULE = Teinte(hex("#30272E"), hex("#3A2F37"), hex("#4A3C45"), hex("#56454F"), hex("#F3E6DF"), hex("#B8A2A5"), hex("#8A767A"), false)
        val NUIT = Teinte(hex("#121927"), hex("#182030"), hex("#222C3F"), hex("#2A3549"), hex("#E6EAF2"), hex("#A0AABE"), hex("#6E7890"), false)

        /** La teinte d'une lumière de la carte ; null (thème Igor, un de mes thèmes) : la palette d'Igor. */
        fun de(lumiere: Eclairage?): Teinte = when (lumiere) {
            Eclairage.AUBE -> AUBE
            Eclairage.JOUR -> JOUR
            Eclairage.CREPUSCULE -> CREPUSCULE
            Eclairage.NUIT -> NUIT
            Eclairage.AUTO, null -> SOMBRE
        }
    }
}

/** La teinte en cours ; hors d'Explorer (écran déporté, carte Sport, essais), la palette d'Igor. */
val LocalTeinte = staticCompositionLocalOf { Teinte.SOMBRE }

/** Passe d'une teinte à l'autre en fondu (2 s, comme la carte qui change de lumière). */
@Composable
fun teinteAnimee(cible: Teinte): Teinte {
    val spec = tween<Color>(2000)
    @Composable fun a(c: Color) = animateColorAsState(c, spec, label = "teinte").value
    return Teinte(a(cible.fond), a(cible.carte), a(cible.carte2), a(cible.trait), a(cible.texte), a(cible.pale), a(cible.sourd), cible.claire)
}

/** La palette d'Igor (croquis 59), en couleurs Compose ; les neutres suivent [LocalTeinte]. */
object Couleurs {
    val fond: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.fond
    val carte: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.carte
    /** Les éléments posés sur la carte : la carte à 95 % (« #1B1A18F2 » en sombre). */
    val carteVoile: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.carte.copy(alpha = 0xF2 / 255f)
    val carte2: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.carte2
    val trait: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.trait
    val texte: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.texte
    val pale: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.pale
    val sourd: Color @Composable @ReadOnlyComposable get() = LocalTeinte.current.sourd
    val rouge = hex(PaletteExplorer.ROUGE)
    val ambre = hex(PaletteExplorer.AMBRE)
    val vert = hex(PaletteExplorer.VERT)
    val bleu = hex(PaletteExplorer.BLEU)
    val violet = hex(PaletteExplorer.VIOLET)
    val cyan = hex(PaletteExplorer.CYAN)

    /** Les couleurs du trajet (croquis 106) pour la teinte en cours : turquoise vers l'étape, violet vers l'arrivée. */
    val teintesTrajet: CouleursTrajet.Teintes @Composable @ReadOnlyComposable
        get() = if (LocalTeinte.current.claire) CouleursTrajet.Teintes.CLAIRES else CouleursTrajet.Teintes.SOMBRES
    val trajetEtape: Color @Composable @ReadOnlyComposable get() = hex(teintesTrajet.etape)
    val trajetArrivee: Color @Composable @ReadOnlyComposable get() = hex(teintesTrajet.arrivee)
    /** La couleur des actions (boutons, choix, puces choisies) : le violet du trajet (12 décembre). */
    val accent: Color @Composable @ReadOnlyComposable get() = trajetArrivee

    /** « color-mix(k p %, carte2) » du croquis : une tuile teintée. */
    @Composable @ReadOnlyComposable
    fun teinte(k: Color, part: Float = 0.17f): Color {
        val c2 = carte2
        return Color(
            red = k.red * part + c2.red * (1 - part), green = k.green * part + c2.green * (1 - part),
            blue = k.blue * part + c2.blue * (1 - part), alpha = 1f,
        )
    }
}

/**
 * La couleur du tronçon en cours (croquis 106) : turquoise tant qu'une étape reste, violet ensuite ; au passage de
 * l'étape, en fondu de 2 s (la flèche, la voie conseillée et le début de la barre passent ensemble).
 */
@Composable
fun couleurTroncon(versEtape: Boolean): Color =
    animateColorAsState(if (versEtape) Couleurs.trajetEtape else Couleurs.trajetArrivee, tween(2000), label = "troncon").value

/** Une couleur Compose en « #rrggbb » (pour les dégradés calculés par CouleursTrajet). */
fun Color.enHex(): String = "#%02x%02x%02x".format((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

/** Barlow, la police d'Igor (Rubik n'est pas dans la maquette d'Explorer). */
val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

/** L'œil d'Igor : l'anneau rouge et sa pupille (même dessin que le croquis : anneau 36/256, pupille 46/256). */
@Composable
fun Oeil(taille: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        drawCircle(Couleurs.rouge, radius = s * 105f / 256f, style = Stroke(s * 36f / 256f))
        drawCircle(Couleurs.rouge, radius = s * 46f / 256f)
    }
}
