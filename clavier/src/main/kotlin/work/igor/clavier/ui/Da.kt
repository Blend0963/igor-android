package work.igor.clavier.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.clavier.R

/*
 * La direction artistique d'Igor pour le clavier (croquis 73) : charbon chaud, Barlow pour les touches, l'œil rouge
 * comme seul élément rouge. La touche Valider est CLAIRE (texte sombre), jamais rouge. Le mode nuit garde les formes,
 * tout plus sombre, l'œil atténué, le Valider en gris chaud. Aucune forme reprise d'un clavier de marque.
 *
 * Rubik (pour les titres des panneaux) n'est pas encore dans le dépôt ; en attendant, Barlow sert partout. Les touches
 * sont de toute façon en Barlow. (À compléter quand la police Rubik sera ajoutée aux ressources.)
 */

val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

/** La palette du clavier : les valeurs du croquis, de jour et de nuit. */
data class Palette(
    val fond: Color,
    val touche: Color,
    val fonction: Color,
    val trait: Color,
    val texte: Color,
    val pale: Color,
    val sourd: Color,
    val rouge: Color,
    val valider: Color,
    val texteValider: Color,
) {
    fun teinte(k: Color, part: Float = 0.22f) = Color(
        red = k.red * part + touche.red * (1 - part), green = k.green * part + touche.green * (1 - part),
        blue = k.blue * part + touche.blue * (1 - part), alpha = 1f,
    )
}

object Da {
    /** Jour : charbon chaud, Valider claire. */
    val Jour = Palette(
        fond = Color(0xFF131211), touche = Color(0xFF22201E), fonction = Color(0xFF1B1A18),
        trait = Color(0xFF2C2A27), texte = Color(0xFFECE7DE), pale = Color(0xFF9A948A), sourd = Color(0xFF6B665E),
        rouge = Color(0xFFE0372F), valider = Color(0xFFECE7DE), texteValider = Color(0xFF131211),
    )

    /** Nuit : les mêmes formes, tout plus sombre, l'œil atténué, le Valider en gris chaud. */
    val Nuit = Palette(
        fond = Color(0xFF0C0B0A), touche = Color(0xFF171614), fonction = Color(0xFF111010),
        trait = Color(0xFF211F1C), texte = Color(0xFFD8D3C9), pale = Color(0xFF7E786F), sourd = Color(0xFF55514A),
        rouge = Color(0xFFB4342E), valider = Color(0xFF3A3733), texteValider = Color(0xFFD8D3C9),
    )

    fun palette(nuit: Boolean) = if (nuit) Nuit else Jour
}

/** La hauteur (et la largeur) d'une cible tactile sur la planche de 1024 × 600 : 48 dp au moins une fois mise à l'échelle. */
val CIBLE = 60.dp
const val PLANCHE_LARGEUR = 1024f
const val PLANCHE_HAUTEUR = 600f

@Composable
fun Texte(
    t: String, taille: Int = 15, couleur: Color = Da.Jour.texte, poids: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, centre: Boolean = false,
) {
    Text(t, modifier, maxLines = lignes, overflow = TextOverflow.Ellipsis, style = TextStyle(
        color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Barlow,
        lineHeight = (taille * 1.22f).sp, textAlign = if (centre) TextAlign.Center else TextAlign.Start,
    ))
}

/**
 * L'œil d'Igor : l'anneau rouge et sa pupille (anneau 36/256, pupille 46/256). Il écoute pendant la dictée ; il SE
 * FERME dans un champ de mot de passe ([ferme] : une paupière, pas de pupille). [attenue] le ternit, la nuit.
 */
@Composable
fun Oeil(p: Palette, taille: Dp = 26.dp, ferme: Boolean = false, attenue: Boolean = false, modifier: Modifier = Modifier) {
    val k = if (attenue) p.rouge.copy(alpha = 0.55f) else p.rouge
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        if (ferme) {
            // Une paupière : un arc bas, pas de pupille (« Igor ne regarde pas »).
            drawCircle(k.copy(alpha = 0.35f), radius = s * 105f / 256f, style = Stroke(s * 22f / 256f))
        } else {
            drawCircle(k, radius = s * 105f / 256f, style = Stroke(s * 36f / 256f))
            drawCircle(k, radius = s * 46f / 256f)
        }
    }
}

/** Les pictogrammes monochromes qu'on tient à teinter nous-mêmes (pas des émojis colorés). */
object Pictos {
    const val MICRO = "M12,2A3,3 0 0,1 15,5V11A3,3 0 0,1 12,14A3,3 0 0,1 9,11V5A3,3 0 0,1 12,2M19,11C19,14.53 16.39,17.44 13,17.93V21H11V17.93C7.61,17.44 5,14.53 5,11H7A5,5 0 0,0 12,16A5,5 0 0,0 17,11H19Z"
}

@Composable
fun Picto(trace: String, couleur: Color, taille: Dp = 22.dp, modifier: Modifier = Modifier) {
    val chemin = remember(trace) { PathParser().parsePathString(trace).toPath() }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(chemin, couleur) }
    }
}

/** Une cible tactile : un bouton pour TalkBack, au moins [CIBLE] de côté. */
fun Modifier.cible(nom: String, actif: Boolean = true, onClick: () -> Unit): Modifier =
    this.defaultMinSize(minWidth = CIBLE, minHeight = CIBLE).clickable(enabled = actif, onClickLabel = nom, role = Role.Button, onClick = onClick)
