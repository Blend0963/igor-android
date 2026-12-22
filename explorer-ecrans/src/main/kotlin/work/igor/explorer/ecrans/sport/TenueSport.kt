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
import work.igor.theme.Lettres
import work.igor.theme.Teintes

/**
 * La tenue d'Igor Sport (croquis 172, planches G et H) : le fond bleu nuit, le verre fumé teinté de bleu, l'orange de
 * l'actif, les trois niveaux de texte du thème, les chiffres en Rubik. Les valeurs sont celles des planches (1 px = 1 dp).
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
    /** Le filet des cartes et des panneaux : un bleu clair à 11,5 %. */
    val filet = Color(0x1DAAC3FF)
    /** Le fond d'une carte, sous son voile de verre. */
    val carte = Color(0xFF101829)
    /** La carte sous son voile, opaque (les fonds unis). */
    val carteUnie = Color(0xFF182136)
    /** Une case posée dans une carte : du blanc à 4 %. */
    val case = Color(0x0AFFFFFF)
    /** Le fond d'un panneau posé sur la carte du monde. */
    val flottant = Color(0xEB0C1322)
    val nuit = Color(0xFF0C1322)
    /** Le fond d'une page : le dégradé bleu nuit. */
    val fond = Brush.verticalGradient(0f to Color(0xFF18243C), 0.4f to Color(0xFF0E1627), 1f to Color(0xFF080C16))
    /** Le fond d'une feuille qui monte du bas. */
    val feuille = Brush.verticalGradient(listOf(Color(0xFF172238), Color(0xFF0C1322)))
    /** Le bouton principal : l'orange, plus clair en haut. */
    val plein = Brush.verticalGradient(listOf(Color(0xFFFF7A40), Color(0xFFF25A1C)))
    /** La rampe d'une mesure le long d'un tracé : bleu lent, sarcelle, ambre, orange rapide. */
    val rampe = listOf(bleu, sarcelle, ambre, orange)
    /** Les neutres d'Explorer (panneaux partagés, boutons de la carte) vus depuis Igor Sport. */
    val teinte = Teinte(Color(0xFF0E1627), Color(0xFF121B2E), Color(0xFF1A2338), filet, texte, pale, sourd)
}

/** Une carte d'Igor Sport : le verre bleu nuit, son filet et son reflet ; [halo] : la couleur qui part du coin haut gauche. */
fun Modifier.verreSport(rayon: Dp = 22.dp, bord: Color = TenueSport.filet, halo: Color? = null, forceHalo: Float = 0.14f): Modifier {
    val forme = RoundedCornerShape(rayon)
    return clip(forme).background(TenueSport.carte)
        .background(Brush.verticalGradient(listOf(Color(0x1796B2FF), Color(0x0896B2FF))))
        .then(if (halo == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(0f to halo.copy(alpha = forceHalo), 0.58f to Color.Transparent, center = Offset.Zero, radius = size.maxDimension * 1.3f))
        })
        .border(1.dp, bord, forme)
        .drawWithContent {
            drawContent()
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            drawRect(Color(0x12FFFFFF), Offset(r, 1.dp.toPx()), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
        }
}

/** Un panneau posé sur la carte du monde : la nuit presque opaque, le même filet. */
fun Modifier.flottant(rayon: Dp, bord: Color = TenueSport.filet): Modifier {
    val forme = RoundedCornerShape(rayon)
    return clip(forme).background(TenueSport.flottant).border(1.dp, bord, forme)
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
    Box(modifier.fillMaxWidth().height(hauteur).clip(RoundedCornerShape(2.dp)).background(Color(0x14FFFFFF))) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(couleur))
    }
}

/**
 * Une pilule (filtre, onglet, étiquette) : en verre au repos, en verre orangé quand elle est [choisie]. [plein] :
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
    val corps = Modifier.height(h).clip(forme)
        .background(plein ?: if (choisie) TenueSport.orange.copy(alpha = 0.15f) else Color(0x09FFFFFF))
        .border(1.dp, if (plein != null) Color.Transparent else if (choisie) TenueSport.orange.copy(alpha = 0.55f) else TenueSport.filet, forme)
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
    val forme = RoundedCornerShape(14.dp)
    Column(modifier.clip(forme).background(TenueSport.case).border(1.dp, TenueSport.filet, forme).padding(start = marge, end = 8.dp, top = 9.dp, bottom = 10.dp)) {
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
 * Un bouton d'Igor Sport (52 dp, en pilule) : [principal], l'orange plein, un seul par écran ; sinon du verre.
 * « → » dans le texte devient la flèche au trait ; [picto] se pose devant.
 */
