package work.igor.telephone.coeur

import work.igor.theme.couleurVivante
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.creux
import work.igor.theme.verre

/*
 * La tenue du téléphone (croquis 172, planche A, « les règles ») : cartes de rayon 22, marge 20, écart 10 ; étiquette
 * en petites capitales, chiffre en Rubik léger ; boutons en pilule de 48 ; interrupteur ambre en marche, gris à
 * l'arrêt. Les pièces communes des écrans sont ici ; 1 px du croquis = 1 dp.
 */

internal val MARGE = 20.dp
internal val RAYON = 22.dp
internal val ECART = 10.dp

/** L'encre posée sur un aplat clair (segment choisi, puce choisie). */
internal val encreSurClair = Color(0xFF141516)
/** Les voiles blancs d'avant le croquis 175, gardés pour les rares aplats qui ne sont ni un relief ni un creux. */
internal val voile5 = Color.White.copy(alpha = 0.05f)
internal val voile6 = Color.White.copy(alpha = 0.06f)
internal val voile8 = Color.White.copy(alpha = 0.08f)

/** Les chiffres : Rubik léger, à chasse fixe. */
internal val chiffres = TextStyle(fontFamily = Lettres.rubik, fontWeight = FontWeight.Light, color = IgorColors.texte, fontFeatureSettings = "tnum")

/** L'étiquette d'une carte ou d'un groupe : petites capitales, son pictogramme devant, un détail à droite. */
@Composable
internal fun EtiquetteCarte(t: String, modifier: Modifier = Modifier, picto: String? = null, droite: String? = null, couleur: Color = IgorColors.pale) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (picto != null) { MdiIcon(picto, IgorColors.sourd, 15.dp); Spacer(Modifier.width(7.dp)) }
        Text(t.uppercase(java.util.Locale.FRENCH), style = txt.copy(fontSize = 11.sp, lineHeight = 14.sp, color = couleur, fontWeight = FontWeight.Medium, letterSpacing = 1.98.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        droite?.let { Text(it, style = txt.copy(fontSize = 12.5.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp, color = IgorColors.pale), maxLines = 1, modifier = Modifier.padding(start = 8.dp)) }
    }
}

/** Une carte de verre aux mesures du croquis (rayon 22, 16 × 18 de marge intérieure) ; [allume] : la couleur de son état. */
@Composable
internal fun CarteVerre(
    modifier: Modifier = Modifier, allume: Color? = null, haut: Dp = 16.dp, bas: Dp = 16.dp, onClick: (() -> Unit)? = null,
    sonne: Color? = null, contenu: @Composable ColumnScope.() -> Unit,
) {
    // [sonne] : la carte d'un réveil qui sonne (croquis 175, `.sonne`), sombre, cerclée de sa couleur ; ce n'est pas du verre.
    Column(modifier.fillMaxWidth().then(if (sonne != null) Modifier.carteSonne(RAYON, sonne) else Modifier.verre(RAYON, allume))
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
        .padding(start = 18.dp, end = 18.dp, top = haut, bottom = bas), content = contenu)
}

/** L'interrupteur du croquis (46 × 27) : ambre en marche, gris à l'arrêt. Le dessin seul : la ligne porte le geste. */
@Composable
internal fun Interrupteur(oui: Boolean, modifier: Modifier = Modifier, actif: Boolean = true, largeur: Dp = 46.dp, hauteur: Dp = 27.dp, course: Float? = null) {
    // Croquis 175 : une gorge en creux, une bille ronde unie (ambre en marche, grise à l'arrêt) à 3 du bord.
    // (La bille est posée à côté de la gorge, pas dedans : son ombre déborde du rail, comme sur le croquis.)
    // Croquis 176 : la bille roule dans son creux (220 ms) et s'allume en ambre en arrivant. [course] : pour une capture,
    // où la figer (0 à l'arrêt, 1 en marche).
    val roule = work.igor.theme.partGlissante(if (oui) 1f else 0f)
    val part = course ?: roule.value
    Box(modifier.size(largeur, hauteur), contentAlignment = androidx.compose.ui.BiasAlignment(2f * part - 1f, 0f)) {
        Box(Modifier.matchParentSize().creux(hauteur / 2))
        Box(Modifier.padding(3.dp).size(hauteur - 6.dp).bille(if (work.igor.commun.theme.Mouvement.billeArrivee(part)) billeMarche else billeArret, attenue = !actif))
    }
}

/** Une puce (un lieu, un filtre) : pilule de 34, la choisie en clair. */
@Composable
internal fun Puce(t: String, oui: Boolean, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(17.dp)
    Box(modifier.height(34.dp).clip(forme).background(couleurVivante(if (oui) IgorColors.texte else IgorColors.texte.copy(alpha = 0f))).then(if (oui) Modifier else Modifier.border(1.dp, Teintes.lisere, forme))
        .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(t, style = txt.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = couleurVivante(if (oui) encreSurClair else IgorColors.pale)), maxLines = 1)
    }
}

/**
 * Un anneau (le réveil, le minuteur) : sa piste, et l'arc ambre de [part] (1 = plein), parti du haut. Comme le dessin du
 * croquis (un cercle de rayon [rayon] dans un cadre de 120), le trait est en retrait du cadre : [taille] est le cadre.
 */
@Composable
internal fun Anneau(part: Float, taille: Dp, epais: Dp, modifier: Modifier = Modifier, couleur: Color = IgorColors.ambre, rayon: Float = 54f, contenu: @Composable BoxScope.() -> Unit) {
    Box(modifier.size(taille), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(taille)) {
            val e = epais.toPx()
            val cote = size.minDimension * rayon / 60f
            val coin = Offset((size.width - cote) / 2, (size.height - cote) / 2)
            drawArc(voile8, 0f, 360f, false, coin, Size(cote, cote), style = Stroke(e))
            if (part > 0f) drawArc(couleur, -90f, 360f * part.coerceIn(0f, 1f), false, coin, Size(cote, cote), style = Stroke(e, cap = StrokeCap.Round))
        }
        contenu()
    }
}

/** Un bouton rond de 42 (pause, fermer), au trait ; sa cible tactile est de 48. */
@Composable
internal fun BoutonRond(picto: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // La pastille n'est pas rognée par sa cible : les ombres de son relief débordent (croquis 175, `.cercle`).
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp).verre(21.dp), contentAlignment = Alignment.Center) {
            MdiIcon(picto, IgorColors.texte, 19.dp)
        }
        Box(Modifier.matchParentSize().semantics { contentDescription = description }.clip(CircleShape).clickable(role = Role.Button, onClick = onClick))
    }
}

/** Une ligne de [hauteur] dont la cible tactile reste de 48 : elle déborde, à parts égales, au-dessus et au-dessous. */
internal fun Modifier.cible48(hauteur: Dp): Modifier = layout { mesurable, c ->
    val p = mesurable.measure(c.copy(minHeight = 48.dp.roundToPx(), maxHeight = maxOf(c.maxHeight, 48.dp.roundToPx())))
    val h = hauteur.roundToPx()
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

/** Deux boutons de même largeur, à 10 l'un de l'autre. */
@Composable
internal fun RangBoutons(modifier: Modifier = Modifier, contenu: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ECART), verticalAlignment = Alignment.CenterVertically, content = contenu)
}
