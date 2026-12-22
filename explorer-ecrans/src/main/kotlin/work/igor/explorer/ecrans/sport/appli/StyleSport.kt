package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.MiniTrace
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.BarlowSport
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.sport.*
import androidx.compose.ui.unit.em

/**
 * La palette d'Igor Sport dans la tenue du croquis 175 (planches G et H) : le bleu nuit en fond, l'orange de l'actif,
 * l'ambre de ce qui se gagne ou se surveille, la sarcelle du territoire et des tracés, le bleu du fantôme et du ski.
 * Les noms d'avant restent (croquis 148 et 149) ; leurs valeurs sont celles de [TenueSport].
 */
object TeintesAppli {
    val fond = work.igor.theme.Matiere.Sport.fond
    val nuit = TenueSport.nuit
    val panneau = TenueSport.carteUnie
    val panneau2 = TenueSport.carteUnie
    val trait = TenueSport.filet
    val texte = TenueSport.texte
    val pale = TenueSport.pale
    val sourd = TenueSport.sourd
    val feu = TenueSport.orange
    val orange = TenueSport.orange
    val or = TenueSport.ambre
    val menthe = TenueSport.sarcelle
    val rose = TenueSport.ambre
    val glace = TenueSport.bleu
    val degrade = Brush.horizontalGradient(listOf(TenueSport.orange, TenueSport.orange))
}

/** Un titre d'Igor Sport : Barlow Condensed italique. */
@Composable
fun TexteSport(t: String, couleur: Color = TeintesAppli.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    Text(t, modifier, style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontSize = taille, color = couleur, letterSpacing = 0.02.em,
        lineHeight = taille * 1.1f), maxLines = lignes, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** Le texte courant : Barlow. */
@Composable
fun TexteCourant(t: String, couleur: Color = TeintesAppli.pale, taille: TextUnit = 14.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    Text(t, modifier, style = TextStyle(fontFamily = Barlow, fontSize = taille, color = couleur, lineHeight = taille * 1.36f), maxLines = lignes)

/** L'étiquette au-dessus d'une section, en petites capitales espacées (« DERNIÈRE SÉANCE », « PRÈS DE VOUS »). */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) = Etiquette(t, modifier.padding(top = 22.dp, bottom = 12.dp))

/** Une carte d'Igor Sport : le relief bleu nuit (rayon 22, marges 16 et 18) ; [bord] : un filet d'une autre couleur. */
@Composable
fun Panneau(modifier: Modifier = Modifier, bord: Color = TeintesAppli.trait, onClick: (() -> Unit)? = null, contenu: @Composable () -> Unit) {
    Box(modifier.verreSport(22.dp, bord)
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(horizontal = 18.dp, vertical = 16.dp)) { contenu() }
}

/** Une puce de filtre : en verre orangé quand elle est choisie. */
@Composable
fun PuceSport(t: String, choisie: Boolean, onClick: () -> Unit) = Pilule(t, Modifier.padding(end = 8.dp), choisie, onClick = onClick)

/** Un bouton d'Igor Sport : orange plein (le geste principal) ou relief. */
@Composable
fun BoutonSport(t: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = true, onClick: () -> Unit) =
    BoutonTenue(t, modifier, principal, actif, onClick = onClick)

/** La jauge d'Igor Sport : fine, orange. */
@Composable
fun BarreSport(part: Float, modifier: Modifier = Modifier, couleur: Color = TenueSport.orange) = JaugeFine(part, modifier, couleur)

/** Une case de chiffre : l'intitulé en petites capitales, la valeur en Rubik et son unité en petit. */
@Composable
fun TuileChiffre(titre: String, valeur: String, modifier: Modifier = Modifier, couleur: Color = TeintesAppli.texte, marge: Dp = 11.dp) {
    val (v, u) = valeurEtUnite(valeur)
    CaseMesure(titre, v, modifier, u, couleur, marge = marge)
}

/**
 * Un médaillon au trait (planche G) : anneau ambre, léger halo et ruban pour un sommet gravi ; anneau pointillé neutre
 * pour un sommet à faire.
 */
@Composable
fun Piece(taille: Dp, gagnee: Boolean, picto: String = "col") {
    val ruban = taille * 13f / 66f
    Box(Modifier.size(taille, taille + ruban), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.size(taille, taille + ruban)) {
            val r = size.width / 2; val c = Offset(r, size.height - r); val t = 1.5.dp.toPx()
            val teinte = if (gagnee) TenueSport.ambre else Color.White
            if (gagnee) {
                // Le léger halo autour de l'anneau : dehors seulement, il ne remplit pas le médaillon.
                val g = r + 12.dp.toPx()
                drawCircle(Brush.radialGradient(0f to Color.Transparent, r / g - 0.001f to Color.Transparent, r / g to teinte.copy(alpha = 0.18f), 1f to Color.Transparent, center = c, radius = g), g, c)
                drawCircle(Brush.radialGradient(0f to teinte.copy(alpha = 0.20f), 1f to teinte.copy(alpha = 0.03f), center = c, radius = r), r, c)
                drawCircle(teinte.copy(alpha = 0.8f), r - t / 2, c, style = Stroke(t))
            } else drawCircle(teinte.copy(alpha = 0.2f), r - t / 2, c, style = Stroke(t, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
            // Le ruban : deux brins qui s'écartent au-dessus de l'anneau.
            val brin = teinte.copy(alpha = if (gagnee) 0.7f else 0.16f); val h = size.height - 2 * r; val e = h * 0.44f
            drawLine(brin, Offset(r - size.width * 6f / 66f, h + t), Offset(r - size.width * 6f / 66f - e, 0f), t, StrokeCap.Round)
            drawLine(brin, Offset(r + size.width * 6f / 66f, h + t), Offset(r + size.width * 6f / 66f + e, 0f), t, StrokeCap.Round)
        }
        Box(Modifier.size(taille), contentAlignment = Alignment.Center) { PictoSport(picto, if (gagnee) TenueSport.ambre else TenueSport.sourd, taille * 27f / 66f) }
    }
}

/** La mini-trace d'une séance (planche C) : la ligne dans sa couleur, le départ en point blanc. */
@Composable
fun MiniTraceSport(points: List<PointGeo>, couleur: Color, modifier: Modifier = Modifier) {
    val m = MiniTrace.de(points)
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x40000000)).border(1.dp, TenueSport.filet, RoundedCornerShape(16.dp)).padding(13.dp)) {
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            if (m.size < 2) return@Canvas
            val c = minOf(size.width, size.height)
            val ox = (size.width - c) / 2; val oy = (size.height - c) / 2
            fun o(i: Int) = Offset(ox + m[i].first * c, oy + m[i].second * c)
            val chemin = Path().apply { moveTo(o(0).x, o(0).y); for (i in 1 until m.size) lineTo(o(i).x, o(i).y) }
            drawPath(chemin, couleur, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawCircle(TenueSport.texte, 2.6.dp.toPx(), o(0))
        }
    }
}

