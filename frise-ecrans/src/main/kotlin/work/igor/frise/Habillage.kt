package work.igor.frise

import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/*
 * Ce que chaque écran apporte à la frise et à ses vignettes : sa police (Barlow, chargée par le module de l'écran), la
 * taille de ses cibles tactiles (60 sur la planche de l'autoradio, 48 dp sur le téléphone), son toucher et sa barre
 * qui se vide. Le reste (formes, couleurs, textes) est le même partout.
 */

/** La palette d'Igor (les valeurs de `PaletteExplorer` et des `Couleurs` de l'autoradio, identiques). */
object CouleursFrise {
    val fond = Color(0xFF131211)
    val carte = Color(0xFF1B1A18)
    val carte2 = Color(0xFF22201E)
    val trait = Color(0xFF2C2A27)
    val texte = Color(0xFFECE7DE)
    val pale = Color(0xFF9A948A)
    val sourd = Color(0xFF6B665E)
    val rouge = Color(0xFFE0372F)
    val ambre = Color(0xFFE2A94A)
    val vert = Color(0xFF5CC28F)
    val bleu = Color(0xFF6CC4F5)
    val violet = Color(0xFFB48CE0)
    val cyan = Color(0xFF59D0E0)

    /** « color-mix(k p %, carte2) » du croquis : une tuile teintée. */
    fun teinte(k: Color, part: Float = 0.17f) = Color(
        red = k.red * part + carte2.red * (1 - part), green = k.green * part + carte2.green * (1 - part),
        blue = k.blue * part + carte2.blue * (1 - part), alpha = 1f,
    )
}

/** L'habillage propre à un écran. [barre] : la barre qui se vide (part de 0 à 1, teinte, place). */
class HabillageFrise(
    val police: FontFamily,
    val cible: Dp,
    val indication: Indication?,
    val barre: @Composable (part: Float, teinte: Color, modifier: Modifier) -> Unit,
)

/** Une cible tactile : un bouton pour TalkBack, au moins [HabillageFrise.cible] de côté, avec le toucher de l'écran. */
fun Modifier.cibleFrise(h: HabillageFrise, nom: String, onClick: () -> Unit): Modifier =
    this.defaultMinSize(minWidth = h.cible, minHeight = h.cible)
        .clickable(interactionSource = null, indication = h.indication, onClickLabel = nom, role = Role.Button, onClick = onClick)

/** Un texte de la frise (le `Texte` de l'autoradio : interligne 1,22, points de suspension). */
@Composable
internal fun TexteFrise(
    t: String, taille: Int, couleur: Color, police: FontFamily, poids: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE,
) {
    Text(t, modifier, maxLines = lignes, overflow = TextOverflow.Ellipsis, style = TextStyle(
        color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = police, lineHeight = (taille * 1.22f).sp, textAlign = TextAlign.Start,
    ))
}
