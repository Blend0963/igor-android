package work.igor.explorer.ecrans.sport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.BarlowSport
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Teinte
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.SolidColor
import work.igor.commun.theme.ThemeIgor
import work.igor.theme.Lettres
import work.igor.theme.Matiere
import work.igor.theme.Teintes
import work.igor.theme.creux
import work.igor.theme.verre

/**
 * La tenue d'Igor Sport (croquis 175, planches G et H) : la matière « verre et relief » en bleu nuit ([Matiere.Sport]),
 * l'orange de l'actif, les trois niveaux de texte du thème, les chiffres en Rubik. Les cartes, les cases, les pilules et
 * les boutons sortent en relief, sans filet ; les objets du casier et la barre d'onglets sont des plaques de verre ; ce
 * qui flotte sur la carte reste sombre et presque opaque. Les valeurs sont celles des planches (1 px = 1 dp).
 */
object TenueSport {
    /** L'orange d'Igor Sport (« --o » des planches) : l'actif du mode Sport, et lui seul. */
    val orange = work.igor.theme.Teintes.orange
    /** Le texte posé sur un verre orangé (onglet ou filtre choisi, étiquette d'un parcours). */
    val orangeClair = Color(0xFFFF9566)
    /** L'encre posée sur l'orange plein. */
    val encre = Color(0xFF1B0C04)
    val texte = Teintes.texte
    val pale = Teintes.pale
    val sourd = Teintes.sourd
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val sarcelle = Teintes.sarcelle
    val violet = Teintes.violet
    /** La piste rouge du balisage, adoucie pour le fond de nuit. */
    val pisteRouge = Color(0xFFD9606A)
    /** La matière d'Igor Sport : le bleu nuit du croquis 175. */
    val matiere = Matiere.Sport
    /** Le filet (« --sl ») d'un panneau posé sur la carte, d'un champ et d'une séparation : un bleu clair à 11,5 %. */
    val filet = Color(0x1DAAC3FF)
    /** Le ton du bas d'un relief (les fonds unis posés à la main). */
    val carte = Matiere.Sport.bosseBas
    /** Le ton du haut d'un relief, opaque (les fonds unis). */
    val carteUnie = Matiere.Sport.bosseHaut
    /** Une case posée dans une carte : du blanc à 4 %. */
    val case = Color(0x0AFFFFFF)
    /** Le fond d'une jauge fine (4 dp) : le creux et son ombre intérieure, qui la couvre presque toute. */
    val rail = Color(0xFF0B0F19)
    /** Le fond d'un panneau posé sur la carte du monde : la nuit à 92 %. */
    val flottant = Color(0xEB0C1322)
    val nuit = Color(0xFF0C1322)
    /** La matière unie d'une page, sans ses lueurs (pour le fond complet, voir [fondSport]). */
    val fond: Brush = SolidColor(Matiere.Sport.fond)
    /** Le fond d'une feuille qui monte du bas. */
    val feuille = Brush.verticalGradient(listOf(Color(0xFF172238), Color(0xFF0C1322)))
    /** Le filet du haut d'un panneau montant (planche H) : bleu clair à 20 %. */
    val filetFeuille = Color(0x33AAC3FF)
    /** Le bouton principal : l'orange, plus clair en haut. */
    val plein = Brush.verticalGradient(listOf(Color(0xFFFF7A40), Color(0xFFF25A1C)))
    /** La rampe d'une mesure le long d'un tracé : bleu lent, sarcelle, ambre, orange rapide. */
    val rampe = listOf(bleu, sarcelle, ambre, orange)
    /** Les neutres d'Explorer (panneaux partagés, boutons de la carte) vus depuis Igor Sport. */
    val teinte = Teinte(Color(0xFF0E1627), Color(0xFF121B2E), Color(0xFF1A2338), filet, texte, pale, sourd)
}

/** Le fond d'une page d'Igor Sport : la matière bleu nuit, une lueur orange en haut à gauche, une bleue en bas à droite. */
fun Modifier.fondSport(): Modifier = drawBehind {
    drawRect(Matiere.Sport.fond)
    // Les deux lueurs de la planche G : des ellipses dégradées, éteintes à 72 % de leur rayon (aucun flou).
    fun lueur(c: Color, cx: Float, cy: Float, rx: Float, ry: Float) = scale(1f, ry / rx, Offset(cx, cy)) {
        drawCircle(Brush.radialGradient(0f to c, 0.72f to c.copy(alpha = 0f), 1f to c.copy(alpha = 0f), center = Offset(cx, cy), radius = rx), rx, Offset(cx, cy))
    }
    lueur(Matiere.Sport.lueurHaut, 0f, size.height * 0.22f, size.width * 0.75f, size.height * 0.34f)
    lueur(Matiere.Sport.lueurBas, size.width, size.height * 0.80f, size.width * 0.80f, size.height * 0.40f)
}

