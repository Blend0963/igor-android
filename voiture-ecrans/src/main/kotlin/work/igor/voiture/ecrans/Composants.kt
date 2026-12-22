package work.igor.voiture.ecrans

import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.fondEcran
import work.igor.theme.melange
import work.igor.theme.verre
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * La DA d'Igor sur l'autoradio (croquis 57) : charbon chaud, Barlow, l'œil rouge. Les écrans sont dessinés sur une
 * planche de 1024 × 600 et mis à l'échelle de l'écran réel (1024 × 600 à 160 dpi : tel quel ; 1280 × 720 à 240 dpi :
 * 0,8). Une cible tactile fait 60 sur la planche, donc 48 dp au moins sur l'écran le plus serré.
 */

object Couleurs {
    // Le thème « verre fumé » (croquis 172) : toutes les valeurs viennent du socle (theme-ecrans, ThemeIgor).
    /** Le fond uni, là où un dégradé ne se pose pas ; l'écran entier porte `fondEcran(autoradio = true)`. */
    val fond = Teintes.fondAutoradio[1]
    val carte = Teintes.verreBas
    val carte2 = Teintes.verreHaut
    /** Le liseré, en valeur opaque (blanc à 7,5 % sur le verre). */
    val trait = melange(Color.White, Teintes.verreHaut, 0.075f)
    val texte = Teintes.texte
    val pale = Teintes.pale
    val sourd = Teintes.sourd
    val rouge = Teintes.rouge
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val violet = Teintes.violet
    /** La trace : la sarcelle du thème. */
    val cyan = Teintes.sarcelle
    val voile = Teintes.voile

    /** « color-mix(k p %, carte2) » du croquis : une tuile allumée. */
    fun teinte(k: Color, part: Float = 0.17f) = Color(
        red = k.red * part + carte2.red * (1 - part), green = k.green * part + carte2.green * (1 - part),
        blue = k.blue * part + carte2.blue * (1 - part), alpha = 1f,
    )

    fun de(n: Niveau): Color = when (n) {
        Niveau.Ok -> vert
        Niveau.Surveiller -> ambre
        Niveau.Alerte -> rouge
        Niveau.Inconnu -> pale
    }
}

val Barlow = Lettres.barlow

/** La hauteur (et la largeur) d'une cible tactile sur la planche : 48 dp au moins une fois mise à l'échelle. */
val CIBLE = 60.dp
const val PLANCHE_LARGEUR = 1024f
const val PLANCHE_HAUTEUR = 600f

/** L'échelle de la planche sur un écran de cette taille (en dp). */
fun echellePlanche(largeurDp: Float, hauteurDp: Float): Float = minOf(largeurDp / PLANCHE_LARGEUR, hauteurDp / PLANCHE_HAUTEUR)

/** Met le contenu à l'échelle de l'écran : dedans, les dp sont ceux de la planche du croquis, et le texte ne suit pas la taille de police d'Android. */
@Composable
fun Planche(contenu: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(fondEcran(autoradio = true))) {
        val d = LocalDensity.current
        val echelle = echellePlanche(maxWidth.value, maxHeight.value)
        // Le toucher d'Igor (un léger éclaircissement arrondi) au lieu du voile noir par défaut de Compose.
        CompositionLocalProvider(LocalDensity provides Density(d.density * echelle, 1f), LocalIndication provides ToucherIgor) {
            Box(Modifier.fillMaxSize()) { contenu() }
        }
    }
}

@Composable
fun Texte(
    t: String, taille: Int = 15, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, centre: Boolean = false,
) {
    Text(t, modifier, maxLines = lignes, overflow = TextOverflow.Ellipsis, style = styleTexte(taille, couleur, poids, centre))
}

/** Le style de [Texte], pour qui doit mesurer un texte avant de le poser. */
fun styleTexte(taille: Int = 15, couleur: Color = Couleurs.texte, poids: FontWeight = FontWeight.Normal, centre: Boolean = false) = TextStyle(
    color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Barlow,
    lineHeight = (taille * 1.22f).sp, textAlign = if (centre) TextAlign.Center else TextAlign.Start,
)

/** Un grand chiffre et son unité, posés sur la même ligne de base. */
@Composable
fun Grand(valeur: String, unite: String, taille: Int = 44, couleur: Color = Couleurs.texte, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(valeur, Modifier.alignByBaseline(), maxLines = 1, style = TextStyle(color = couleur, fontSize = taille.sp, fontWeight = FontWeight.Light, fontFamily = Lettres.rubik, lineHeight = taille.sp))
        if (unite.isNotEmpty()) {
            Text(unite, Modifier.alignByBaseline().padding(start = 5.dp), maxLines = 1, style = TextStyle(color = Couleurs.pale, fontSize = 15.sp, fontFamily = Barlow))
        }
    }
}

