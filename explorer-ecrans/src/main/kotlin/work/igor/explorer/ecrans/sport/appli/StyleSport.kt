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

/**
 * La palette d'Igor Sport (croquis 148 et 149) : la nuit en fond, le feu et l'orange de l'aube, l'or des sommets, la menthe
 * de ce qui est gagné, le rose de ce qui manque, la glace du ski. Toujours sombre (l'application ne suit pas le thème d'Igor).
 */
object TeintesAppli {
    val fond = Color(0xFF0B1020)
    val nuit = Color(0xFF0E1726)
    val panneau = Color(0xFF131B30)
    val panneau2 = Color(0xFF1A2440)
    val trait = Color(0xFF28324E)
    val texte = Color(0xFFF2F4F8)
    val pale = Color(0xFF9AA3B8)
    val sourd = Color(0xFF5F6880)
    val feu = Color(0xFFFF5A1F)
    val orange = Color(0xFFFF6A2B)
    val or = Color(0xFFFFC83D)
    val menthe = Color(0xFF3DF5C2)
    val rose = Color(0xFFFF4F9A)
    val glace = Color(0xFFBFE6FF)
    val degrade = Brush.horizontalGradient(listOf(or, orange))
}

/** Un titre ou un chiffre d'Igor Sport : Barlow Condensed italique. */
@Composable
fun TexteSport(t: String, couleur: Color = TeintesAppli.texte, taille: TextUnit = 15.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    Text(t, modifier, style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontSize = taille, color = couleur, letterSpacing = 0.4.sp), maxLines = lignes)

/** Le texte courant : Barlow. */
@Composable
fun TexteCourant(t: String, couleur: Color = TeintesAppli.pale, taille: TextUnit = 14.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE) =
    Text(t, modifier, style = TextStyle(fontFamily = Barlow, fontSize = taille, color = couleur), maxLines = lignes)

/** L'étiquette au-dessus d'une section, en or (« DÉBLOQUÉ », « MATÉRIEL »). */
@Composable
fun Section(t: String, modifier: Modifier = Modifier) = TexteSport(t.uppercase(), TeintesAppli.or, 14.sp, modifier.padding(top = 16.dp, bottom = 6.dp))

/** Un panneau arrondi de la nuit, bordé finement. */
@Composable
fun Panneau(modifier: Modifier = Modifier, bord: Color = TeintesAppli.trait, onClick: (() -> Unit)? = null, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Box(modifier.clip(forme).background(TeintesAppli.panneau).border(1.dp, bord, forme)
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(14.dp)) { contenu() }
}

/** Une puce de filtre : pleine et orange quand elle est choisie. */
@Composable
fun PuceSport(t: String, choisie: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Box(Modifier.padding(end = 8.dp).clip(forme).background(if (choisie) TeintesAppli.orange else TeintesAppli.panneau2)
        .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
        TexteSport(t.uppercase(), if (choisie) Color.White else TeintesAppli.pale, 16.sp)
    }
}

/** Un bouton d'Igor Sport : orange plein (le geste principal) ou nuit bordée. */
@Composable
fun BoutonSport(t: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = true, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    val fond = if (principal) TeintesAppli.orange else TeintesAppli.panneau2
    Box(modifier.height(52.dp).clip(forme).background(if (actif) fond else fond.copy(alpha = 0.4f))
        .let { if (principal) it else it.border(1.dp, TeintesAppli.trait, forme) }
        .clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        TexteSport(t.uppercase(), Color.White, 17.sp, lignes = 2)
    }
}

/** La barre de progression d'Igor Sport : l'or vers l'orange. */
@Composable
fun BarreSport(part: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(TeintesAppli.trait)) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(TeintesAppli.degrade))
    }
}

/** Une tuile de chiffre (planche D) : l'intitulé en petit, la valeur en grand. */
@Composable
fun TuileChiffre(titre: String, valeur: String, modifier: Modifier = Modifier, couleur: Color = TeintesAppli.texte, marge: Dp = 10.dp) {
    val forme = RoundedCornerShape(12.dp)
    Column(modifier.clip(forme).background(TeintesAppli.panneau2).padding(horizontal = marge, vertical = 9.dp)) {
        // Une ligne de titre : toutes les tuiles d'une rangée gardent la même hauteur (retour du 20 décembre).
        TexteSport(titre.uppercase(), TeintesAppli.pale, 12.sp, lignes = 1)
        TexteSport(valeur, couleur, 22.sp, lignes = 1)
    }
}

/** Une médaille (planches D et F) : le ruban rose, la pièce d'or ; éteinte si pas encore gagnée. */
@Composable
fun Piece(taille: Dp, gagnee: Boolean, picto: String = "col") {
    Box(Modifier.size(taille, taille * 1.25f), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.size(taille, taille * 1.25f)) {
            val ruban = if (gagnee) TeintesAppli.rose else TeintesAppli.rose.copy(alpha = 0.35f)
            val w = size.width
            val p = Path().apply { moveTo(w * 0.25f, 0f); lineTo(w * 0.42f, 0f); lineTo(w * 0.55f, w * 0.35f); lineTo(w * 0.4f, w * 0.38f); close() }
            val q = Path().apply { moveTo(w * 0.75f, 0f); lineTo(w * 0.58f, 0f); lineTo(w * 0.45f, w * 0.35f); lineTo(w * 0.6f, w * 0.38f); close() }
            drawPath(p, ruban, style = Fill); drawPath(q, ruban, style = Fill)
        }
        Box(Modifier.size(taille).clip(CircleShape).background(if (gagnee) TeintesAppli.or else TeintesAppli.panneau2)
            .border(2.dp, if (gagnee) Color(0xFFFFE08A) else TeintesAppli.trait, CircleShape), contentAlignment = Alignment.Center) {
            Picto(picto, if (gagnee) TeintesAppli.nuit else TeintesAppli.sourd, taille * 0.5f)
        }
    }
}

/** La mini-trace d'une séance (planche C) : la ligne dans sa couleur, le départ en point blanc. */
@Composable
fun MiniTraceSport(points: List<PointGeo>, couleur: Color, modifier: Modifier = Modifier) {
    val m = MiniTrace.de(points)
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(TeintesAppli.nuit).padding(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            if (m.size < 2) return@Canvas
            val c = minOf(size.width, size.height)
            val ox = (size.width - c) / 2; val oy = (size.height - c) / 2
            fun o(i: Int) = Offset(ox + m[i].first * c, oy + m[i].second * c)
            val chemin = Path().apply { moveTo(o(0).x, o(0).y); for (i in 1 until m.size) lineTo(o(i).x, o(i).y) }
            drawPath(chemin, couleur, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color.White, 3.dp.toPx(), o(0))
        }
    }
}

/** La couleur d'une séance selon son sport (planche C) : le trail orange, la rando or, le ski glace, la course rose, le VTT menthe. */
fun couleurSeance(sport: String, activite: String?): Color = when {
    (activite ?: "").startsWith("ski") -> TeintesAppli.glace
    sport == "trail" -> TeintesAppli.orange
    sport == "randonnee" || sport == "marche" -> TeintesAppli.or
    sport == "course" -> TeintesAppli.rose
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
        Picto(picto, couleur, 18.dp); TexteCourant(t, TeintesAppli.texte, 14.sp, Modifier.padding(start = 8.dp))
    }