/**
 * L'ombre d'une boîte, sans flou (l'autoradio) : des rectangles arrondis de plus en plus larges, qui s'additionnent.
 * Comme en CSS : décalée de ([dx], [dy]), fondue sur [flou], agrandie de [etendue] (négative : rentrée), et dessinée
 * seulement HORS de la forme, pour ne pas assombrir une pièce de verre qui laisse voir le fond.
 */
internal fun DrawScope.ombreBoite(c: Color, dx: Float, dy: Float, flou: Float, etendue: Float, rayon: Float) {
    // Assez de paliers pour que les marches ne se voient pas, même sur une carte de jour.
    val n = (flou / 2.dp.toPx()).toInt().coerceIn(5, 14)
    val part = c.copy(alpha = c.alpha / n)
    val forme = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rayon))) }
    clipPath(forme, ClipOp.Difference) {
        for (t in ThemeIgor.paliers(n)) {
            val g = etendue + flou * (t.toFloat() - 0.4f)
            val l = size.width + 2 * g; val h = size.height + 2 * g
            if (l > 0f && h > 0f) drawRoundRect(part, Offset(dx - g, dy - g), Size(l, h), CornerRadius((rayon + g).coerceAtLeast(0f)))
        }
    }
}

/** Les deux ombres du relief doux (« --relief-doux ») autour d'une pièce dont le fond n'est pas le relief (pilule choisie, équipement). */
fun Modifier.ombresDouces(rayon: Dp): Modifier = drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombreBoite(Color(0x85000000), 4.dp.toPx(), 4.dp.toPx(), 9.dp.toPx(), 0f, r)
    ombreBoite(Matiere.Sport.lumiere, -3.dp.toPx(), -3.dp.toPx(), 8.dp.toPx(), 0f, r)
}

/** Le bouton plein d'Igor Sport : l'orange, plus clair en haut, son reflet d'un pixel et sa lueur orange dessous. */
fun Modifier.pleinSport(rayon: Dp): Modifier = drawBehind {
    ombreBoite(Teintes.orange.copy(alpha = 0.65f), 0f, 12.dp.toPx(), 24.dp.toPx(), -10.dp.toPx(), rayon.toPx().coerceAtMost(size.minDimension / 2))
}.clip(RoundedCornerShape(rayon)).background(TenueSport.plein).drawWithContent {
    drawContent()
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    drawRect(Color(0x4DFFFFFF), Offset(r, 0f), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
}

/** La discipline choisie sur le rail de la carte : un rond orange uni et sa lueur dessous. */
fun Modifier.rondActif(): Modifier = drawBehind {
    ombreBoite(Teintes.orange.copy(alpha = 0.7f), 0f, 8.dp.toPx(), 18.dp.toPx(), -6.dp.toPx(), size.minDimension / 2)
}.clip(CircleShape).background(TenueSport.orange)

/** Le verre clair (« --verre-b ») : du blanc à 15 % en haut à gauche, à 4 % en bas à droite, à 160°. */
private fun DrawScope.verreClair() {
    val a = Math.toRadians(160.0); val dx = kotlin.math.sin(a).toFloat(); val dy = -kotlin.math.cos(a).toFloat()
    val demi = (kotlin.math.abs(size.width * dx) + kotlin.math.abs(size.height * dy)) / 2
    val c = Offset(size.width / 2, size.height / 2)
    drawRect(Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x0AFFFFFF)), Offset(c.x - dx * demi, c.y - dy * demi), Offset(c.x + dx * demi, c.y + dy * demi)))
}

/**
 * Une plaque de VERRE d'Igor Sport (un objet du casier) : le fond de la page se voit au travers, éclairci (verre clair et
 * voile bleuté), la couleur [c] du palier part du coin haut gauche ([forceHalo]) et luit autour ; un filet, un reflet en
 * haut, une ombre dessous.
 */