/** La couleur d'une séance selon son sport (planche C) : le trail orange, la rando or, le ski glace, la course rose, le VTT menthe. */
fun couleurSeance(sport: String, activite: String?): Color = when {
    (activite ?: "").startsWith("ski") -> TeintesAppli.glace
    sport == "trail" -> TeintesAppli.orange
    sport == "randonnee" || sport == "marche" -> TeintesAppli.or
    sport == "course" -> TenueSport.violet
    sport == "vtt" || sport == "velo" -> TeintesAppli.menthe
    else -> TeintesAppli.pale
}

/** Le nom du sport en tête d'une ligne (« TRAIL », « RANDO », « SKI »). */
fun nomSport(sport: String, activite: String?): String = when {
    (activite ?: "").startsWith("ski") -> "Ski"
    sport == "trail" -> "Trail"
    sport == "randonnee" -> "Rando"
    sport == "marche" -> "Marche"
    sport == "course" -> "Course"
    sport == "vtt" -> "VTT"
    sport == "velo" -> "Vélo"
    sport == "natation" -> "Natation"
    else -> "Séance"
}

/** Une ligne d'icône et de texte. */
@Composable
fun LignePicto(picto: String, couleur: Color, t: String) =
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        PictoSport(picto, couleur, 18.dp); TexteCourant(t, TeintesAppli.texte, 14.sp, Modifier.padding(start = 8.dp))
    }
