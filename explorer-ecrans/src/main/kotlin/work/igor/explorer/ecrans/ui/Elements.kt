package work.igor.explorer.ecrans.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.theme.Teintes

/** Un texte d'Explorer : Barlow, couleur et taille du croquis. */
@Composable
fun Texte(
    t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier,
    poids: FontWeight = FontWeight.Normal, espacement: TextUnit = TextUnit.Unspecified, lignes: Int = Int.MAX_VALUE,
    hauteurLigne: TextUnit = TextUnit.Unspecified,
) = Text(t, modifier, style = TextStyle(fontFamily = Barlow, color = couleur, fontSize = taille, fontWeight = poids, letterSpacing = espacement, lineHeight = hauteurLigne),
    maxLines = lignes, overflow = if (lignes == 1) TextOverflow.Ellipsis else TextOverflow.Clip)


/** Le titre d'une section de panneau (« LE FOND », l'étiquette « eb » du croquis 172) : 11 sp, pâle, petites capitales espacées. */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) =
    Texte(t.uppercase(), Couleurs.pale, 11.sp, modifier.padding(start = 2.dp, top = 16.dp, end = 2.dp, bottom = 9.dp), FontWeight.Medium, espacement = 1.98.sp, lignes = 1)

/**
 * Un bouton de la carte (croquis 172, « e-out ») : 50 dp, coins de 17, en verre fumé. Plus de liseré de couleur :
 * [actif] ne se lit plus que dans le contenu (« 3D » ou « 2D », la cible en clair) et dans le nom du bouton.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun BoutonCarte(nom: String, actif: Boolean = false, modifier: Modifier = Modifier, taille: Dp = 50.dp, onClick: () -> Unit, contenu: @Composable () -> Unit) {
    Box(
        modifier.size(taille).verreCarte(RoundedCornerShape(17.dp))
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center,
    ) { Column(horizontalAlignment = Alignment.CenterHorizontally) { contenu() } }
}

/** L'interrupteur (croquis 172, « e-i ») : 44 × 26 ; allumé, il est ambre (« l'ambre dit allumé »), éteint, un bouton gris. */
@Composable
fun Interrupteur(allume: Boolean, nom: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(13.dp)
    Box(
        modifier.size(44.dp, 26.dp).clip(forme)
            .background(if (allume) Couleurs.ambre.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (allume) Couleurs.ambre.copy(alpha = 0.5f) else Teintes.lisere, forme)
            .clickable(role = Role.Switch) { onChange(!allume) }
            .semantics { contentDescription = nom; stateDescription = if (allume) "allumé" else "éteint" },
    ) {
        Box(Modifier.align(if (allume) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 4.dp)
            .size(18.dp).clip(CircleShape).background(if (allume) Couleurs.ambre else Color(0xFF77726A)))
    }
}

/**
 * L'écran a des coins arrondis : un bouton collé au coin y serait coupé. La marge suit le rayon du coin que
 * donne Android (12 et plus) ; 12 dp au moins (le croquis), et 12 dp tels quels avant Android 12.
 */
@Composable
fun margeDesCoins(): Dp {
    val vue = LocalView.current
    val densite = LocalDensity.current
    val rayon = if (Build.VERSION.SDK_INT >= 31) vue.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0 else 0
    // La part du rayon qui mord vers l'intérieur à 45° (1 − 1/√2), plus un peu d'air.
    val px = rayon * 0.3f
    return with(densite) { maxOf(12.dp, px.toDp() + 10.dp) }
}