fun Modifier.plaqueSport(rayon: Dp = 22.dp, c: Color = Color(0xFF9A948A), forceHalo: Float = 0.14f): Modifier {
    val forme = RoundedCornerShape(rayon)
    return drawBehind {
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
        ombreBoite(Color(0xB3000000), 0f, 16.dp.toPx(), 30.dp.toPx(), -14.dp.toPx(), r)
        ombreBoite(c.copy(alpha = 0.55f), 0f, 0f, 26.dp.toPx(), -8.dp.toPx(), r)
    }.clip(forme).drawBehind {
        verreClair()
        drawRect(Brush.verticalGradient(listOf(Color(0x1796B2FF), Color(0x0896B2FF))))
        if (forceHalo > 0f) scale(1f, (0.7f * size.height) / (1.3f * size.width), Offset.Zero) {
            drawCircle(Brush.radialGradient(0f to c.copy(alpha = forceHalo), 0.58f to Color.Transparent, center = Offset.Zero, radius = 1.3f * size.width), 1.3f * size.width, Offset.Zero)
        }
    }.border(1.dp, TenueSport.filet, forme).drawWithContent {
        drawContent()
        val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
        drawRect(Color(0x42FFFFFF), Offset(r, 1.dp.toPx()), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
    }
}

/**
 * La barre d'onglets : une plaque de verre, son filet et son reflet en haut. Elle passe devant la carte du monde : elle
 * est donc opaque, aux teintes que la plaque prend sur le fond de la page (plus bleue à droite, où est la lueur).
 */
fun Modifier.barreDeVerre(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF343A48), Color(0xFF2C303B))))
    drawRect(Brush.horizontalGradient(0.35f to Color.Transparent, 1f to Color(0x2B1E3C82)))
    drawRect(Color(0xFF3A4154), Offset.Zero, Size(size.width, 1.dp.toPx()))
    drawRect(Color(0xFF636B78), Offset(0f, 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
}

/**
 * Une carte d'Igor Sport : un RELIEF bleu nuit, sans filet (deux ombres). [halo] : la couleur qui part du coin haut
 * gauche ; [bord] : le liseré d'une carte active. Le filet neutre ne se dessine plus.
 */
fun Modifier.verreSport(rayon: Dp = 22.dp, bord: Color = TenueSport.filet, halo: Color? = null, forceHalo: Float = 0.14f): Modifier {
    val forme = RoundedCornerShape(rayon)
    return verre(rayon, matiere = Matiere.Sport)
        .then(if (halo == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(0f to halo.copy(alpha = forceHalo), 0.58f to Color.Transparent, center = Offset.Zero, radius = size.maxDimension * 1.3f))
        })
        .then(if (bord == TenueSport.filet) Modifier else Modifier.border(1.dp, bord, forme))
}

/** Un creux d'Igor Sport : un champ de saisie, une gorge. [bord] : le liseré de ce qui est rempli ou actif. */
fun Modifier.creuxSport(rayon: Dp, bord: Color? = null): Modifier =
    creux(rayon, Matiere.Sport).then(if (bord == null) Modifier else Modifier.border(1.dp, bord, RoundedCornerShape(rayon)))

/**
 * Un panneau posé sur la carte du monde (« h-fl ») : la nuit à 92 %, sombre et lisible même sur une carte de jour, son
 * filet, un reflet d'un pixel en haut, une ombre dessous.
 */
fun Modifier.flottant(rayon: Dp, bord: Color = TenueSport.filet): Modifier {
    val forme = RoundedCornerShape(rayon)
    return drawBehind { ombreBoite(Color.Black, 0f, 14.dp.toPx(), 28.dp.toPx(), -14.dp.toPx(), rayon.toPx().coerceAtMost(size.minDimension / 2)) }
        .clip(forme).background(TenueSport.flottant).border(1.dp, bord, forme)
        .drawWithContent {
            drawContent()
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            drawRect(Color(0x0FFFFFFF), Offset(r, 1.dp.toPx()), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
        }
}

/** Un titre, un onglet ou un bouton d'Igor Sport : Barlow condensé italique, en capitales. */
@Composable
fun TitreSport(t: String, couleur: Color = TenueSport.texte, taille: TextUnit = 19.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, espace: TextUnit = 0.02.em) =
    Text(t.uppercase(), modifier, style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, fontSize = taille,
        color = couleur, letterSpacing = espace, lineHeight = taille * 1.1f), maxLines = lignes, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** Une étiquette de structure : petites capitales espacées, avec son pictogramme. */
@Composable
fun Etiquette(t: String, modifier: Modifier = Modifier, couleur: Color = TenueSport.pale, picto: String? = null, teintePicto: Color = TenueSport.sourd, taille: TextUnit = 11.sp, espace: TextUnit = 0.18.em) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        picto?.let { PictoSport(it, teintePicto, 15.dp, Modifier.padding(end = 7.dp)) }
        Text(t.uppercase(), style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = taille, color = couleur, letterSpacing = espace, lineHeight = taille * 1.2f),
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }

