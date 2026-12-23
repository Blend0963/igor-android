package work.igor.explorer.ecrans.ui

import work.igor.theme.Teintes
import work.igor.theme.melange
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
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.explorer.ecrans.R

/** Une couleur « #RRGGBB » de PaletteExplorer, pour Compose. */
fun hex(c: String, alpha: Float = 1f): Color {
    val v = c.removePrefix("#").toLong(16)
    return Color((v shr 16 and 0xFF).toInt(), (v shr 8 and 0xFF).toInt(), (v and 0xFF).toInt(), (alpha * 255).toInt())
}

/**
 * Les couleurs neutres de l'interface d'Explorer (fonds, traits, textes) : la palette d'Igor (croquis 59), [SOMBRE].
 * L'interface garde ce noir à toute heure (croquis 119 : l'accord aux lumières de Mapbox, croquis 104 et 107, est
 * retiré) ; la carte reste nette jusqu'aux bords (croquis 120 : le fondu sous les cases est retiré).
 */
data class Teinte(
    val fond: Color,
    val carte: Color,
    val carte2: Color,
    val trait: Color,
    val texte: Color,
    val pale: Color,
    val sourd: Color,
    /** Sur une carte claire ([surCarteClaire]) : la teinte d'origine, que les feuilles opaques reprennent. */
    val base: Teinte? = null,
    /** Le verre des volets et de la barre du bas, selon le fond de carte (croquis 179). */
    val verre: VerreVolet = VerreVolet.NUIT,
    /** La matière des reliefs : celle d'Igor, ou celle du verre dans un volet ([dansVolet]). */
    val matiere: work.igor.theme.Matiere = work.igor.theme.Matiere.Igor,
    /** Vrai dans un volet de verre : le rouge d'un texte y passe au clair. */
    val volet: Boolean = false,
    /** Le voile du verre posé sur la carte ([verreCarte]). */
    val fume: Color = FUME,
) {
    /**
     * Ce qui flotte sur une carte de JOUR (croquis 175, « e-jour », « f-jour ») : le verre fumé reste le même, l'écriture
     * principale reste claire ; l'écriture secondaire, grise, ne s'y lisait plus : elle passe au clair (#E2DDD4).
     */
    fun surCarteClaire(autoradio: Boolean = false): Teinte =
        if (base != null) this else copy(pale = Color(0xFFE2DDD4), sourd = Color(0xFFE2DDD4), base = this, fume = if (autoradio) FUME_PLEIN_SOLEIL else FUME)

    /** La teinte d'une feuille opaque (panneau, boîte) : celle d'origine, à toute heure. */
    fun opaque(): Teinte = base ?: this

    /** L'écriture et les reliefs d'un volet de verre (et de la barre du bas) : ceux de son [verre]. */
    fun dansVolet(): Teinte = opaque().copy(
        fond = verre.bas, carte = verre.tuileBas, carte2 = verre.tuileHaut, trait = melange(Color.White, verre.bas, 0.14f),
        pale = verre.pale, sourd = verre.sourd, verre = verre, matiere = verre.matiere, volet = true,
    )

    companion object {
        /** Le verre du croquis 175 : « rgba(27,27,27,.55) ». */
        val FUME = Color(0x8C1B1B1B)
        /** L'autoradio, de jour, en plein soleil : le même gris plus dense, l'écriture secondaire garde 4,5:1 même sur une rue blanche. */
        val FUME_PLEIN_SOLEIL = Color(0xD41B1B1B)
        /** Le thème « verre fumé » (croquis 172) : les neutres du socle ; PaletteExplorer reste la palette de la carte. */
        val SOMBRE = Teinte(Teintes.fond[1], Teintes.verreBas, Teintes.verreHaut, melange(Color.White, Teintes.verreHaut, 0.075f), Teintes.texte, Teintes.pale, Teintes.sourd)
    }
}

/** La teinte de l'interface : la palette d'Igor, partout. */
val LocalTeinte = staticCompositionLocalOf { Teinte.SOMBRE }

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
    /** Le filet d'un verre posé sur la carte (« --line ») : blanc à 22 % sur une carte de jour. */
    val filetVerre: Color @Composable @ReadOnlyComposable get() = if (LocalTeinte.current.base != null) Color(0x38FFFFFF) else Teintes.lisere
    /** Vrai sur une carte de jour (les éléments posés sur la carte y passent leur écriture secondaire au clair). */
    val carteClaire: Boolean @Composable @ReadOnlyComposable get() = LocalTeinte.current.base != null
    val matiere: work.igor.theme.Matiere @Composable @ReadOnlyComposable get() = LocalTeinte.current.matiere
    /** Le rouge d'un MOT : clair dans un volet de verre, où le rouge plein ne se lirait pas. */
    val rougeMot: Color @Composable @ReadOnlyComposable get() = if (LocalTeinte.current.volet) Color(0xFFFF9A9F) else Teintes.rouge
    /** Le rouge d'une puce (bouchons, rupture) : un peu plus clair dans un volet, sur sa tuile éclairée. */
    val rougePuce: Color @Composable @ReadOnlyComposable get() = if (LocalTeinte.current.volet) Color(0xFFFF9A9F) else Teintes.rougeClair
    val rouge = Teintes.rouge
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val violet = Teintes.violet
    val cyan = Teintes.sarcelle

    /** Les couleurs du trajet (croquis 116) : le violet d'Igor vers une étape, turquoise vers l'arrivée. */
    val trajetEtape = hex(CouleursTrajet.ETAPE)
    val trajetArrivee = hex(CouleursTrajet.ARRIVEE)
    /** La couleur des actions (boutons, choix, onglet choisi, interrupteurs) : turquoise (croquis 119) ; le violet ne sert qu'aux étapes. */
    val accent = trajetArrivee
    /** L'encre posée sur une action pleine : sombre sur le turquoise. */
    val accentEncre = encreSur(accent)

    /** L'encre lisible sur une couleur pleine : sombre sur une couleur claire (le turquoise, le violet, l'ambre), blanche sinon. */
    fun encreSur(k: Color): Color = if (0.2126f * k.red * k.red + 0.7152f * k.green * k.green + 0.0722f * k.blue * k.blue > 0.3f) hex("#1A1426") else Color.White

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
 * La couleur du tronçon en cours (croquis 116) : violet tant qu'une étape reste, turquoise ensuite ; au passage de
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

/** Barlow Condensed italique : la police du mode Sport (croquis 148). Licence OFL, comme Barlow. */
val BarlowSport = FontFamily(Font(R.font.barlow_condensed_semibold_italic, FontWeight.SemiBold, androidx.compose.ui.text.font.FontStyle.Italic))

/** L'œil d'Igor : l'anneau rouge et sa pupille (même dessin que le croquis : anneau 36/256, pupille 46/256). */
@Composable
fun Oeil(taille: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        drawCircle(Couleurs.rouge, radius = s * 105f / 256f, style = Stroke(s * 36f / 256f))
        drawCircle(Couleurs.rouge, radius = s * 46f / 256f)
    }
}