/** L'œil d'Igor : l'anneau rouge et sa pupille (anneau 36/256, pupille 46/256). */
@Composable
fun Oeil(taille: Dp = 26.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        drawCircle(Couleurs.rouge, radius = s * 105f / 256f, style = Stroke(s * 36f / 256f))
        drawCircle(Couleurs.rouge, radius = s * 46f / 256f)
    }
}

@Composable
fun Picto(i: Icone, couleur: Color = Couleurs.pale, taille: Dp = 22.dp, modifier: Modifier = Modifier) {
    PictoDeTrace(i.trace, couleur, taille, modifier)
}

/** Le pictogramme d'application que dessine un tracé plein d'origine (pour retrouver son dessin au trait). */
private val NOM_DU_TRACE: Map<String, String> by lazy {
    val r = work.igor.voiture.ecrans.route.TracesRoute
    Icone.entries.associate { it.trace to it.name } + mapOf(
        r.CHERCHER to "Route.CHERCHER", r.MAISON to "Route.MAISON", r.POMPE to "Route.POMPE", r.ETAPE to "Route.ETAPE", r.ROUTE to "Route.ROUTE",
        r.VOIX to "Route.VOIX", r.STOP to "Route.STOP", r.MICRO to "Route.MICRO", r.EFFACER to "Route.EFFACER", r.PLUIE to "Route.PLUIE",
    ) + work.igor.voiture.ecrans.igor.TraceIgor.entries.associate { it.trace to "Igor." + it.name }
}

/**
 * Un pictogramme d'un tracé 24 × 24. Si ce tracé est celui d'un pictogramme dont le croquis 172 donne le dessin au trait
 * ([IconesTrait]), c'est ce dessin qui est peint (trait de 1,9, bouts ronds) ; sinon le tracé plein, tel quel.
 */
@Composable
fun PictoDeTrace(trace: String, couleur: Color, taille: Dp, modifier: Modifier = Modifier) {
    val auTrait = remember(trace) { NOM_DU_TRACE[trace]?.let { IconesTrait.TRACES[it] } }
    val chemin = remember(trace) { PathParser().parsePathString(auTrait?.trait?.ifEmpty { "M0 0" } ?: trace).toPath() }
    val plein = remember(trace) { auTrait?.plein?.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (auTrait == null) drawPath(chemin, couleur)
            else {
                drawPath(chemin, couleur, style = androidx.compose.ui.graphics.drawscope.Stroke(IconesTrait.LARGEUR, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                if (plein != null) drawPath(plein, couleur)
            }
        }
    }
}

/** Une cible tactile : un bouton pour TalkBack, au moins [CIBLE] de côté ; touchée, elle s'éclaircit un peu ([ToucherIgor]). */
fun Modifier.cible(nom: String, actif: Boolean = true, onClick: () -> Unit): Modifier =
    this.defaultMinSize(minWidth = CIBLE, minHeight = CIBLE)
        .clickable(interactionSource = null, indication = ToucherIgor, enabled = actif, onClickLabel = nom, role = Role.Button, onClick = onClick)

/** Une carte : le fond d'un bloc. */
@Composable
fun Carte(modifier: Modifier = Modifier, bord: Color? = null, pointille: Boolean = false, contenu: @Composable ColumnScope.() -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    var m = modifier.verre(16.dp)
    if (bord != null) {
        m = if (pointille) m.drawBehind {
            drawRoundRect(bord, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        } else m.border(1.dp, bord, forme)
    }
    Column(m.padding(horizontal = 15.dp, vertical = 13.dp), content = contenu)
}

/** Le titre d'une carte, et ce qu'on dit à sa droite. */
@Composable
fun Titre(t: String, droite: String = "", couleurDroite: Color = Couleurs.pale, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Texte(t, 14, Couleurs.pale, FontWeight.Medium, lignes = 1)
        if (droite.isNotEmpty()) Texte(droite, 14, couleurDroite, lignes = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Une tuile : pictogramme, nom, détail. [k] : allumée dans cette couleur. [centre] : tout au milieu. */
@Composable
fun Tuile(
    nom: String, modifier: Modifier = Modifier, icone: Icone? = null, detail: String = "", k: Color? = null, centre: Boolean = false,
    oeil: Boolean = false, enLigne: Boolean = false, actif: Boolean = true, onClick: (() -> Unit)? = null,
) {
    val forme = RoundedCornerShape(14.dp)
    val fond = if (k != null) Couleurs.teinte(k) else Couleurs.carte2
    val bord = k?.copy(alpha = 0.65f) ?: Couleurs.trait
    var m = modifier.verre(14.dp, allume = k)
    if (onClick != null) m = m.cible(nom, actif, onClick)
    val couleurPicto = k ?: Couleurs.pale
    val couleurNom = if (actif) Couleurs.texte else Couleurs.sourd
    when {
        enLigne -> Row(m.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icone != null) Picto(icone, couleurPicto, 22.dp, Modifier.padding(end = 8.dp))
            Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1)
        }
        centre -> Column(m.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            if (oeil) Oeil(26.dp) else if (icone != null) Picto(icone, couleurPicto, 26.dp)
            Spacer(Modifier.height(6.dp))
            Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1, centre = true)
            if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 2, centre = true)
        }
        else -> Column(m.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            if (oeil) Oeil(22.dp) else if (icone != null) Picto(icone, couleurPicto, 22.dp)
            Column {
                Texte(nom, 15, couleurNom, FontWeight.Medium, lignes = 1)
                if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 2)
            }
        }
    }
}