/** Un chiffre : Rubik, chasse fixe. */
@Composable
fun Chiffre(t: String, taille: TextUnit, couleur: Color = TenueSport.texte, modifier: Modifier = Modifier, poids: FontWeight = FontWeight.Normal, serre: Boolean = false) =
    Text(t, modifier, style = TextStyle(fontFamily = Lettres.rubik, fontWeight = poids, fontSize = taille, color = couleur, fontFeatureSettings = "tnum",
        letterSpacing = if (serre) (-0.02).em else 0.em, lineHeight = taille * 1.15f), maxLines = 1)

/** Le texte courant d'Igor Sport : Barlow. */
@Composable
fun Courant(t: String, couleur: Color = TenueSport.pale, taille: TextUnit = 13.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, poids: FontWeight = FontWeight.Normal) =
    Text(t, modifier, style = TextStyle(fontFamily = Barlow, fontWeight = poids, fontSize = taille, color = couleur, lineHeight = taille * 1.36f), maxLines = lignes,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** Un pictogramme au trait d'Igor Sport (PictosSportTrait) ; un nom absent garde le dessin d'Explorer. */
@Composable
fun PictoSport(nom: String, teinte: Color, taille: Dp = 22.dp, modifier: Modifier = Modifier, largeur: Float = PictosSportTrait.LARGEUR) {
    val trait = remember(nom) { PictosSportTrait.TRACES[nom]?.let { PathParser().parsePathString(it).toPath() } }
    if (trait == null) { Picto(nom, teinte, taille, modifier); return }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(trait, teinte, style = Stroke(largeur, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** L'œil d'Igor des planches : un anneau fin et sa pupille, rouges. */
@Composable
fun OeilSport(taille: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val t = 2.dp.toPx() * size.minDimension / 22.dp.toPx().coerceAtLeast(1f)
        drawCircle(Teintes.rouge, radius = size.minDimension / 2 - t / 2, style = Stroke(t))
        drawCircle(Teintes.rouge, radius = size.minDimension * 7f / 44f)
    }
}

/** Une jauge fine (4 dp) : la part faite dans [couleur], le reste à peine visible. */
@Composable
fun JaugeFine(part: Float, modifier: Modifier = Modifier, couleur: Color = TenueSport.orange, hauteur: Dp = 4.dp) {
    Box(modifier.fillMaxWidth().height(hauteur).clip(RoundedCornerShape(2.dp)).background(TenueSport.rail)) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(couleur))
    }
}

/**
 * Une pilule (filtre, onglet, étiquette) : en relief au repos, en verre orangé quand elle est [choisie]. [plein] :
 * l'aplat d'une étiquette (l'orange de la discipline, ou une autre couleur claire). [petite] : 26 dp au lieu de 34.
 * Une pilule qui se touche garde une cible de 48 dp de haut.
 */
@Composable
fun Pilule(
    t: String, modifier: Modifier = Modifier, choisie: Boolean = false, petite: Boolean = false, plein: Color? = null, picto: String? = null,
    onClick: (() -> Unit)? = null, avant: (@Composable () -> Unit)? = null,
) {
    val h = if (petite) 26.dp else 34.dp
    val forme = RoundedCornerShape(h / 2)
    val encre = when { plein == TenueSport.orange -> TenueSport.encre; plein != null -> Color(0xFF141516); choisie -> TenueSport.orangeClair; else -> TenueSport.pale }
    val corps = Modifier.height(h)
        .then(when {
            plein != null -> Modifier.ombresDouces(h / 2).clip(forme).background(plein)
            choisie -> Modifier.ombresDouces(h / 2).clip(forme).background(TenueSport.orange.copy(alpha = 0.15f)).border(1.dp, TenueSport.orange.copy(alpha = 0.55f), forme)
            else -> Modifier.verre(h / 2, matiere = Matiere.Sport)
        })
        .padding(horizontal = if (petite) 10.dp else 14.dp)
    val contenu: @Composable () -> Unit = {
        Row(corps, verticalAlignment = Alignment.CenterVertically) {
            avant?.invoke()
            picto?.let { PictoSport(it, encre, 13.dp, Modifier.padding(end = 6.dp)) }
            TitreSport(t, encre, if (petite) 12.5.sp else 14.sp, lignes = 1, espace = 0.05.em)
        }
    }
    if (onClick == null) Box(modifier) { contenu() }
    else Box(modifier.height(48.dp).clickable(role = Role.Tab, onClick = onClick).semantics { selected = choisie }, contentAlignment = Alignment.Center) { contenu() }
}

/**
 * Une case de mesure (« DISTANCE 14,2 km ») : l'intitulé en petites capitales, la valeur en Rubik, l'unité en petit.
 * [marge] : la marge de gauche (plus étroite quand quatre cases tiennent sur une ligne du volet d'une séance).
 */
@Composable
fun CaseMesure(titre: String, valeur: String, modifier: Modifier = Modifier, unite: String? = null, couleur: Color = TenueSport.texte, sport: Boolean = false, marge: Dp = 11.dp) {
    Column(modifier.verre(14.dp, matiere = Matiere.Sport).padding(start = marge, end = 8.dp, top = 9.dp, bottom = 10.dp)) {
        Etiquette(titre, taille = 10.sp, espace = 0.14.em)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            if (sport) TitreSport(valeur, couleur, 17.sp, lignes = 1) else Chiffre(valeur, 18.sp, couleur)
            unite?.let { Courant(it, TenueSport.pale, 12.sp, Modifier.padding(start = 3.dp, bottom = 1.dp), lignes = 1) }
        }
    }
}

