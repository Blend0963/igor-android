package work.igor.explorer.ecrans.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Un texte d'Explorer : Barlow, couleur et taille du croquis. */
@Composable
fun Texte(
    t: String, couleur: Color = Couleurs.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier,
    poids: FontWeight = FontWeight.Normal, espacement: TextUnit = TextUnit.Unspecified, lignes: Int = Int.MAX_VALUE,
) = Text(t, modifier, style = TextStyle(fontFamily = Barlow, color = couleur, fontSize = taille, fontWeight = poids, letterSpacing = espacement), maxLines = lignes)


/** Le titre d'une section de panneau (« FOND DE CARTE ») : 12 sp, sourd, capitales espacées. */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) =
    Texte(t.uppercase(), Couleurs.sourd, 12.sp, modifier.padding(start = 2.dp, top = 12.dp, end = 2.dp, bottom = 8.dp), FontWeight.Medium, espacement = 0.72.sp)

/**
 * Un bouton rond de la carte (« fab » du croquis : 48 dp, coins de 14, voile sombre, filet) ; [actif] : filet rouge.
 */
@Composable
fun BoutonCarte(nom: String, actif: Boolean = false, modifier: Modifier = Modifier, taille: Dp = 48.dp, onClick: () -> Unit, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Box(
        modifier.size(taille).clip(forme).background(Couleurs.carteVoile)
            .border(1.dp, if (actif) Couleurs.accent.copy(alpha = 0x88 / 255f) else Couleurs.trait, forme)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center,
    ) { Column(horizontalAlignment = Alignment.CenterHorizontally) { contenu() } }
}

/** L'interrupteur des réglages de l'application (croquis : 42 × 24, vert allumé, filet éteint). */
@Composable
fun Interrupteur(allume: Boolean, nom: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(42.dp, 24.dp).clip(RoundedCornerShape(12.dp)).background(if (allume) Couleurs.accent else Couleurs.trait)
            .clickable(role = Role.Switch) { onChange(!allume) }
            .semantics { contentDescription = nom; stateDescription = if (allume) "allumé" else "éteint" },
    ) {
        Box(Modifier.align(if (allume) Alignment.CenterEnd else Alignment.CenterStart).offset(x = if (allume) (-3).dp else 3.dp)
            .size(18.dp).clip(CircleShape).background(if (allume) Couleurs.accentEncre else Couleurs.pale))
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