@Composable
fun BoutonTenue(t: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = true, hauteur: Dp = 52.dp, picto: String? = null, onClick: () -> Unit) {
    val forme = RoundedCornerShape(hauteur / 2)
    val encre = if (principal) TenueSport.encre else TenueSport.texte
    val court = hauteur < 48.dp
    // Le bouton prend la largeur qu'on lui donne (poids, pleine largeur) ; sinon celle de son texte.
    Box(modifier.height(if (court) 48.dp else hauteur).clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center, propagateMinConstraints = true) {
        Row(Modifier.requiredHeight(hauteur).clip(forme)
            .then(if (principal) Modifier.background(TenueSport.plein) else Modifier.background(Color(0x0FFFFFFF)).border(1.dp, TenueSport.filet, forme))
            .then(if (principal) Modifier.drawWithContent {
                drawContent()
                val r = size.height / 2
                drawRect(Color(0x4DFFFFFF), Offset(r, 0f), Size((size.width - 2 * r).coerceAtLeast(0f), 1.dp.toPx()))
            } else Modifier)
            .then(if (actif) Modifier else Modifier.drawWithContent { drawContent(); drawRect(Color(0x99080C16)) })
            .padding(horizontal = if (court) 14.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            picto?.let { PictoSport(it, encre, if (court) 16.dp else 18.dp, Modifier.padding(end = if (court) 4.dp else 9.dp)) }
            val bouts = t.split("→").map { it.trim() }
            bouts.forEachIndexed { i, b ->
                if (i > 0) PictoSport("fleche", encre, 18.dp, Modifier.padding(horizontal = if (b.isEmpty() || bouts[i - 1].isEmpty()) 0.dp else 9.dp).padding(end = if (bouts[i - 1].isEmpty()) 9.dp else 0.dp))
                if (b.isNotEmpty()) TitreSport(b, encre, if (court) 14.sp else 16.sp, lignes = 1, espace = 0.07.em)
            }
        }
    }
}

/** L'interrupteur d'Igor Sport (50 × 30) : orange allumé, neutre éteint. */
@Composable
fun InterrupteurSport(allume: Boolean, nom: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(15.dp)
    Box(modifier.size(58.dp, 48.dp).clickable(role = Role.Switch) { onChange(!allume) }
        .semantics { contentDescription = nom; stateDescription = if (allume) "allumé" else "éteint" }, contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(50.dp, 30.dp).clip(forme).background(if (allume) TenueSport.orange.copy(alpha = 0.24f) else Color(0x0DFFFFFF))
            .border(1.dp, if (allume) TenueSport.orange.copy(alpha = 0.6f) else TenueSport.filet, forme)) {
            Box(Modifier.align(if (allume) Alignment.CenterEnd else Alignment.CenterStart).offset(x = if (allume) (-4).dp else 4.dp)
                .size(22.dp).clip(CircleShape).background(if (allume) TenueSport.orange else TenueSport.sourd))
        }
    }
}

/** Des choix côte à côte, neutres : la case choisie simplement plus claire. [etendu] : les cases se partagent la largeur. */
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
        thumb = { Box(Modifier.size(22.dp).clip(CircleShape).background(TenueSport.texte)) },
        track = { e ->
            val part = ((e.value - e.valueRange.start) / (e.valueRange.endInclusive - e.valueRange.start).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x1FFFFFFF))) {
                Box(Modifier.fillMaxWidth(part).height(4.dp).background(TenueSport.pale))
            }
        })
}

/** Un bouton flottant de la carte d'une séance (50 × 50, coins de 17) ; [actif] : le filet orange de l'état. */
@Composable
fun BoutonFlottant(nom: String, modifier: Modifier = Modifier, actif: Boolean = false, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Box(modifier.size(50.dp).flottant(17.dp, if (actif) TenueSport.orange.copy(alpha = 0.6f) else TenueSport.filet)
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