/** Sépare « 14,2 km » en sa valeur et son unité (la dernière partie, si elle ne porte pas de chiffre). */
fun valeurEtUnite(t: String): Pair<String, String?> {
    val i = t.lastIndexOf(' ')
    if (i <= 0) return t to null
    val u = t.substring(i + 1)
    val avant = t.substring(0, i)
    return if (u.any(Char::isDigit) || u.length > 3 || avant.none(Char::isDigit) || avant.endsWith(" h")) t to null else avant to u
}

/**
 * Un bouton d'Igor Sport (52 dp, en pilule) : [principal], l'orange plein en relief, un seul par écran ; sinon un relief.
 * « → » dans le texte devient la flèche au trait ; [picto] se pose devant.
 */
@Composable
fun BoutonTenue(t: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = true, hauteur: Dp = 52.dp, picto: String? = null, onClick: () -> Unit) {
    val encre = if (principal) TenueSport.encre else TenueSport.texte
    val court = hauteur < 48.dp
    val retour = picto == "chevron-left"
    // Le bouton prend la largeur qu'on lui donne (poids, pleine largeur) ; sinon celle de son texte.
    Box(modifier.height(if (court) 48.dp else hauteur).clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center, propagateMinConstraints = true) {
        Row(Modifier.requiredHeight(hauteur)
            .then(if (principal) Modifier.pleinSport(hauteur / 2) else Modifier.verre(hauteur / 2, matiere = Matiere.Sport))
            .then(if (actif) Modifier else Modifier.drawWithContent { drawContent(); drawRect(Color(0x99080C16)) })
            // Les marges de la planche : 20 ; 16 pour un bouton court ; « Retour » serre son chevron (8 à gauche, 14 à droite).
            .padding(start = if (retour) 8.dp else if (court) 16.dp else 20.dp, end = if (retour) 14.dp else if (court) 16.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            picto?.let { PictoSport(it, encre, 18.dp, Modifier.padding(end = if (retour) 3.dp else 9.dp)) }
            val bouts = t.split("→").map { it.trim() }
            bouts.forEachIndexed { i, b ->
                if (i > 0) PictoSport("fleche", encre, 18.dp, Modifier.padding(horizontal = if (b.isEmpty() || bouts[i - 1].isEmpty()) 0.dp else 9.dp).padding(end = if (bouts[i - 1].isEmpty()) 9.dp else 0.dp))
                if (b.isNotEmpty()) TitreSport(b, encre, if (court) 14.sp else 16.sp, lignes = 1, espace = 0.07.em)
            }
        }
    }
}

/** L'interrupteur d'Igor Sport (50 × 30) : allumé, un verre orangé, son liseré et la bille orange ; éteint, une gorge en creux et une bille grise. */
@Composable
fun InterrupteurSport(allume: Boolean, nom: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(15.dp)
    Box(modifier.size(58.dp, 48.dp).clickable(role = Role.Switch) { onChange(!allume) }
        .semantics { contentDescription = nom; stateDescription = if (allume) "allumé" else "éteint" }, contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(50.dp, 30.dp)
            .then(if (allume) Modifier.clip(forme).background(TenueSport.orange.copy(alpha = 0.24f)).border(1.dp, TenueSport.orange.copy(alpha = 0.6f), forme) else Modifier.creux(15.dp, Matiere.Sport))) {
            Box(Modifier.align(if (allume) Alignment.CenterEnd else Alignment.CenterStart).offset(x = if (allume) (-4).dp else 4.dp)
                .size(22.dp).clip(CircleShape).background(if (allume) TenueSport.orange else TenueSport.sourd))
        }
    }
}