/** Un bouton : contour sobre, ou coloré ([k]) pour celui qui compte. */
@Composable
fun Bouton(nom: String, icone: Icone? = null, k: Color? = null, modifier: Modifier = Modifier, actif: Boolean = true, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    val couleur = if (!actif) Couleurs.sourd else k ?: Couleurs.texte
    Row(
        modifier.verre(12.dp).then(if (actif && k != null) Modifier.border(1.dp, k.copy(alpha = 0.55f), forme) else Modifier)
            .cible(nom, actif, onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Picto(icone, couleur, 20.dp, Modifier.padding(end = if (nom.isEmpty()) 0.dp else 8.dp))
        if (nom.isNotEmpty()) Texte(nom, 15, couleur, lignes = 1)
    }
}

/** Un bouton qui ne porte qu'un pictogramme (musique) ; [nom] est dit par TalkBack. */
@Composable
fun BoutonPicto(nom: String, icone: Icone, k: Color? = null, modifier: Modifier = Modifier, large: Boolean = false, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Box(
        // [large] : la hauteur d'une cible, la largeur donnée par [modifier] (un poids dans une rangée).
        (if (large) modifier.height(CIBLE) else modifier.size(CIBLE)).verre(12.dp).then(if (k != null) Modifier.border(1.dp, k.copy(alpha = 0.55f), forme) else Modifier).cible(nom, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Picto(icone, k ?: Couleurs.texte, 22.dp) }
}

/** Un groupe de lignes (les réglages). */
@Composable
fun Groupe(modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().verre(16.dp).padding(horizontal = 16.dp), content = contenu)
}

@Composable
fun Filet() = Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))

/** Une ligne : un nom (et un détail dessous), une valeur ou autre chose à droite. Cliquable si [onClick]. */
@Composable
fun Ligne(
    nom: String, valeur: String = "", detail: String = "", couleurValeur: Color = Couleurs.pale, hauteur: Dp = CIBLE,
    icone: Icone? = null, couleurIcone: Color = Couleurs.pale, onClick: (() -> Unit)? = null, droite: (@Composable RowScope.() -> Unit)? = null,
) {
    var m = Modifier.fillMaxWidth().height(hauteur)
    if (onClick != null) m = m.cible(nom, onClick = onClick)
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) Picto(icone, couleurIcone, 20.dp, Modifier.padding(end = 10.dp))
        Column(Modifier.weight(1f)) {
            Texte(nom, 16, lignes = 1)
            if (detail.isNotEmpty()) Texte(detail, 13, Couleurs.pale, lignes = 1)
        }
        if (droite != null) droite() else if (valeur.isNotEmpty()) Texte(valeur, 15, couleurValeur, lignes = 1, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Une ligne à interrupteur : toute la ligne se touche. */
@Composable
fun LigneInterrupteur(nom: String, allume: Boolean, detail: String = "", onChange: (Boolean) -> Unit) {
    Ligne(nom, detail = detail, onClick = { onChange(!allume) }) { Bascule(allume) }
}

@Composable
fun Bascule(allume: Boolean) {
    Box(
        Modifier.padding(start = 12.dp).width(46.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(if (allume) Couleurs.vert else Couleurs.trait),
        contentAlignment = if (allume) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.padding(horizontal = 3.dp).size(20.dp).clip(CircleShape).background(if (allume) Couleurs.fond else Couleurs.pale)) }
}

@Composable
fun Pastille(couleur: Color, taille: Dp = 8.dp, modifier: Modifier = Modifier) = Box(modifier.size(taille).clip(CircleShape).background(couleur))

/** Une puce : un mot sur un fond discret, ou coloré. */
@Composable
fun Puce(t: String, k: Color? = null, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(9.dp)).background(if (k != null) Couleurs.teinte(k, 0.2f) else Couleurs.carte2).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Texte(t, 13, k ?: Couleurs.pale, lignes = 1)
    }
}

/** L'intitulé d'une section (majuscules espacées). */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) {
    Text(t.uppercase(), modifier, style = TextStyle(color = Couleurs.sourd, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Barlow, letterSpacing = 0.8.sp))
}