/** Des choix côte à côte, neutres, sur un fond assombri et son filet : la case choisie simplement plus claire. [etendu] : les cases se partagent la largeur. */
@Composable
fun SegmentsSport(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, etendu: Boolean = false, onChoix: (Int) -> Unit) {
    val forme = RoundedCornerShape(15.dp)
    Row(modifier.fillMaxWidth().clip(forme).background(Color(0x38000000)).border(1.dp, TenueSport.filet, forme).padding(4.dp)
        .then(if (etendu) Modifier else Modifier.horizontalScroll(rememberScrollState())), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        noms.forEachIndexed { i, n ->
            val oui = i == choisi
            Box((if (etendu) Modifier.weight(1f) else Modifier).height(34.dp).clip(RoundedCornerShape(11.dp)).background(if (oui) Color(0x1CFFFFFF) else Color.Transparent)
                .clickable(role = Role.Tab) { onChoix(i) }.semantics { selected = oui }.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                Courant(n, if (oui) TenueSport.texte else TenueSport.pale, 14.sp, lignes = 1, poids = FontWeight.Medium)
            }
        }
    }
}

/** La glissière d'Igor Sport (planche H) : un fil de 4 dp, la part réglée claire, un bouton rond. Le geste est celui de Material. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GlissiereSport(valeur: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, plage: ClosedFloatingPointRange<Float> = 0f..1f, pas: Int = 0) {
    androidx.compose.material3.Slider(valeur, onChange, modifier, valueRange = plage, steps = pas,
        thumb = { Box(Modifier.size(20.dp).drawBehind { ombreBoite(Color(0x80000000), 0f, 4.dp.toPx(), 10.dp.toPx(), 0f, size.minDimension / 2) }.clip(CircleShape).background(TenueSport.texte)) },
        track = { e ->
            val part = ((e.value - e.valueRange.start) / (e.valueRange.endInclusive - e.valueRange.start).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x17FFFFFF))) {
                Box(Modifier.fillMaxWidth(part).height(4.dp).background(TenueSport.texte.copy(alpha = 0.55f)))
            }
        })
}

/** Un bouton flottant de la carte d'une séance (50 × 50, coins de 17) ; [actif] : le filet orange de l'état. */
@Composable
fun BoutonFlottant(nom: String, modifier: Modifier = Modifier, actif: Boolean = false, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Box(modifier.size(50.dp).flottant(17.dp, if (actif) TenueSport.orange.copy(alpha = 0.5f) else TenueSport.filet)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) { contenu() }

/** Une ligne qui mène ailleurs (planche H) : un filet au-dessus, le texte, un chevron ; 48 dp au doigt. */
@Composable
fun LienSport(t: String, modifier: Modifier = Modifier, filet: Boolean = true, onClick: () -> Unit) =
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        if (filet) Box(Modifier.fillMaxWidth().height(1.dp).background(TenueSport.filet))
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Courant(t, TenueSport.texte, 16.sp, Modifier.weight(1f), lignes = 1, poids = FontWeight.Medium)
            PictoSport("chevron-right", TenueSport.sourd, 18.dp)
        }
    }
